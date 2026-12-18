/**
 * 收银员手输团购券、选择套餐并二次确认。店长可按核销流水撤销，未知结果只允许查验。
 */
import { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { TicketCheck, RefreshCw } from 'lucide-react';
import { useAuthStore } from '@/store/useAuthStore';
import { storeApi } from '@/shared/api/modules/systemApi';
import { douyinApi as api } from '@/shared/api/modules/douyinApi';
import type { StoreOption } from '@/features/system/model/systemTypes';
import { prepareSchema, cancelSchema, type Ticket } from '@/features/douyin/model/douyinSchemas';
import { Badge } from '@/shared/ui/Badge';
import { Button } from '@/shared/ui/Button';
import { Card } from '@/shared/ui/Card';
import { ConfirmDialog } from '@/shared/ui/ConfirmDialog';
import { EmptyState } from '@/shared/ui/EmptyState';
import { Field } from '@/shared/ui/Field';
import { Input } from '@/shared/ui/Input';
import { Modal } from '@/shared/ui/Modal';
import { Select } from '@/shared/ui/Select';
import { Table } from '@/shared/ui/Table';
import { Pagination } from '@/shared/ui/Pagination';
import { RequestError } from '@/shared/ui/RequestError';
import { PageLoading } from '@/shared/ui/PageLoading';

function message(e: unknown) {
  return e instanceof Error ? e.message : '请求失败，请刷新台账核对';
}
const status: Record<string, string> = {
  VERIFIED: '已核销',
  CANCELLED: '已撤销',
  VERIFYING: '核销中',
  CANCELLING: '撤销中',
  UNKNOWN: '核销待核对',
  CANCEL_UNKNOWN: '撤销待核对',
};

export function DouyinPage() {
  const [stores, setStores] = useState<StoreOption[]>();
  const [store, setStore] = useState('');
  const [error, setError] = useState('');
  const [retry, setRetry] = useState(0);
  useEffect(() => {
    let active = true;
    storeApi
      .options()
      .then((list) => {
        if (active) {
          setStores(list);
          setStore(String(list[0]?.value ?? ''));
          setError('');
        }
      })
      .catch((e) => {
        if (active) setError(message(e));
      });
    return () => {
      active = false;
    };
  }, [retry]);
  const current = stores?.find((s) => String(s.value) === store);
  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold">抖音团购核销</h1>
          <p className="mt-1 text-sm text-zinc-500 dark:text-zinc-400">
            普通单次团购券 · 仅登记平台履约，收银和提成需另行核对
          </p>
        </div>
        {current && (
          <Select
            aria-label="核销门店"
            className="max-w-xs"
            value={store}
            onChange={(e) => setStore(e.target.value)}
          >
            {stores?.map((s) => (
              <option key={s.value} value={s.value}>
                {s.label}
              </option>
            ))}
          </Select>
        )}
      </div>
      {error ? (
        <RequestError message={error} onRetry={() => setRetry((x) => x + 1)} />
      ) : !stores ? (
        <PageLoading />
      ) : current ? (
        <StoreVouchers key={store} store={store} name={current.label} />
      ) : (
        <EmptyState title="暂无可用门店" description="请联系管理员绑定门店。" />
      )}
    </div>
  );
}

