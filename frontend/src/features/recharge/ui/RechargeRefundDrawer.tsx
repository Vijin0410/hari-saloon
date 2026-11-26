/** 从原充值单找回退款记录；先预览剩余权益，再发起原路退款或确认线下凭证。 */
import { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import type { EntityId } from '@/features/system/model/systemTypes';
import type { RechargeRefundVO } from '@/features/recharge/model/rechargeTypes';
import { rechargeRefundSchema, rechargeRefundEvidenceSchema, type RechargeRefundValues, type RechargeRefundEvidenceValues } from '@/features/recharge/model/rechargeRefundSchemas';
import { rechargeApi } from '@/shared/api/modules/rechargeApi';
import { formatCurrency } from '@/shared/lib/format';
import { Badge } from '@/shared/ui/Badge';
import { Button } from '@/shared/ui/Button';
import { Card } from '@/shared/ui/Card';
import { Drawer } from '@/shared/ui/Drawer';
import { Field } from '@/shared/ui/Field';
import { Input } from '@/shared/ui/Input';
import { Select } from '@/shared/ui/Select';

interface RechargeRefundDrawerProps {
  rechargeId: EntityId | null;
  onClose: () => void;
  onChanged: () => void;
}

const STATUS_LABEL: Record<string, string> = { REQUESTED: '待线下确认', PROCESSING: '原路退款处理中', FAILED: '退款失败，可原单重试', SUCCESS: '退款已完成' };

export function RechargeRefundDrawer({ rechargeId, onClose, onChanged }: RechargeRefundDrawerProps) {
  const [record, setRecord] = useState<RechargeRefundVO | null>(null);
  const [preview, setPreview] = useState<RechargeRefundVO | null>(null);
  const [loading, setLoading] = useState(false);
  const [actionLoading, setActionLoading] = useState(false);
  const [error, setError] = useState('');
  const form = useForm<RechargeRefundValues>({ resolver: zodResolver(rechargeRefundSchema), defaultValues: { refundType: 'RETURN_CARD', reason: '' } });
  const evidence = useForm<RechargeRefundEvidenceValues>({ resolver: zodResolver(rechargeRefundEvidenceSchema), defaultValues: { evidenceReference: '' } });
  const type = form.watch('refundType');

  useEffect(() => {
    if (rechargeId === null) return;
    let active = true;
    setLoading(true); setError(''); setRecord(null); setPreview(null); form.reset(); evidence.reset();
    rechargeApi.refunds(rechargeId).then(async (records) => {
      if (!active) return;
      if (records.length) setRecord(records[0]);
      else {
        const result = await rechargeApi.refundPreview(rechargeId, 'RETURN_CARD');
        if (active) setPreview(result);
      }
    }).catch((reason: unknown) => { if (active) setError(reason instanceof Error ? reason.message : '退款信息加载失败'); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [rechargeId, form, evidence]);

  useEffect(() => {
    if (rechargeId === null || record || loading) return;
    let active = true;
    setPreview(null); setError('');
    rechargeApi.refundPreview(rechargeId, type).then((result) => { if (active) setPreview(result); })
      .catch((reason: unknown) => { if (active) setError(reason instanceof Error ? reason.message : '当前权益不能按此方式退款'); });
    return () => { active = false; };
  }, [rechargeId, type, record, loading]);

  async function perform(action: () => Promise<RechargeRefundVO>) {
    setActionLoading(true); setError('');
    try { setRecord(await action()); onChanged(); }
    catch (reason: unknown) { setError(reason instanceof Error ? reason.message : '退款处理失败'); }
    finally { setActionLoading(false); }
  }

  const value = record ?? preview;
  return (
    <Drawer open={rechargeId !== null} onClose={onClose} title="充值退卡与撤销" width="560px">
      <div className="space-y-4">
        {loading ? <p className="text-sm text-zinc-500">正在加载退款信息…</p> : null}
        {error ? <p role="alert" className="rounded-lg bg-rose-50 p-3 text-sm text-rose-700 dark:bg-rose-950/40 dark:text-rose-300">{error}</p> : null}
        {value ? <Card title="本次退回与权益收回" extra={record ? <Badge tone={record.status === 'SUCCESS' ? 'success' : 'warning'}>{STATUS_LABEL[record.status ?? ''] ?? record.status}</Badge> : undefined}>
          <div className="text-xs text-zinc-500">退回顾客本金</div>
          <div className="mt-1 text-[28px] font-bold">{formatCurrency(value.principalAmount)}</div>
          <div className="mt-4 grid grid-cols-2 gap-3">
            <div className="rounded-md bg-stone-50 p-3 dark:bg-zinc-900"><div className="text-xs text-zinc-500">收回赠送（含冻结）</div><div className="mt-1 font-semibold">{formatCurrency(value.giftAmount)}</div></div>
            <div className="rounded-md bg-stone-50 p-3 dark:bg-zinc-900"><div className="text-xs text-zinc-500">收回冻结赠送</div><div className="mt-1 font-semibold">{formatCurrency(value.frozenAmount)}</div></div>
          </div>
          <p className="mt-3 text-xs text-zinc-500">建立退款单后，该批次权益暂停消费；资金退款成功后收回本次剩余权益。</p>
        </Card> : null}
        {!record && !loading ? <form className="space-y-4" onSubmit={form.handleSubmit((values) => { if (rechargeId !== null) return perform(() => rechargeApi.applyRefund(rechargeId, values)); })}>
          <Card title="退款申请"><div className="space-y-3">
            <Field label="处理方式" error={form.formState.errors.refundType?.message} required><Select {...form.register('refundType')}><option value="RETURN_CARD">剩余本金退卡</option><option value="REVERSAL">撤销未使用充值</option></Select></Field>
            <Field label="退款原因" error={form.formState.errors.reason?.message} required><Input {...form.register('reason')} invalid={Boolean(form.formState.errors.reason)} placeholder="填写退款原因及已确认的协议说明" /></Field>
          </div></Card>
          <Button type="submit" variant="danger" loading={actionLoading || form.formState.isSubmitting} disabled={!preview}>确认建立退款单</Button>
        </form> : null}
        {record ? <Card title="退款处理记录"><div className="space-y-3 text-sm">
          <p className="break-all text-zinc-500">{record.refundNo ?? '暂无退款单号'}</p>
          <p>{record.reason ?? '暂无退款原因'}</p>
          {record.lastError && record.status !== 'SUCCESS' ? <p className="text-amber-700">{record.lastError}</p> : null}
          {record.successTime ? <p className="text-zinc-500">完成时间：{record.successTime}</p> : null}
          {record.evidenceReference ? <p className="break-all text-zinc-500">退款凭证：{record.evidenceReference}</p> : null}
          {record.id && record.channel && record.status !== 'SUCCESS' ? <div className="flex gap-2"><Button variant="secondary" loading={actionLoading} onClick={() => { if (record.id) void perform(() => rechargeApi.queryRefund(record.id!)); }}>查询渠道结果</Button><Button loading={actionLoading} onClick={() => { if (record.id) void perform(() => rechargeApi.retryRefund(record.id!)); }}>以原退款单重试</Button></div> : null}
          {record.id && !record.channel && record.status !== 'SUCCESS' ? <form className="space-y-3" onSubmit={evidence.handleSubmit((values) => perform(() => rechargeApi.confirmOfflineRefund(record.id!, values.evidenceReference)))}>
            <Field label="线下退款凭证" error={evidence.formState.errors.evidenceReference?.message} required><Input {...evidence.register('evidenceReference')} invalid={Boolean(evidence.formState.errors.evidenceReference)} placeholder="填写转账流水或收款凭证编号" /></Field>
            <Button type="submit" loading={actionLoading || evidence.formState.isSubmitting}>确认资金已线下退回</Button>
          </form> : null}
        </div></Card> : null}
      </div>
    </Drawer>
  );
}
