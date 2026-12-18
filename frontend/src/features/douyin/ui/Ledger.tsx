import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { syncSchema, type SyncResult } from '../model/douyinSchemas';
import { douyinApi } from '@/shared/api/modules/douyinApi';
import { formatCurrency as money } from '@/shared/lib/format';
import { Card } from '@/shared/ui/Card';
import { Button } from '@/shared/ui/Button';
import { Input } from '@/shared/ui/Input';
import { Field } from '@/shared/ui/Field';
import { Table } from '@/shared/ui/Table';
import { Pagination } from '@/shared/ui/Pagination';

export function Ledger({ store }: { store: string }) {
  const [output, setOutput] = useState<SyncResult>();
  const [page, setPage] = useState(1);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm({
    resolver: zodResolver(syncSchema),
    defaultValues: {
      billDate: new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Shanghai' }).format(new Date()),
    },
  });
  async function load(date?: string) {
    setBusy(true);
    setError('');
    setOutput(undefined);
    setPage(1);
    try {
      setOutput(await (date ? douyinApi.sync(store, date) : douyinApi.probe(store)));
    } catch (e) {
      setError(e instanceof Error ? e.message : '查询失败');
    } finally {
      setBusy(false);
    }
  }
  return (
    <Card
      title="预计分账核对"
      extra={
        <Button size="sm" variant="secondary" disabled={busy} onClick={() => load()}>
          检测连接
        </Button>
      }
    >
      <form
        className="flex flex-wrap items-end gap-3"
        onSubmit={handleSubmit((v) => load(v.billDate))}
      >
        <Field label="核销日期" error={errors.billDate?.message}>
          <Input
            type="date"
            disabled={busy}
            invalid={!!errors.billDate}
            {...register('billDate', { onChange: () => setOutput(undefined) })}
          />
        </Field>
        <Button type="submit" loading={isSubmitting} disabled={busy}>
          {output?.more ? '继续拉取' : '同步并比对'}
        </Button>
        <p className="text-xs text-zinc-500 dark:text-zinc-400">
          按券与订单核对支付金额。预计分账不等于银行到账。
        </p>
      </form>
      {error && (
        <p role="alert" className="mt-3 text-rose-500">
          {error}
        </p>
      )}
      {output && <p className="my-3 text-sm">{output.message}</p>}
      {output?.records && (
        <>
          <Table
            rowKey={(r, k) => r.ledgerId ?? r.orderNo ?? k}
            data={output.records.slice((page - 1) * 10, page * 10)}
            columns={[
              { title: '平台订单', render: (r) => r.platformOrder ?? '暂无' },
              { title: '本地订单', render: (r) => r.orderNo ?? '暂无' },
              { title: '平台支付', render: (r) => (r.paid == null ? '暂无' : money(r.paid)) },
              {
                title: '本地实付',
                render: (r) => (r.buyerPaid == null ? '暂无' : money(r.buyerPaid)),
              },
              { title: '比对结果', render: (r) => r.comparison },
            ]}
          />
          <Pagination
            pageNum={page}
            pageSize={10}
            total={output.records.length}
            onChange={setPage}
          />
        </>
      )}
    </Card>
  );
}
