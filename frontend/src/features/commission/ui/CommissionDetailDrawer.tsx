import { CommissionResolution } from './CommissionResolution';
import { useEffect, useState } from 'react';
import type { CommissionRecord } from '../model/commissionTypes';
import { commissionApi } from '@/shared/api/modules/commissionApi';
import { Card } from '@/shared/ui/Card';
import { Drawer } from '@/shared/ui/Drawer';
import { Button } from '@/shared/ui/Button';
import { PageLoading } from '@/shared/ui/PageLoading';
import { StatCard } from '@/shared/ui/StatCard';
import { formatCurrency } from '@/shared/lib/format';
import { OrderDetailDrawer } from '@/features/order/ui/OrderDetailDrawer';
import { useAuthStore } from '@/store/useAuthStore';

/** 使用受权限约束的详情接口回钻台账与原订单，原记录保持只读。 */
export function CommissionDetailDrawer({
  id,
  onResolved,
  onClose,
}: {
  id: string | null;
  onResolved: () => void;
  onClose: () => void;
}) {
  const [row, setRow] = useState<CommissionRecord | null>(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const [orderId, setOrderId] = useState<string | null>(null);
  const [attempt, setAttempt] = useState(0);
  const hasPermission = useAuthStore((s) => s.hasPermission);
  useEffect(() => {
    if (!id) return;
    let active = true;
    setLoading(true);
    setError('');
    setRow(null);
    setOrderId(null);
    void commissionApi
      .detail(id)
      .then((data) => {
        if (active) setRow(data);
      })
      .catch((e: unknown) => {
        if (active) setError(e instanceof Error ? e.message : '绩效详情加载失败');
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [id, attempt]);
  return (
    <>
      <Drawer open={id !== null} onClose={onClose} title="绩效记录详情" width="600px">
        {loading ? (
          <PageLoading />
        ) : error ? (
          <div role="alert">
            {error}
            <Button variant="secondary" onClick={() => setAttempt((v) => v + 1)}>
              重试
            </Button>
          </div>
        ) : row ? (
          <div className="space-y-4">
            <div>
              <p className="text-lg font-semibold">{row.staffName}</p>
              <p className="text-sm text-zinc-500">
                {row.itemName} · {row.businessDate}
              </p>
            </div>
            <StatCard
              label="本条应计提成"
              value={row.commissionAmount == null ? '待确定' : formatCurrency(row.commissionAmount)}
            />
            {hasPermission('biz:commission:settle') &&
              row.direction === 'ACCRUAL' &&
              ['NEEDS_RULE', 'NEEDS_STAFF'].includes(row.status) && (
                <CommissionResolution key={row.id} row={row} saved={onResolved} />
              )}
            <Card
              title="成交与调整依据"
              extra={
                row.sourceType !== 'RECHARGE' && hasPermission('biz:order:view') ? (
                  <Button
                    size="sm"
                    variant="secondary"
                    onClick={() => setOrderId(String(row.sourceId))}
                  >
                    查看原订单
                  </Button>
                ) : null
              }
            >
              <div className="grid grid-cols-2 gap-3">
                {[
                  ['原单号', row.sourceNo],
                  ['项目', row.itemName],
                  ['结算月份', row.period],
                  [
                    '方向',
                    (
                      { ACCRUAL: '正常计提', REFUND: '退款回冲', CORRECTION: '人员更正' } as Record<
                        string,
                        string
                      >
                    )[row.direction] ?? row.direction,
                  ],
                  [
                    '角色',
                    (
                      { MAIN: '主服务人员', ASSISTANT: '助理', SALES: '充值销售' } as Record<
                        string,
                        string
                      >
                    )[row.staffRole] ?? row.staffRole,
                  ],
                  ['分配份额', `${Number(row.share) * 100}%`],
                  ['业绩面额', formatCurrency(row.faceAmount)],
                  ['劳动基数（分摊前）', formatCurrency(row.laborBasis)],
                  [
                    '规则版本',
                    row.ruleVersion == null
                      ? row.reason?.startsWith('人工核定')
                        ? '人工核定'
                        : '待配置'
                      : `v${row.ruleVersion}`,
                  ],
                  ['经营净值', row.netBasis == null ? '待确认' : formatCurrency(row.netBasis)],
                  ['调整原因', row.reason || '暂无'],
                  [
                    '关联退款ID',
                    row.refundId && String(row.refundId) !== '0' ? String(row.refundId) : '暂无',
                  ],
                  [
                    '原台账ID',
                    row.originalRecordId && String(row.originalRecordId) !== '0'
                      ? String(row.originalRecordId)
                      : '暂无',
                  ],
                  ['结算单ID', row.settlementId ? String(row.settlementId) : '暂无'],
                ].map(([label, value]) => (
                  <div
                    key={label}
                    className="min-w-0 rounded-lg bg-salon-paper p-3 dark:bg-zinc-900"
                  >
                    <p className="text-xs text-zinc-500">{label}</p>
                    <p className="mt-2 break-words text-sm">{value}</p>
                  </div>
                ))}
              </div>
            </Card>
          </div>
        ) : null}
      </Drawer>
      <OrderDetailDrawer id={orderId} onClose={() => setOrderId(null)} />
    </>
  );
}
