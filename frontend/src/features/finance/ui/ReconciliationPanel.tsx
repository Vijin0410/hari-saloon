import { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { reconciliationApi } from '@/shared/api/modules/reconciliationApi';
import type { FinanceQuery } from '@/features/finance/model/financeTypes';
import type { ReconStatement, ReconStatementLine } from '@/features/finance/model/reconciliationTypes';
import { reconcilePaymentSchema, statementPayloadSchema, statementUploadSchema, type ReconcilePaymentValues, type StatementPayload } from '@/features/finance/model/reconciliationSchemas';
import { useAuthStore } from '@/store/useAuthStore';
import { Card } from '@/shared/ui/Card';
import { Field } from '@/shared/ui/Field';
import { Input } from '@/shared/ui/Input';
import { Button } from '@/shared/ui/Button';
import { Table } from '@/shared/ui/Table';
import { Modal } from '@/shared/ui/Modal';
import { Pagination } from '@/shared/ui/Pagination';
import { RequestError } from '@/shared/ui/RequestError';
import { formatCurrency } from '@/shared/lib/format';
const status: Record<string, string> = { MATCHED: '已匹配', EXCEPTION: '有差异', IMPORTED: '已导入', PENDING: '待对账', UNMATCHED: '未匹配' };

/** 使用财务页相同查询范围；规范化账单由商户验证来源后导入。 */
export function ReconciliationPanel({ query, onChanged }: { query: FinanceQuery; onChanged?: () => void }) {
  const hasPermission = useAuthStore((s) => s.hasPermission);
  const [page, setPage] = useState(1);
  const [revision, setRevision] = useState(0);
  const [rows, setRows] = useState<ReconStatement[]>([]);
  const [total, setTotal] = useState(0);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const [detail, setDetail] = useState<ReconStatement | null>(null);
  const [confirmLine, setConfirmLine] = useState<ReconStatementLine | null>(null);
  const [upload, setUpload] = useState<StatementPayload | null>(null);
  const [actionError, setActionError] = useState('');
  const [importing, setImporting] = useState(false);
  const uploadForm = useForm<{ fileName: string }>({ resolver: zodResolver(statementUploadSchema), defaultValues: { fileName: '' } });
  useEffect(() => {
    let active = true;
    setLoading(true);
    reconciliationApi.statements({ ...query, pageNum: page, pageSize: 10 }).then((data) => {
      if (active) { setRows(data.list); setTotal(data.total); setError(''); }
    }).catch((e: unknown) => { if (active) setError(e instanceof Error ? e.message : '加载对账批次失败'); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [query, page, revision]);
  const reload = () => setRevision((v) => v + 1);
  async function show(id: string) { try { setDetail(await reconciliationApi.detail(id)); setActionError(''); } catch (e: unknown) { setActionError(e instanceof Error ? e.message : '读取失败'); } }
  async function importBill() {
    if (!upload) return;
    setImporting(true);
    try { setDetail(await reconciliationApi.importStatement(upload)); setUpload(null); uploadForm.reset(); setActionError(''); reload(); onChanged?.(); }
    catch (e: unknown) { setActionError(e instanceof Error ? e.message : '导入失败'); }
    finally { setImporting(false); }
  }
  return <Card title="平台对账与到账" extra={<Button variant="secondary" onClick={reload}>刷新对账</Button>}>
    <div className="space-y-4">
      <p className="text-sm text-zinc-500">支付成功与费用确认独立。交易净额、平台结算到账、银行到账分别核对；金额未知时保持待确认。</p>
      {hasPermission('biz:pay:reconcile:import') ? <form className="rounded-lg bg-stone-50 p-3 dark:bg-zinc-900" onSubmit={uploadForm.handleSubmit(importBill)}>
        <Field label="导入规范化平台账单" error={uploadForm.formState.errors.fileName?.message}>
          <Input type="file" accept=".json,application/json" invalid={!!uploadForm.formState.errors.fileName} onChange={async (e) => {
            const file = e.target.files?.[0]; setUpload(null); uploadForm.setValue('fileName', file?.name || '');
            if (!file) return;
            try { const parsed = statementPayloadSchema.safeParse(JSON.parse(await file.text()) as unknown); if (!parsed.success) throw new Error('账单字段不完整，请使用规范化交易账单文件'); setUpload(parsed.data); uploadForm.clearErrors(); }
            catch (failure: unknown) { uploadForm.setError('fileName', { message: failure instanceof Error ? failure.message : '文件解析失败' }); }
          }} />
        </Field>
        {upload ? <p className="my-2 text-sm">{upload.statementDate} · {upload.channel} · {upload.lines.length} 笔，门店 {upload.storeId}</p> : null}
        <Button type="submit" loading={importing} disabled={!upload}>核对并导入</Button>
      </form> : null}
      {actionError ? <p role="alert" className="text-sm text-rose-600">{actionError}</p> : null}
      {error ? <RequestError message={error} onRetry={reload} /> : <>
        <Table data={rows} rowKey={(r) => r.id} loading={loading} columns={[
          { title: '账单', render: (r) => <div>{r.statementDate}<p className="text-xs text-zinc-500">{r.channel} · {r.statementNo}</p></div> },
          { title: '匹配', render: (r) => `${status[r.status] || r.status} · ${r.matchedCount}/${r.totalCount}` },
          { title: '原交易面额', align: 'right', render: (r) => formatCurrency(r.totalAmount) },
          { title: '平台结算到账', align: 'right', render: (r) => r.platformSettleAmount == null ? '待确认' : formatCurrency(r.platformSettleAmount) },
          { title: '银行到账', align: 'right', render: (r) => r.bankSettleAmount == null ? '待确认' : formatCurrency(r.bankSettleAmount) },
          { title: '操作', align: 'right', render: (r) => <Button variant="ghost" onClick={() => void show(r.id)}>查看差异</Button> },
        ]} />
        <Pagination pageNum={page} pageSize={10} total={total} onChange={setPage} />
      </>}
    </div>
    <Modal open={!!detail} title="平台账单匹配详情" onClose={() => setDetail(null)} maxWidthClassName="max-w-6xl">
      {detail ? <Table data={detail.lines || []} rowKey={(r) => r.id} columns={[
        { title: '交易', render: (r) => <div>{r.outTradeNo}<p className="text-xs text-zinc-500">{r.transactionId}</p></div> },
        { title: '费前所得', align: 'right', render: (r) => r.merchantGrossAmount == null ? '待确认' : formatCurrency(r.merchantGrossAmount) },
        { title: '手续费', align: 'right', render: (r) => r.feeAmount == null ? '待确认' : formatCurrency(r.feeAmount) },
        { title: '交易净额', align: 'right', render: (r) => r.merchantAmount == null ? '待确认' : formatCurrency(r.merchantAmount) },
        { title: '差异', render: (r) => r.differenceReason || status[r.matchStatus] || '暂无' },
        { title: '处理', render: (r) => r.payRecordId && hasPermission('biz:pay:reconcile:confirm') ? <Button variant="ghost" onClick={() => setConfirmLine(r)}>费用审核</Button> : '暂无' },
      ]} /> : null}
    </Modal>
    {detail && confirmLine ? <FeeConfirmation line={confirmLine} statement={detail} onClose={() => setConfirmLine(null)} onSaved={() => { setConfirmLine(null); void show(detail.id); reload(); onChanged?.(); }} /> : null}
  </Card>;
}

function FeeConfirmation({ line, statement, onClose, onSaved }: { line: ReconStatementLine; statement: ReconStatement; onClose: () => void; onSaved: () => void }) {
  const [error, setError] = useState('');
  const { register, handleSubmit, formState: { errors, isSubmitting } } = useForm<ReconcilePaymentValues>({ resolver: zodResolver(reconcilePaymentSchema), defaultValues: {
    merchantAccountId: statement.merchantAccountId, transactionId: line.transactionId,
    merchantGrossAmount: String(line.merchantGrossAmount ?? ''), feeAmount: String(line.feeAmount ?? ''), merchantAmount: String(line.merchantAmount ?? ''), settleDate: '', reason: '', evidenceReference: '',
  } });
  return <Modal open title="审核支付费用" onClose={onClose}><form className="space-y-4" onSubmit={handleSubmit(async (v) => {
    try { await reconciliationApi.confirm(line.payRecordId!, { ...v, merchantGrossAmount: Number(v.merchantGrossAmount), feeAmount: Number(v.feeAmount), merchantAmount: Number(v.merchantAmount), settleDate: v.settleDate || undefined, statementBatchId: statement.id }); onSaved(); }
    catch (e: unknown) { setError(e instanceof Error ? e.message : '费用确认失败'); }
  })}>
    <p className="text-sm text-zinc-500">人工审核保留原账单及差异审计；不会把人工凭证当作平台自动匹配。</p>
    <div className="grid gap-3 sm:grid-cols-2">
      <Field label="渠道商户号" error={errors.merchantAccountId?.message}><Input {...register('merchantAccountId')} invalid={!!errors.merchantAccountId} /></Field>
      <Field label="渠道交易号" error={errors.transactionId?.message}><Input {...register('transactionId')} invalid={!!errors.transactionId} /></Field>
      <Field label="商家费前所得" required error={errors.merchantGrossAmount?.message}><Input inputMode="decimal" {...register('merchantGrossAmount')} invalid={!!errors.merchantGrossAmount} /></Field>
      <Field label="手续费" required error={errors.feeAmount?.message}><Input inputMode="decimal" {...register('feeAmount')} invalid={!!errors.feeAmount} /></Field>
      <Field label="交易净额" required error={errors.merchantAmount?.message}><Input inputMode="decimal" {...register('merchantAmount')} invalid={!!errors.merchantAmount} /></Field>
      <Field label="结算日期" error={errors.settleDate?.message}><Input type="date" {...register('settleDate')} invalid={!!errors.settleDate} /></Field>
    </div>
    <Field label="审核说明" required error={errors.reason?.message}><Input {...register('reason')} invalid={!!errors.reason} /></Field>
    <Field label="凭证引用" required error={errors.evidenceReference?.message}><Input {...register('evidenceReference')} invalid={!!errors.evidenceReference} /></Field>
    {error ? <p role="alert" className="text-sm text-rose-600">{error}</p> : null}
    <div className="flex justify-end gap-2"><Button variant="secondary" onClick={onClose}>取消</Button><Button type="submit" loading={isSubmitting}>确认费用并保留审计</Button></div>
  </form></Modal>;
}
