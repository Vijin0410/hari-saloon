import { useEffect, useState, type ReactNode } from 'react';
import { orderApi } from '@/shared/api/modules/orderApi';
import type { OrderDetailVO, OrderStaffChangeVO } from '@/features/order/model/orderTypes';
import {
  REFUND_CHANNEL_STATUS_LABEL,
  REFUND_STATUS_LABEL,
} from '@/features/order/model/orderTypes';
import { Badge } from '@/shared/ui/Badge';
import { Button } from '@/shared/ui/Button';
import { Card } from '@/shared/ui/Card';
import { Drawer } from '@/shared/ui/Drawer';
import { PageLoading } from '@/shared/ui/PageLoading';
import { StatCard } from '@/shared/ui/StatCard';
import { formatCurrency } from '@/shared/lib/format';
import { getDictText } from '@/shared/lib/dict';
import { OrderRefundDialog } from './OrderRefundDialog';
import { OrderStaffCorrectionDialog } from './OrderStaffCorrectionDialog';

function statusBadge(status: number, text?: string): ReactNode {
  const label = getDictText(text);
  const tone =
    status === 1
      ? 'success'
      : status === 0
        ? 'info'
        : status === 4
          ? 'neutral'
          : 'warning';
  return <Badge tone={tone}>{label}</Badge>;
}

function refundStatusBadge(status: number): ReactNode {
  const label = REFUND_STATUS_LABEL[status] ?? '未知';
  const tone = status === 1 ? 'success' : status === 2 ? 'danger' : 'warning';
  return <Badge tone={tone}>{label}</Badge>;
}

function payMethodText(m: { payMethod_text?: string }): string {
  return getDictText(m.payMethod_text);
}

