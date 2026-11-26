/** 员工绩效工作区：独立劳动基数、原规则退款回冲、确认与月结，支持明细CSV导出。 */
import { useCallback, useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { commissionApi } from '@/shared/api/modules/commissionApi';
import { storeApi } from '@/shared/api/modules/systemApi';
import type { CommissionRecord, CommissionReport, CommissionRule } from '@/features/commission/model/commissionTypes';
import { commissionRuleSchema, commissionSettlementSchema, type CommissionRuleValues, type CommissionSettlementValues } from '@/features/commission/model/commissionSchemas';
import { Card } from '@/shared/ui/Card';
import { Button } from '@/shared/ui/Button';
import { Input } from '@/shared/ui/Input';
import { Select } from '@/shared/ui/Select';
import { Field } from '@/shared/ui/Field';
import { Table, type TableColumn } from '@/shared/ui/Table';
import { EmptyState } from '@/shared/ui/EmptyState';
import { StatCard } from '@/shared/ui/StatCard';
import { Badge } from '@/shared/ui/Badge';
import { formatCurrency } from '@/shared/lib/format';
import { useAuthStore } from '@/store/useAuthStore';

const SOURCE: Record<string, string> = { SERVICE: '服务履约', GOODS: '商品销售', RECHARGE: '充值销售' };
const STATUS: Record<string, string> = { NEEDS_RULE: '待配置规则', NEEDS_STAFF: '待补归属', PENDING_FUNDS: '待资金确认', PENDING: '待确认', CONFIRMED: '已确认', SETTLED: '已结算' };

function exportRecords(report: CommissionReport): void {
  const rows: (string | number)[][] = [['员工', '业务日期', '月份', '来源', '原单号', '项目', '角色', '业绩面额', '劳动基数', '经营净值', '份额', '提成', '规则版本', '方向', '状态'],
    ...report.records.map((r) => [r.staffName, r.businessDate, r.period, SOURCE[r.sourceType] ?? r.sourceType, r.sourceNo, r.itemName, r.staffRole, r.faceAmount, r.laborBasis, r.netBasis ?? '待确认', r.share, r.commissionAmount ?? '待确认', r.ruleVersion ?? '待配置', r.direction, STATUS[r.status] ?? r.status]),
    ['合计', '', '', '', '', '', '', report.faceAmount, '', '', '', report.commissionAmount]];
  const csv = '\ufeff' + rows.map((row) => row.map((value) => {
    const text = String(value ?? '');
    return '"' + (/^[=+@\-\t\r]/.test(text) ? "'" + text : text).replaceAll('"', '""') + '"';
  }).join(',')).join('\r\n');
  const url = URL.createObjectURL(new Blob([csv], { type: 'text/csv;charset=utf-8' })); const link = document.createElement('a'); link.href = url; link.download = '员工绩效.csv'; link.click(); setTimeout(() => URL.revokeObjectURL(url), 1000);
}

export function CommissionWorkspace() {
  const hasPermission = useAuthStore((state) => state.hasPermission);
  const [stores, setStores] = useState<{ value: string; label: string }[]>([]);
  const [storeId, setStoreId] = useState('');
  const [period, setPeriod] = useState(new Date().toLocaleDateString('sv-SE', { timeZone: 'Asia/Shanghai' }).slice(0, 7));
  const [sourceType, setSourceType] = useState('');
  const [report, setReport] = useState<CommissionReport | null>(null);
  const [rules, setRules] = useState<CommissionRule[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const { register, handleSubmit, watch, reset, formState: { errors, isSubmitting } } = useForm<CommissionRuleValues>({ resolver: zodResolver(commissionRuleSchema), defaultValues: { name: '', storeId: '', sourceType: 'SERVICE', mode: 'PERCENT', basis: 'LABOR', value: '', assistantShare: '0', refundClawback: 1, startDate: new Date().toLocaleDateString('sv-SE', { timeZone: 'Asia/Shanghai' }) } });
  const { register: registerSettlement, handleSubmit: handleSettlementSubmit, reset: resetSettlement, formState: { errors: settlementErrors, isSubmitting: settling } } = useForm<CommissionSettlementValues>({ resolver: zodResolver(commissionSettlementSchema), defaultValues: { reason: '' } });

  const load = useCallback(async () => {
    setLoading(true); setError('');
    try {
      const data = await commissionApi.report({ storeId: storeId || undefined, period, sourceType: sourceType || undefined }); setReport(data);
      if (hasPermission('biz:commission:rule')) setRules(await commissionApi.rules());
    } catch (e) { setError(e instanceof Error ? e.message : '绩效加载失败'); } finally { setLoading(false); }
  }, [storeId, period, sourceType, hasPermission]);
  useEffect(() => { void storeApi.options().then((data) => setStores(data.map((s) => ({ value: String(s.value), label: s.label })))).catch(() => setError('门店加载失败')); }, []);
  useEffect(() => { void load(); }, [load]);

  async function addRule(values: CommissionRuleValues) {
    try { const id = await commissionApi.addRule({ name: values.name, storeId: values.storeId || undefined, sourceType: values.sourceType, mode: values.mode, basis: values.basis, rate: values.mode === 'PERCENT' ? Number(values.value) / 100 : undefined, fixedAmount: values.mode === 'FIXED' ? Number(values.value) : undefined, assistantShare: Number(values.assistantShare) / 100, refundClawback: values.refundClawback, startDate: values.startDate }); await commissionApi.publish(id); reset(); await load(); } catch (e) { setError(e instanceof Error ? e.message : '规则保存失败'); }
  }
  async function settle(values: CommissionSettlementValues) {
    try { await commissionApi.settle({ storeId, period, reason: values.reason }); resetSettlement(); await load(); } catch (e) { setError(e instanceof Error ? e.message : '结算失败'); }
  }
  const columns: TableColumn<CommissionRecord>[] = [
    { title: '员工 / 角色', render: (r) => <div>{r.staffName}<div className="text-xs text-zinc-500">{r.staffRole}</div></div> },
    { title: '业务来源', render: (r) => <div>{SOURCE[r.sourceType]}<div className="text-xs text-zinc-500">{r.sourceNo}</div></div> },
    { title: '项目 / 日期', render: (r) => <div>{r.itemName}<div className="text-xs text-zinc-500">{r.businessDate}</div></div> },
    { title: '面额 / 劳动基数', render: (r) => <div>{formatCurrency(r.faceAmount)}<div className="text-xs text-zinc-500">{formatCurrency(r.laborBasis)}</div></div>, align: 'right' },
    { title: '应计提成', render: (r) => r.commissionAmount == null ? '待确认' : formatCurrency(r.commissionAmount), align: 'right' },
    { title: '状态', render: (r) => <Badge tone={r.status === 'SETTLED' ? 'success' : 'neutral'}>{STATUS[r.status] ?? r.status}</Badge> },
    { title: '操作', render: (r) => r.status === 'PENDING' && hasPermission('biz:commission:confirm') ? <Button size="sm" variant="secondary" onClick={() => void commissionApi.confirm(r.id).then(load).catch((e: unknown) => setError(e instanceof Error ? e.message : '确认失败'))}>确认</Button> : <span className="text-xs text-zinc-500">{r.direction}</span> },
  ];
  return <div className="space-y-4">
    <div><h1 className="text-xl font-semibold">员工绩效</h1><p className="text-sm text-zinc-500">劳动计提基数独立于平台费用；退款按成交时原规则回冲，月结记录保留审计快照。</p></div>
    <Card><div className="grid gap-3 md:grid-cols-4"><Select value={storeId} onChange={(e) => setStoreId(e.target.value)}><option value="">全部授权门店</option>{stores.map((s) => <option key={s.value} value={s.value}>{s.label}</option>)}</Select><Input type="month" value={period} onChange={(e) => setPeriod(e.target.value)} /><Select value={sourceType} onChange={(e) => setSourceType(e.target.value)}><option value="">全部业务来源</option>{Object.entries(SOURCE).map(([value, label]) => <option key={value} value={value}>{label}</option>)}</Select><Button variant="secondary" onClick={() => report && exportRecords(report)}>导出明细 CSV</Button></div></Card>
    {error ? <div className="rounded-lg bg-rose-50 p-3 text-sm text-rose-700">{error}<Button variant="ghost" size="sm" onClick={() => void load()}>重试</Button></div> : null}
    {report ? <div className="grid gap-3 md:grid-cols-4"><StatCard label="业绩面额" value={formatCurrency(report.faceAmount)} /><StatCard label="应计提成" value={formatCurrency(report.commissionAmount)} /><StatCard label="待确认 / 待处理" value={String(report.pendingCount)} /><StatCard label="已结算" value={formatCurrency(report.settledAmount)} /></div> : null}
    <Table columns={columns} data={report?.records ?? []} loading={loading} rowKey={(r) => r.id} empty={<EmptyState title="暂无绩效记录" description="订单支付或充值成功后自动生成，缺规则或人员会列为待处理。" />} />
    {hasPermission('biz:commission:settle') ? <Card title="月度结算"><form onSubmit={handleSettlementSubmit(settle)} className="flex flex-wrap items-start gap-3"><Field label="结算说明" required error={settlementErrors.reason?.message} className="w-full max-w-md"><Input {...registerSettlement('reason')} invalid={!!settlementErrors.reason} placeholder="填写本次月结说明" /></Field><Button type="submit" className="mt-6" loading={settling} disabled={!storeId || !period}>结算所选门店与月份</Button></form><p className="mt-2 text-xs text-zinc-500">该月全部记录确认后才能结算。已结算原单不重写，跨期退款进入当前月份调整。</p></Card> : null}
    {hasPermission('biz:commission:rule') ? <Card title="提成规则"><form onSubmit={handleSubmit(addRule)} className="grid gap-3 md:grid-cols-3"><Field label="规则名称" required error={errors.name?.message}><Input {...register('name')} /></Field><Field label="适用门店"><Select {...register('storeId')}><option value="">租户默认</option>{stores.map((s) => <option key={s.value} value={s.value}>{s.label}</option>)}</Select></Field><Field label="业务来源"><Select {...register('sourceType')}>{Object.entries(SOURCE).map(([value, label]) => <option key={value} value={value}>{label}</option>)}</Select></Field><Field label="计算模式"><Select {...register('mode')}><option value="PERCENT">按比例</option><option value="FIXED">每单位固定金额</option></Select></Field><Field label="计提基数"><Select {...register('basis')}><option value="LABOR">独立劳动基数 / 充值本金</option><option value="NET" disabled>经营净值（待开放）</option></Select></Field><Field label={watch('mode') === 'PERCENT' ? '提成比例（%）' : '固定金额'} required error={errors.value?.message}><Input inputMode="decimal" {...register('value')} /></Field><Field label="助理份额（%）" error={errors.assistantShare?.message}><Input inputMode="decimal" {...register('assistantShare')} /></Field><Field label="退款政策"><Select {...register('refundClawback', { valueAsNumber: true })}><option value={1}>按原规则冲回</option><option value={0}>保留劳动报酬</option></Select></Field><Field label="生效日期" required error={errors.startDate?.message}><Input type="date" {...register('startDate')} /></Field><Button loading={isSubmitting} type="submit">保存并发布</Button></form><div className="mt-4 space-y-2">{rules.map((rule) => <div key={String(rule.id)} className="flex justify-between rounded-lg bg-stone-50 p-3 text-sm dark:bg-zinc-900"><span>{rule.name} · {SOURCE[rule.sourceType]} · {rule.mode === 'PERCENT' ? `${Number(rule.rate ?? 0) * 100}%` : formatCurrency(rule.fixedAmount)}</span><Badge>{rule.status === 'PUBLISHED' ? '已发布' : '草稿'} v{rule.versionNo}</Badge></div>)}</div></Card> : null}
  </div>;
}