function StoreVouchers({ store, name }: { store: string; name: string }) {
  const can = useAuthStore((s) => s.hasPermission);
  const prepare = useForm({ resolver: zodResolver(prepareSchema), defaultValues: { code: '' } });
  const cancel = useForm({ resolver: zodResolver(cancelSchema), defaultValues: { reason: '' } });
  const [choices, setChoices] = useState<Ticket[]>([]);
  const [target, setTarget] = useState<Ticket>();
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState('');
  const [error, setError] = useState('');
  const [loadError, setLoadError] = useState('');
  const [rows, setRows] = useState<Ticket[]>();
  const [page, setPage] = useState(1);
  const [total, setTotal] = useState(0);
  const [refresh, setRefresh] = useState(0);
  function reload() {
    setRefresh((x) => x + 1);
  }
  useEffect(() => {
    let active = true;
    api
      .page(store, page)
      .then((r) => {
        if (active) {
          setRows(r.list);
          setTotal(Number(r.total));
          setLoadError('');
        }
      })
      .catch((e) => {
        if (active) setLoadError(message(e));
      });
    return () => {
      active = false;
    };
  }, [store, page, refresh]);
  const inspect = prepare.handleSubmit(async ({ code }) => {
    setChoices([]);
    setError('');
    setNotice('');
    try {
      setChoices(await api.prepare(store, code));
      prepare.reset();
    } catch (e) {
      setError(message(e));
    }
  });
  async function change(row: Ticket, action: 'verify' | 'cancel' | 'check', reason = '') {
    setBusy(true);
    setError('');
    setNotice('');
    try {
      const result =
        action === 'cancel' ? await api.cancel(row.id, reason) : await api[action](row.id);
      if (['VERIFIED', 'CANCELLED'].includes(result.status))
        setNotice(
          result.title + ' · ' + status[result.status] + ' · ' + (result.verifyId ?? '暂无流水'),
        );
      else setError('平台结果待核对，请勿重复核销。请在下方台账查询状态。');
    } catch (e) {
      setError(message(e));
    } finally {
      setBusy(false);
      setTarget(undefined);
      setChoices([]);
      cancel.reset();
      setPage(1);
      reload();
    }
  }
  return (
    <>
      {can('biz:douyin:verify') && (
        <Card title="查验团购券" extra={<Badge tone="info">一次确认一张</Badge>}>
          <form onSubmit={inspect} className="flex flex-wrap items-end gap-3">
            <Field
              className="min-w-0 max-w-lg flex-1 basis-64"
              label="顾客出示的数字券码"
              error={prepare.formState.errors.code?.message}
            >
              <Input
                autoComplete="off"
                inputMode="numeric"
                type="text"
                clearable
                placeholder="输入数字券码，保留开头的 0"
                disabled={busy || prepare.formState.isSubmitting}
                invalid={!!prepare.formState.errors.code}
                {...prepare.register('code', { onChange: () => setChoices([]) })}
                onInput={(e) => {
                  e.currentTarget.value = e.currentTarget.value.replace(/[^0-9]/g, '');
                }}
              />
            </Field>
            <Button
              type="submit"
              icon={<TicketCheck size={17} />}
              loading={prepare.formState.isSubmitting}
              disabled={busy}
            >
              查验券码
            </Button>
          </form>
          {choices.length > 0 && (
            <div className="mt-4 space-y-2">
              <p className="text-xs text-zinc-500">
                请核对套餐，5 分钟内确认。多张券需逐次重新查验。
              </p>
              {choices.map((v) => (
                <div
                  key={v.id}
                  className="flex flex-wrap items-center justify-between gap-3 rounded-lg bg-salon-paper p-3 dark:bg-zinc-900"
                >
                  <div>
                    <Badge tone={v.demo ? 'warning' : 'info'}>
                      {v.demo ? '本地演示' : '抖音实券'}
                    </Badge>{' '}
                    <strong>{v.title}</strong>
                    <p className="mt-1 text-xs text-zinc-500">
                      券标识尾号 {v.certificateId.slice(-6)}
                    </p>
                  </div>
                  <Button disabled={busy} onClick={() => setTarget(v)}>
                    选择核销
                  </Button>
                </div>
              ))}
            </div>
          )}
        </Card>
      )}
      {notice && (
        <div
          role="status"
          className="rounded-lg bg-emerald-50 p-3 text-sm text-emerald-800 dark:bg-emerald-950 dark:text-emerald-200"
        >
          {notice}
        </div>
      )}
      {error && (
        <p role="alert" className="text-sm text-rose-600 dark:text-rose-300">
          {error}
        </p>
      )}
      <Card
        title="核销台账"
        extra={
          <Button variant="secondary" size="sm" icon={<RefreshCw size={14} />} onClick={reload}>
            刷新
          </Button>
        }
      >
        {loadError ? (
          <RequestError message={loadError} onRetry={reload} />
        ) : (
          <>
            <Table<Ticket>
              rowKey={(r) => r.id}
              data={rows ?? []}
              loading={!rows}
              empty={
                <EmptyState
                  title="暂无核销记录"
                  description="查验券码不会扣券，确认核销后可在此核对结果。"
                />
              }
              columns={[
                {
                  title: '套餐 / 券标识',
                  render: (r) => (
                    <>
                      {r.demo && <Badge tone="warning">演示</Badge>} {r.title}
                      <div className="text-xs text-zinc-500">{r.certificateId}</div>
                    </>
                  ),
                },
                {
                  title: '核销时间 / 流水',
                  render: (r) => (
                    <>
                      {r.verifiedAt}
                      <div className="text-xs text-zinc-500">{r.verifyId ?? '待核对'}</div>
                    </>
                  ),
                },
                {
                  title: '状态',
                  render: (r) => (
                    <>
                      <Badge
                        tone={
                          r.status === 'VERIFIED'
                            ? 'success'
                            : r.status === 'CANCELLED'
                              ? 'neutral'
                              : 'warning'
                        }
                      >
                        {status[r.status]}
                      </Badge>
                      {r.cancelReason && (
                        <div className="max-w-48 break-words text-xs">
                          {r.cancelReason} {r.cancelledAt}
                        </div>
                      )}
                    </>
                  ),
                },
                {
                  title: '操作',
                  align: 'right',
                  render: (r) =>
                    r.status === 'VERIFIED' && can('biz:douyin:cancel') ? (
                      <Button
                        variant="ghost"
                        size="sm"
                        disabled={busy}
                        onClick={() => setTarget(r)}
                      >
                        撤销
                      </Button>
                    ) : !['VERIFIED', 'CANCELLED'].includes(r.status) &&
                      can('biz:douyin:verify') ? (
                      <Button size="sm" disabled={busy} onClick={() => change(r, 'check')}>
                        核对状态
                      </Button>
                    ) : (
                      '暂无'
                    ),
                },
              ]}
            />
            <Pagination
              pageNum={page}
              pageSize={10}
              total={total}
              onChange={(n) => {
                setRows(undefined);
                setPage(n);
              }}
            />
          </>
        )}
      </Card>
      <ConfirmDialog
        open={target?.status === 'PREPARED'}
        title={target?.demo ? '确认演示核销' : '确认扣除抖音团购券'}
        description={name + ' · ' + target?.title + ' · 1 张'}
        confirmLabel="确认核销"
        loading={busy}
        onCancel={() => {
          if (!busy) setTarget(undefined);
        }}
        onConfirm={() => target && change(target, 'verify')}
      />
      <Modal
        open={target?.status === 'VERIFIED'}
        title="撤销核销"
        onClose={() => {
          if (!busy) {
            cancel.reset();
            setTarget(undefined);
          }
        }}
      >
        <form
          className="space-y-4"
          onSubmit={cancel.handleSubmit(({ reason }) => target && change(target, 'cancel', reason))}
        >
          <p className="text-sm">
            {name} · {target?.title}。仅支持一小时内误核销撤销。
          </p>
          <Field label="撤销原因" error={cancel.formState.errors.reason?.message}>
            <Input invalid={!!cancel.formState.errors.reason} {...cancel.register('reason')} />
          </Field>
          <Button type="submit" variant="danger" loading={cancel.formState.isSubmitting}>
            确认撤销
          </Button>
        </form>
      </Modal>
    </>
  );
}
