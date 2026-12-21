import { TradeNo } from '@/shared/ui/TradeNo';
/** 员工绩效工作区：独立劳动基数、原规则退款回冲、确认与月结，支持明细CSV导出。 */
import { useCallback, useEffect, useRef, useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { commissionCsv } from '../model/commissionCsv';
import { commissionApi } from '@/shared/api/modules/commissionApi';
import { storeApi } from '@/shared/api/modules/systemApi';
import type {
  CommissionRecord,
  CommissionReport,
  CommissionRule,
} from '@/features/commission/model/commissionTypes';
import {
  commissionRuleSchema,
  commissionSettlementSchema,
  type CommissionRuleValues,
  type CommissionSettlementValues,
} from '@/features/commission/model/commissionSchemas';
import { CommissionReportPanels } from './CommissionReportPanels';
import { CommissionDetailDrawer } from './CommissionDetailDrawer';
import { Pagination } from '@/shared/ui/Pagination';
import { Card } from '@/shared/ui/Card';
import { Button } from '@/shared/ui/Button';
import { Input } from '@/shared/ui/Input';
import { Select } from '@/shared/ui/Select';
import { Field } from '@/shared/ui/Field';
import { Table, type TableColumn } from '@/shared/ui/Table';
import { EmptyState } from '@/shared/ui/EmptyState';
import { Badge } from '@/shared/ui/Badge';
import { formatCurrency } from '@/shared/lib/format';
import { useAuthStore } from '@/store/useAuthStore';

const SOURCE: Record<string, string> = {
  SERVICE: '服务履约',
  GOODS: '商品销售',
  RECHARGE: '充值销售',
};
const STATUS: Record<string, string> = {
  NEEDS_RULE: '待配置规则',
  NEEDS_STAFF: '待补归属',
  PENDING_FUNDS: '待资金确认',
  PENDING: '待确认',
  CONFIRMED: '已确认',
  SETTLED: '已结算',
};

function exportRecords(records: CommissionRecord[], filename: string): void {
  const csv = commissionCsv(records);
  const url = URL.createObjectURL(new Blob([csv], { type: 'text/csv;charset=utf-8' }));
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  document.body.append(link);
  link.click();
  link.remove();
  setTimeout(() => URL.revokeObjectURL(url), 10000);
}

function filterDecimal(event: React.FormEvent<HTMLInputElement>) {
  event.currentTarget.value = event.currentTarget.value.replace(/[^0-9.]/g, '');
}
export function CommissionWorkspace() {
  const hasPermission = useAuthStore((state) => state.hasPermission);
  const [stores, setStores] = useState<{ value: string; label: string }[]>([]);
  const [storeId, setStoreId] = useState('');
  const [period, setPeriod] = useState(
    new Date().toLocaleDateString('sv-SE', { timeZone: 'Asia/Shanghai' }).slice(0, 7),
  );
  const [sourceType, setSourceType] = useState('');
  const [pageNum, setPageNum] = useState(1);
  const [staff, setStaff] = useState<{ id: string; name: string } | null>(null);
  const [status, setStatus] = useState('');
  const [detailId, setDetailId] = useState<string | null>(null);
  const [exporting, setExporting] = useState(false);
  const requestId = useRef(0);
  const [report, setReport] = useState<CommissionReport | null>(null);
  const [rules, setRules] = useState<CommissionRule[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const {
    register,
    handleSubmit,
    watch,
    reset,
    formState: { errors, isSubmitting },
  } = useForm<CommissionRuleValues>({
    resolver: zodResolver(commissionRuleSchema),
    defaultValues: {
      name: '',
      storeId: '',
      sourceType: 'SERVICE',
      mode: 'PERCENT',
      basis: 'LABOR',
      value: '',
      assistantShare: '0',
      refundClawback: 1,
      startDate: new Date().toLocaleDateString('sv-SE', { timeZone: 'Asia/Shanghai' }),
    },
  });
  const {
    register: registerSettlement,
    handleSubmit: handleSettlementSubmit,
    reset: resetSettlement,
    formState: { errors: settlementErrors, isSubmitting: settling },
  } = useForm<CommissionSettlementValues>({
    resolver: zodResolver(commissionSettlementSchema),
    defaultValues: { reason: '' },
  });

  const load = useCallback(async () => {
    const current = ++requestId.current;
    setLoading(true);
    setError('');
    setReport(null);
    try {
      if (!period) throw new Error('请选择统计月份');
      const data = await commissionApi.report({
        storeId: storeId || undefined,
        period,
        sourceType: sourceType || undefined,
        staffId: staff?.id,
        status: status || undefined,
        pageNum,
        pageSize: 20,
      });
      if (current === requestId.current) setReport(data);
    } catch (e) {
      if (current === requestId.current) setError(e instanceof Error ? e.message : '绩效加载失败');
    } finally {
      if (current === requestId.current) setLoading(false);
    }
  }, [storeId, period, sourceType, staff, status, pageNum]);
  useEffect(() => {
    let active = true;
    void storeApi
      .options()
      .then((data) => {
        if (active) setStores(data.map((s) => ({ value: String(s.value), label: s.label })));
      })
      .catch((e: unknown) => {
        if (active) setError(e instanceof Error ? e.message : '门店加载失败');
      });
    if (hasPermission('biz:commission:rule'))
      void commissionApi
        .rules()
        .then((data) => {
          if (active) setRules(data);
        })
        .catch((e: unknown) => {
          if (active) setError(e instanceof Error ? e.message : '规则加载失败');
        });
    return () => {
      active = false;
    };
  }, [hasPermission]);
  useEffect(() => {
    void load();
    return () => {
      requestId.current += 1;
    };
  }, [load]);
  async function download() {
    setExporting(true);
    setError('');
    try {
      const records = await commissionApi.export({
        storeId: storeId || undefined,
        period,
        sourceType: sourceType || undefined,
        staffId: staff?.id,
        status: status || undefined,
      });
      exportRecords(records, `员工绩效_${period}.csv`);
    } catch (e) {
      setError(e instanceof Error ? e.message : '导出失败');
    } finally {
      setExporting(false);
    }
  }

  async function addRule(values: CommissionRuleValues) {
    try {
      const id = await commissionApi.addRule({
        name: values.name,
        storeId: values.storeId || undefined,
        sourceType: values.sourceType,
        mode: values.mode,
        basis: values.basis,
        rate: values.mode !== 'FIXED' ? Number((Number(values.value) / 100).toFixed(4)) : undefined,
        tierThreshold: values.mode === 'TIERED' ? Number(values.tierThreshold) : undefined,
        tierRate:
          values.mode === 'TIERED' ? Number((Number(values.tierRate) / 100).toFixed(4)) : undefined,
        fixedAmount: values.mode === 'FIXED' ? Number(values.value) : undefined,
        assistantShare: Number(values.assistantShare) / 100,
        refundClawback: values.refundClawback,
        startDate: values.startDate,
      });
      await commissionApi.publish(id);
      reset();
      setRules(await commissionApi.rules());
      await load();
    } catch (e) {
      setError(e instanceof Error ? e.message : '规则保存失败');
    }
  }
  async function settle(values: CommissionSettlementValues) {
    try {
      await commissionApi.settle({ storeId, period, reason: values.reason });
      resetSettlement();
      await load();
    } catch (e) {
      setError(e instanceof Error ? e.message : '结算失败');
    }
  }
  const columns: TableColumn<CommissionRecord>[] = [
    {
      title: '员工 / 角色',
      render: (r) => (
        <div>
          {r.staffName}
          <div className="text-xs text-zinc-500">
            {(
              { MAIN: '主服务人员', ASSISTANT: '助理', SALES: '充值销售' } as Record<string, string>
            )[r.staffRole] ?? r.staffRole}
          </div>
        </div>
      ),
    },
    {
      title: '业务来源',
      render: (r) => (
        <div>
          {SOURCE[r.sourceType]}
          <div className="text-xs text-zinc-500">
            <TradeNo no={r.sourceNo} />
          </div>
        </div>
      ),
    },
    {
      title: '项目 / 日期',
      render: (r) => (
        <div>
          {r.itemName}
          <div className="text-xs text-zinc-500">{r.businessDate}</div>
        </div>
      ),
    },
    {
      title: '面额 / 劳动基数',
      render: (r) => (
        <div>
          {formatCurrency(r.faceAmount)}
          <div className="text-xs text-zinc-500">{formatCurrency(r.laborBasis)}</div>
        </div>
      ),
      align: 'right',
    },
    {
      title: '应计提成',
      render: (r) => (r.commissionAmount == null ? '待确认' : formatCurrency(r.commissionAmount)),
      align: 'right',
    },
    {
      title: '状态',
      render: (r) => (
        <Badge tone={r.status === 'SETTLED' ? 'success' : 'neutral'}>
          {STATUS[r.status] ?? r.status}
        </Badge>
      ),
    },
    {
      title: '详情',
      render: (r) => (
        <Button size="sm" variant="secondary" onClick={() => setDetailId(String(r.id))}>
          详情
        </Button>
      ),
    },
    {
      title: '操作',
      render: (r) =>
        r.status === 'PENDING' && hasPermission('biz:commission:confirm') ? (
          <Button
            size="sm"
            variant="secondary"
            onClick={() =>
              void commissionApi
                .confirm(r.id)
                .then(load)
                .catch((e: unknown) => setError(e instanceof Error ? e.message : '确认失败'))
            }
          >
            确认
          </Button>
        ) : (
          <span className="text-xs text-zinc-500">
            {(
              { ACCRUAL: '正常计提', REFUND: '退款回冲', CORRECTION: '人员更正' } as Record<
                string,
                string
              >
            )[r.direction] ?? r.direction}
          </span>
        ),
    },
  ];
  return (
    <div className="space-y-4">
      <div>
        <h1 className="text-xl font-semibold">员工绩效</h1>
        <p className="text-sm text-zinc-500">
          劳动计提基数独立于平台费用；退款按成交时原规则回冲，月结记录保留审计快照。
        </p>
      </div>
      <Card>
        <div className="grid gap-3 md:grid-cols-4">
          <Select
            value={storeId}
            onChange={(e) => {
              setStoreId(e.target.value);
              setStaff(null);
              setPageNum(1);
            }}
          >
            <option value="">全部授权门店</option>
            {stores.map((s) => (
              <option key={s.value} value={s.value}>
                {s.label}
              </option>
            ))}
          </Select>
          <Input
            type="month"
            value={period}
            onChange={(e) => {
              setPeriod(e.target.value);
              setPageNum(1);
            }}
          />
          <Select
            value={sourceType}
            onChange={(e) => {
              setSourceType(e.target.value);
              setPageNum(1);
            }}
          >
            <option value="">全部业务来源</option>
            {Object.entries(SOURCE).map(([value, label]) => (
              <option key={value} value={value}>
                {label}
              </option>
            ))}
          </Select>
          <Select
            aria-label="提成状态"
            value={status}
            onChange={(e) => {
              setStatus(e.target.value);
              setPageNum(1);
            }}
          >
            <option value="">全部状态</option>
            {Object.entries(STATUS).map(([value, label]) => (
              <option key={value} value={value}>
                {label}
              </option>
            ))}
          </Select>
          <Button
            variant="secondary"
            loading={exporting}
            disabled={!report || loading}
            onClick={() => void download()}
          >
            导出筛选明细 CSV
          </Button>
        </div>
      </Card>
      {error ? (
        <div className="rounded-lg bg-rose-50 p-3 text-sm text-rose-700">
          {error}
          <Button variant="ghost" size="sm" onClick={() => void load()}>
            重试
          </Button>
        </div>
      ) : null}
      {staff ? (
        <div className="flex items-center gap-3 text-sm">
          <Badge>当前员工：{staff.name}</Badge>
          <Button
            size="sm"
            variant="secondary"
            onClick={() => {
              setStaff(null);
              setPageNum(1);
            }}
          >
            查看全部授权员工
          </Button>
        </div>
      ) : null}
      {report ? (
        <CommissionReportPanels
          report={report}
          period={period}
          onStaff={(row) => {
            setStaff({ id: row.key, name: row.label });
            setPageNum(1);
          }}
        />
      ) : null}
      <Card
        title="绩效明细"
        extra={
          <span className="text-xs text-zinc-500">退款与人员更正归发生月份，已结算记录保留</span>
        }
      >
        {error && !report ? (
          <EmptyState title="绩效数据暂不可用" description="请处理上方错误后重试。" />
        ) : (
          <Table
            columns={columns}
            data={report?.records ?? []}
            loading={loading}
            rowKey={(r) => r.id}
            empty={
              <EmptyState
                title="暂无绩效记录"
                description="订单支付或充值成功后自动生成，缺规则或人员会列为待处理。"
              />
            }
          />
        )}
        {report ? (
          <Pagination pageNum={pageNum} pageSize={20} total={report.total} onChange={setPageNum} />
        ) : null}
      </Card>
      <CommissionDetailDrawer
        onResolved={() => {
          setDetailId(null);
          void load();
        }}
        id={detailId}
        onClose={() => setDetailId(null)}
      />
      {hasPermission('biz:commission:settle') ? (
        <Card title="月度结算">
          <form
            onSubmit={handleSettlementSubmit(settle)}
            className="flex flex-wrap items-start gap-3"
          >
            <Field
              label="结算说明"
              required
              error={settlementErrors.reason?.message}
              className="w-full max-w-md"
            >
              <Input
                {...registerSettlement('reason')}
                invalid={!!settlementErrors.reason}
                placeholder="填写本次月结说明"
              />
            </Field>
            <Button
              type="submit"
              className="mt-6"
              loading={settling}
              disabled={!storeId || !period}
            >
              结算所选门店与月份
            </Button>
          </form>
          <p className="mt-2 text-xs text-zinc-500">
            该月全部记录确认后才能结算。已结算原单不重写，跨期退款进入当前月份调整。
          </p>
        </Card>
      ) : null}
      {hasPermission('biz:commission:rule') ? (
        <Card title="提成规则">
          <form onSubmit={handleSubmit(addRule)} className="grid gap-3 md:grid-cols-3">
            <Field label="规则名称" required error={errors.name?.message}>
              <Input {...register('name')} />
            </Field>
            <Field label="适用门店">
              <Select {...register('storeId')}>
                <option value="">租户默认</option>
                {stores.map((s) => (
                  <option key={s.value} value={s.value}>
                    {s.label}
                  </option>
                ))}
              </Select>
            </Field>
            <Field label="业务来源">
              <Select {...register('sourceType')}>
                {Object.entries(SOURCE).map(([value, label]) => (
                  <option key={value} value={value}>
                    {label}
                  </option>
                ))}
              </Select>
            </Field>
            <Field label="计算模式">
              <Select {...register('mode')}>
                <option value="PERCENT">按比例</option>
                <option value="TIERED">单行超额阶梯</option>
                <option value="FIXED">每单位固定金额</option>
              </Select>
            </Field>
            <Field label="计提基数">
              <Select {...register('basis')}>
                <option value="LABOR">独立劳动基数 / 充值本金</option>
                <option value="NET" disabled>
                  经营净值（待开放）
                </option>
              </Select>
            </Field>
            <Field
              label={watch('mode') === 'FIXED' ? '固定金额' : '基础提成比例（%）'}
              required
              error={errors.value?.message}
            >
              <Input
                type="text"
                inputMode="decimal"
                invalid={!!errors.value}
                {...register('value')}
                onInput={filterDecimal}
              />
            </Field>
            {watch('mode') === 'TIERED' && (
              <>
                <Field label="分档门槛（元）" required error={errors.tierThreshold?.message}>
                  <Input
                    type="text"
                    inputMode="decimal"
                    invalid={!!errors.tierThreshold}
                    {...register('tierThreshold')}
                    onInput={filterDecimal}
                  />
                </Field>
                <Field label="超额部分比例（%）" required error={errors.tierRate?.message}>
                  <Input
                    type="text"
                    inputMode="decimal"
                    invalid={!!errors.tierRate}
                    {...register('tierRate')}
                    onInput={filterDecimal}
                  />
                </Field>
                <p className="self-center text-xs text-zinc-500">
                  每个服务或商品行、每笔充值分别计算。门槛以内按基础比例，超出部分按超额比例，再分给主助。
                </p>
              </>
            )}
            <Field label="助理份额（%）" error={errors.assistantShare?.message}>
              <Input
                type="text"
                inputMode="decimal"
                invalid={!!errors.assistantShare}
                {...register('assistantShare')}
                onInput={filterDecimal}
              />
            </Field>
            <Field label="退款政策">
              <Select {...register('refundClawback', { valueAsNumber: true })}>
                <option value={1}>按原规则冲回</option>
                <option value={0}>保留劳动报酬</option>
              </Select>
            </Field>
            <Field label="生效日期" required error={errors.startDate?.message}>
              <Input type="date" {...register('startDate')} />
            </Field>
            <Button loading={isSubmitting} type="submit">
              保存并发布
            </Button>
          </form>
          <div className="mt-4 space-y-2">
            {rules.map((rule) => (
              <div
                key={String(rule.id)}
                className="flex justify-between rounded-lg bg-stone-50 p-3 text-sm dark:bg-zinc-900"
              >
                <span>
                  {rule.name} · {SOURCE[rule.sourceType]} ·{' '}
                  {rule.mode === 'TIERED'
                    ? formatCurrency(rule.tierThreshold) +
                      ' 以内 ' +
                      Number((Number(rule.rate) * 100).toFixed(2)) +
                      '%，超出部分 ' +
                      Number((Number(rule.tierRate) * 100).toFixed(2)) +
                      '%'
                    : rule.mode === 'PERCENT'
                      ? `${Number(rule.rate ?? 0) * 100}%`
                      : formatCurrency(rule.fixedAmount)}
                </span>
                <Badge>
                  {rule.status === 'PUBLISHED' ? '已发布' : '草稿'} v{rule.versionNo}
                </Badge>
              </div>
            ))}
          </div>
        </Card>
      ) : null}
    </div>
  );
}