/** 订单详情抽屉：汇总金额 + 明细 + 支付方式 + 退款记录；已支付可退款（biz:order:refund） */
export function OrderDetailDrawer({
  id,
  onClose,
  onCancel,
  onRefund,
  canCancel,
  canRefund,
  canEditStaff,
}: {
  id: string | null;
  onClose: () => void;
  onCancel?: (id: string) => void;
  onRefund?: () => void;
  canCancel?: boolean;
  canRefund?: boolean;
  canEditStaff?: boolean;
}) {
  const [detail, setDetail] = useState<OrderDetailVO | null>(null);
  const [loading, setLoading] = useState(false);
  const [refundOpen, setRefundOpen] = useState(false);
  const [staffCorrectionOpen, setStaffCorrectionOpen] = useState(false);
  const [staffChanges, setStaffChanges] = useState<OrderStaffChangeVO[]>([]);
  const [staffChangesError, setStaffChangesError] = useState('');

  const load = (orderId: string): void => {
    setStaffChangesError('');
    orderApi.staffChanges(orderId).then(setStaffChanges).catch(() => {
      setStaffChangesError('人员更正记录加载失败，请重新打开订单');
    });
    orderApi
      .detail(orderId)
      .then(setDetail)
      .catch(() => setDetail(null));
  };

  useEffect(() => {
    setStaffChanges([]);
    setStaffChangesError('');
    setStaffCorrectionOpen(false);
    setRefundOpen(false);
    if (!id) {
      setDetail(null);
      return;
    }
    let active = true;
    setLoading(true);
    orderApi.staffChanges(id).then((data) => {
      if (active) setStaffChanges(data);
    }).catch(() => {
      if (active) setStaffChangesError('人员更正记录加载失败，请重新打开订单');
    });
    orderApi
      .detail(id)
      .then((d) => {
        if (active) {
          setDetail(d);
        }
      })
      .catch(() => {
        if (active) {
          setDetail(null);
        }
      })
      .finally(() => {
        if (active) {
          setLoading(false);
        }
      });
    return () => {
      active = false;
    };
  }, [id]);

  const refundable =
    detail && (detail.status === 1 || detail.status === 2)
      ? Math.max(0, detail.receivedAmount - (detail.refundedAmount ?? 0))
      : 0;

  return (
    <Drawer
      footer={
        <>
          {canEditStaff && detail && [1, 2, 3].includes(detail.status) ? (
            <Button onClick={() => setStaffCorrectionOpen(true)} variant="secondary">更正人员</Button>
          ) : null}
          {detail && (detail.status === 1 || detail.status === 2) && !detail.payments?.some(p => p.payMethod === 9) && canRefund && (refundable > 0 || (detail.pointDeductAmount > 0 && detail.receivedAmount === 0)) ? (
            <Button onClick={() => setRefundOpen(true)} variant="secondary">
              退款
            </Button>
          ) : null}
          {canCancel && detail && detail.status === 0 && onCancel ? (
            <Button
              onClick={() => onCancel(String(detail.id))}
              variant="secondary"
            >
              取消挂单
            </Button>
          ) : null}
        </>
      }
      onClose={onClose}
      open={id !== null}
      title="订单详情"
      width="560px"
    >
      {loading ? (
        <PageLoading />
      ) : detail ? (
        <div className="space-y-4">
          <StatCard
            hint={`订单号：${detail.orderNo ?? '暂无'}`}
            label="实收金额"
            tone="accent"
            value={formatCurrency(detail.receivedAmount)}
            extra={statusBadge(detail.status, detail.status_text)}
          />
          {detail.pricingAuditPending ? (
            <p role="alert" className="rounded-md bg-amber-50 p-3 text-sm text-amber-800 dark:bg-amber-950/30 dark:text-amber-200">
              历史金额待核对：明细快照缺失、非法或与订单头不一致，暂不展示折前金额和等级折扣优惠。
            </p>
          ) : null}
          <Card title="金额明细">
            <div className="grid grid-cols-2 gap-3">
              <div className="rounded-md bg-stone-50 p-3 dark:bg-zinc-900">
                <div className="text-xs text-zinc-500 dark:text-zinc-400">折前金额</div>
                <div className="mt-1 text-lg font-semibold">{detail.pricingAuditPending ? '待核对' : formatCurrency(detail.itemAmount)}</div>
              </div>
              <div className="rounded-md bg-stone-50 p-3 dark:bg-zinc-900">
                <div className="text-xs text-zinc-500 dark:text-zinc-400">等级折扣优惠</div>
                <div className="mt-1 text-lg font-semibold">{detail.pricingAuditPending ? '待核对' : formatCurrency(detail.discountAmount)}</div>
              </div>
              <div className="rounded-md bg-stone-50 p-3 dark:bg-zinc-900">
                <div className="text-xs text-zinc-500 dark:text-zinc-400">折后应付</div>
                <div className="mt-1 text-lg font-semibold">{formatCurrency(detail.payableAmount)}</div>
              </div>
              {detail.pointDeductAmount > 0 ? (
              <div className="rounded-md bg-stone-50 p-3 dark:bg-zinc-900">
                <div className="text-xs text-zinc-500 dark:text-zinc-400">积分抵扣</div>
                <div className="mt-1 text-lg font-semibold">
                  {detail.pointDeductAmount > 0
                    ? `${formatCurrency(detail.pointDeductAmount)}（${detail.pointDeductPoints ?? 0}分）`
                    : '暂无'}
                </div>
              </div>
              ) : null}
              <div className="rounded-md bg-stone-50 p-3 dark:bg-zinc-900">
                <div className="text-xs text-zinc-500 dark:text-zinc-400">找零</div>
                <div className="mt-1 text-lg font-semibold">
                  {detail.changeAmount > 0 ? formatCurrency(detail.changeAmount) : '暂无'}
                </div>
              </div>
              {(detail.refundedAmount ?? 0) > 0 ? (
                <div className="rounded-md bg-amber-50 p-3 dark:bg-amber-950/40">
                  <div className="text-xs text-amber-600 dark:text-amber-400">已退款</div>
                  <div className="mt-1 text-lg font-semibold text-amber-700 dark:text-amber-300">
                    {formatCurrency(detail.refundedAmount ?? 0)}
                    <span className="ml-1 text-xs font-normal text-zinc-500">
                      （可退 {formatCurrency(refundable)}）
                    </span>
                  </div>
                </div>
              ) : null}
            </div>
          </Card>
          <Card title={`消费明细（${detail.items?.length ?? 0} 项）`}>
            <div className="space-y-2">
              {(detail.items ?? []).map((item) => (
                <div
                  className="flex items-start justify-between gap-2 rounded-md border border-salon-line p-2 text-sm dark:border-zinc-800"
                  key={String(item.id)}
                >
                  <div className="min-w-0">
                    <div className="flex items-center gap-2">
                      <Badge tone={item.itemType === 1 ? 'info' : 'neutral'}>
                        {item.itemType === 1 ? '服务' : '商品'}
                      </Badge>
                      <span className="font-medium">{item.itemName}</span>
                    </div>
                    <div className="mt-1 text-xs text-zinc-500">
                      基准价 {formatCurrency(item.unitPrice)} · 收银价 {formatCurrency(item.price)} × {item.quantity}
                      {item.discountRate > 0 && item.discountRate < 1 ? ` · 等级${(item.discountRate * 10).toFixed(1)}折` : ''}
                      {item.staffName ? ` · ${item.staffName}` : ''}
                      {item.assistantName ? ` / ${item.assistantName}` : ''}
                    </div>
                    {item.price !== item.unitPrice ? (
                      <p className="mt-1 text-xs text-zinc-500">
                        手工调价合计 {item.price > item.unitPrice ? '+' : ''}{formatCurrency((item.price - item.unitPrice) * item.quantity)}（已含在收银价中）
                      </p>
                    ) : null}
                  </div>
                  <span className="font-semibold">{formatCurrency(item.subtotal)}</span>
                </div>
              ))}
              {detail.items?.length ? null : <div className="text-sm text-zinc-400">暂无明细</div>}
            </div>
          </Card>
          <Card title={`人员更正记录（${staffChanges.length} 条）`}>
            {staffChangesError ? <p role="alert" className="text-sm text-rose-600">{staffChangesError}</p> : (
              <div className="space-y-3">
                {staffChanges.map((change) => (
                  <div key={String(change.id)} className="space-y-2 rounded-md border border-salon-line p-3 text-sm dark:border-zinc-800">
                    <p className="font-medium">{change.itemName}</p>
                    <div className="grid gap-2 sm:grid-cols-2">
                      <div className="rounded-md bg-stone-50 p-2 dark:bg-zinc-900">
                        <p className="text-xs text-zinc-500">服务人员</p>
                        <p className="mt-1">{change.beforeStaffName || '暂无'} → {change.afterStaffName || '暂无'}</p>
                      </div>
                      <div className="rounded-md bg-stone-50 p-2 dark:bg-zinc-900">
                        <p className="text-xs text-zinc-500">助理</p>
                        <p className="mt-1">{change.beforeAssistantName || '暂无'} → {change.afterAssistantName || '暂无'}</p>
                      </div>
                    </div>
                    <p className="break-words text-zinc-600 dark:text-zinc-400">{change.reason}</p>
                    <p className="text-xs text-zinc-500">{change.operatorName || '暂无'} · {change.createTime || '暂无'}</p>
                  </div>
                ))}
                {staffChanges.length ? null : <p className="text-sm text-zinc-400">暂无记录</p>}
              </div>
            )}
          </Card>
          <Card title="支付方式">
            <div className="space-y-1 text-sm">
              {(detail.payments ?? []).map((p) => (
                <div className="flex justify-between" key={String(p.id)}>
                  <span className="text-zinc-500">{payMethodText(p)}</span>
                  <span>{formatCurrency(p.amount)}</span>
                </div>
              ))}
              {detail.payments?.length ? null : <div className="text-zinc-400">暂无支付记录</div>}
            </div>
          </Card>
          <Card title={`退款记录（${detail.refunds?.length ?? 0} 笔）`}>
            <div className="space-y-3">
              {(detail.refunds ?? []).map((r) => (
                <div
                  className="rounded-md border border-salon-line p-3 text-sm dark:border-zinc-800"
                  key={String(r.id)}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-medium">{formatCurrency(r.refundAmount)}</span>
                    {refundStatusBadge(r.status)}
                  </div>
                  <div className="mt-1 text-xs text-zinc-500">
                    {r.refundNo}
                    {r.createTime ? ` · ${r.createTime}` : ''}
                  </div>
                  <div className="mt-1 text-xs text-zinc-500">原因：{r.reason ?? '暂无'}</div>
                  {(r.pointRefundPoints ?? 0) > 0 || (r.pointClawbackPoints ?? 0) > 0 || (r.balanceRefundAmount ?? 0) > 0 ? (
                    <div className="mt-1 flex flex-wrap gap-2 text-xs text-zinc-500">
                      {(r.balanceRefundAmount ?? 0) > 0 ? (
                        <span>退回余额 {formatCurrency(r.balanceRefundAmount ?? 0)}（先本金后赠送）</span>
                      ) : null}
                      {(r.pointRefundPoints ?? 0) > 0 ? (
                        <span>{r.status === 1 ? "退回抵扣积分" : "预计退回抵扣积分"} {r.pointRefundPoints} 分</span>
                      ) : null}
                    </div>
                  ) : null}
                  {(r.pointClawbackPoints ?? 0) > 0 ? <p className="mt-2 text-xs text-amber-700">消费奖励应回收 {r.pointClawbackPoints} 分；{r.status === 1 ? <>已扣回 {r.pointClawbackDeducted ?? 0}，过期免扣 {r.pointClawbackExpired ?? 0}，待追回 {r.pointClawbackDebt ?? 0}</> : '成功后处理'}</p> : null}
                  {r.payments?.length ? (
                    <div className="mt-2 space-y-1 border-t border-salon-line pt-2 text-xs dark:border-zinc-800">
                      {r.payments.map((p) => (
                        <div className="flex justify-between" key={String(p.id)}>
                          <span className="text-zinc-500">
                            {payMethodText(p)}
                            {p.channel ? `（${p.channel === 'wxpay' ? '微信原路' : '支付宝原路'}）` : ''}
                          </span>
                          <span className="flex items-center gap-2">
                            <span>{formatCurrency(p.amount)}</span>
                            <Badge tone={p.channelStatus === 'success' ? 'success' : p.channelStatus === 'failed' ? 'danger' : 'warning'}>
                              {REFUND_CHANNEL_STATUS_LABEL[p.channelStatus] ?? p.channelStatus}
                            </Badge>
                          </span>
                        </div>
                      ))}
                    </div>
                  ) : null}
                </div>
              ))}
              {detail.refunds?.length ? null : <div className="text-zinc-400">暂无退款记录</div>}
            </div>
          </Card>
          <Card title="基础信息">
            <dl className="space-y-2 text-sm">
              <div className="flex justify-between">
                <dt className="text-zinc-500">会员</dt>
                <dd>
                  {detail.memberName
                    ? `${detail.memberName}${detail.memberPhone ? `（${detail.memberPhone}）` : ''}`
                    : '散客'}
                </dd>
              </div>
              <div className="flex justify-between">
                <dt className="text-zinc-500">门店</dt>
                <dd>{detail.storeName ?? '暂无'}</dd>
              </div>
              <div className="flex justify-between">
                <dt className="text-zinc-500">开单时间</dt>
                <dd>{detail.createTime ?? '暂无'}</dd>
              </div>
              <div className="flex justify-between">
                <dt className="text-zinc-500">支付时间</dt>
                <dd>{detail.paidTime ?? '暂无'}</dd>
              </div>
              <div className="flex justify-between">
                <dt className="text-zinc-500">备注</dt>
                <dd>{detail.remark ?? '暂无'}</dd>
              </div>
            </dl>
          </Card>
        </div>
      ) : null}

      <OrderRefundDialog
        onClose={() => setRefundOpen(false)}
        onRefunded={() => {
          if (id) {
            load(id);
          }
          onRefund?.();
        }}
        open={refundOpen}
        order={detail}
      />
      <OrderStaffCorrectionDialog
        open={staffCorrectionOpen}
        detail={detail}
        onClose={() => setStaffCorrectionOpen(false)}
        onSaved={() => { if (id) load(id); }}
      />
    </Drawer>
  );
}
