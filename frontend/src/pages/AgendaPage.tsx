import { useEffect, useState } from 'react';
import { gaps, finish } from '@/features/agenda/model/availability';
import { useForm, useWatch } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { CalendarPlus, Clock3 } from 'lucide-react';
import { agendaApi as api } from '@/shared/api/modules/agendaApi';
import { storeApi } from '@/shared/api/modules/systemApi';
import { useAuthStore } from '@/store/useAuthStore';
import type { StoreOption } from '@/features/system/model/systemTypes';
import {
  agendaSchema,
  type Agenda,
  type Edit,
  type Entry,
} from '@/features/agenda/model/agendaSchemas';
import { Input } from '@/shared/ui/Input';
import { Field } from '@/shared/ui/Field';
import { Button } from '@/shared/ui/Button';
import { Select } from '@/shared/ui/Select';
import { Table } from '@/shared/ui/Table';
import { Drawer } from '@/shared/ui/Drawer';
import { Badge } from '@/shared/ui/Badge';
import { Card } from '@/shared/ui/Card';
import { PageLoading } from '@/shared/ui/PageLoading';
import { EmptyState } from '@/shared/ui/EmptyState';

const today = () =>
  new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Shanghai' }).format(new Date());
const labels = {
  shift: '添加班次',
  book: '登记预约',
  'walk-in': '接待散客',
  move: '调整时间',
  remove: '移除班次',
  cancel: '取消预约',
  done: '完成预约',
  contacted: '标记已联系',
};
export function AgendaPage() {
  const [stores, setStores] = useState<StoreOption[]>([]);
  const [store, setStore] = useState('');
  const [date, setDate] = useState(today);
  const [service, setService] = useState('');
  const [edit, setEdit] = useState<Edit>();
  const [data, setData] = useState<Agenda>();
  const [error, setError] = useState('');
  const [version, refresh] = useState(0);
  const can = useAuthStore((s) => s.hasPermission);
  const book = can('biz:agenda:book');
  const shift = can('biz:agenda:shift');
  useEffect(() => {
    let live = true;
    storeApi
      .options()
      .then((list) => {
        if (live) {
          setStores(list);
          setStore(String(list[0]?.value ?? ''));
          if (!list.length) setError('暂无可用门店');
        }
      })
      .catch((e) => {
        if (live) setError(e.message);
      });
    return () => {
      live = false;
    };
  }, []);
  useEffect(() => {
    if (!store || !date) return;
    let live = true;
    api
      .day(store, date, service)
      .then((d) => {
        if (live) {
          setData(d);
          setError('');
        }
      })
      .catch((e) => {
        if (live) setError(e.message);
      });
    return () => {
      live = false;
    };
  }, [store, date, service, version]);
  function reload() {
    setData(undefined);
    setError('');
    refresh((n) => n + 1);
  }
  useEffect(() => {
    if (!service || !book || edit || date !== today()) return;
    const timer = window.setInterval(() => refresh((n) => n + 1), 60000);
    return () => window.clearInterval(timer);
  }, [service, book, edit, date]);
  const from =
    date === today()
      ? new Intl.DateTimeFormat('en-GB', {
          timeZone: 'Asia/Shanghai',
          hour: '2-digit',
          minute: '2-digit',
        }).format(new Date())
      : date < today()
        ? '24:00'
        : '00:00';
  const rows = data?.entries.filter((r) => r.kind === 'BOOK') ?? [];
  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold">排班与预约</h1>
          <p className="text-sm text-zinc-500 dark:text-zinc-400">
            按服务时长安排到店时间 · 每 15 分钟一个起始时段
          </p>
        </div>
        {shift && (
          <Button
            disabled={!data || !date}
            icon={<CalendarPlus size={16} />}
            onClick={() => setEdit({ action: 'shift' })}
          >
            添加班次
          </Button>
        )}
      </div>
      <Card>
        <div className="flex flex-wrap items-end gap-3">
          <Field label="门店">
            <Select
              value={store}
              onChange={(e) => {
                setStore(e.target.value);
                setService('');
                reload();
              }}
            >
              {stores.map((s) => (
                <option key={s.value} value={s.value}>
                  {s.label}
                </option>
              ))}
            </Select>
          </Field>
          <Field label="营业日">
            <Input
              type="date"
              value={date}
              onChange={(e) => {
                setDate(e.target.value);
                reload();
              }}
            />
          </Field>
          <Button
            variant="secondary"
            onClick={() => {
              setDate(today());
              reload();
            }}
          >
            今天
          </Button>
          <Button variant="secondary" onClick={reload}>
            刷新
          </Button>
        </div>
      </Card>
      {error ? (
        <p role="alert" className="text-rose-500">
          {error}
        </p>
      ) : !date ? (
        <p>请选择营业日</p>
      ) : !data ? (
        <PageLoading />
      ) : (
        <>
          {data.notices.length > 0 && (
            <Card title="待联系顾客 · 全店" extra={<Badge tone="warning">需人工通知</Badge>}>
              {data.notices.map((row) => (
                <div
                  key={row.id}
                  className="flex flex-wrap items-center justify-between gap-3 py-2 text-sm"
                >
                  <span>
                    {row.guest} · {row.phone} · {row.message}
                  </span>
                  <Button size="sm" onClick={() => setEdit({ row, action: 'contacted' })}>
                    已联系
                  </Button>
                </div>
              ))}
            </Card>
          )}
          <Card
            title={
              '当日日程 · 预约待服务 ' +
              rows.filter((r) => r.state === 'ACTIVE' && !r.walkIn).length +
              ' · 散客接待中 ' +
              rows.filter((r) => r.state === 'ACTIVE' && r.walkIn).length
            }
          >
            <Table<Entry>
              data={rows}
              rowKey={(r) => r.id}
              empty={
                <EmptyState title="暂无接待或预约" description="在下方选择项目和空档登记预约。" />
              }
              columns={[
                {
                  title: '时段',
                  render: (r) => (
                    <strong>
                      {r.startAt} – {r.endAt}
                    </strong>
                  ),
                },
                {
                  title: '服务 / 员工',
                  render: (r) => (
                    <>
                      {r.serviceName}
                      <div className="text-xs text-zinc-500">{r.staffName}</div>
                    </>
                  ),
                },
                {
                  title: '顾客',
                  render: (r) => (
                    <>
                      {r.guest ?? '暂无'}
                      <div>{r.phone}</div>
                      {r.cancelReason && (
                        <div className="text-xs text-zinc-500">取消原因 · {r.cancelReason}</div>
                      )}
                    </>
                  ),
                },
                {
                  title: '状态',
                  render: (r) => (
                    <Badge tone={r.state === 'ACTIVE' ? 'info' : 'neutral'}>
                      {r.state === 'ACTIVE'
                        ? r.walkIn
                          ? '接待中'
                          : '待服务'
                        : r.state === 'DONE'
                          ? '已完成'
                          : '已取消'}
                    </Badge>
                  ),
                },
                {
                  title: '操作',
                  render: (row) =>
                    book && row.state === 'ACTIVE' ? (
                      <div className="flex">
                        {(['move', 'done', 'cancel'] as const)
                          .filter((action) => !row.walkIn || action !== 'move')
                          .map((action) => (
                            <Button
                              key={action}
                              variant="ghost"
                              size="sm"
                              onClick={() => setEdit({ action, row })}
                            >
                              {actionLabel(action, row)}
                            </Button>
                          ))}
                      </div>
                    ) : (
                      '暂无'
                    ),
                },
              ]}
            />
          </Card>
          <Card title="在店班次与空档" extra={<Clock3 size={17} />}>
            <Select
              aria-label="选择服务查看空档"
              className="max-w-sm"
              value={service}
              onChange={(e) => {
                setService(e.target.value);
                reload();
              }}
            >
              <option value="">选择服务查看空档</option>
              {data.services.map((s) => (
                <option key={s.id} value={s.id}>
                  {s.name} · {s.duration} 分钟
                </option>
              ))}
            </Select>
            {!data.services.length && <p>请为启用的服务设置时长。</p>}
            {service && book && date === today() && (
              <section className="mt-4 rounded-lg bg-violet-50 p-4 dark:bg-violet-950/30">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <strong>散客轮牌</strong>
                  <span className="text-xs text-zinc-500 dark:text-zinc-400">
                    仅显示现在能做完项目的员工 · 接待次数少、上次接待早的优先
                  </span>
                </div>
                {!data.reception?.length && (
                  <p className="mt-2 text-sm">暂无可立即接待的员工，可在下方选择预约时段。</p>
                )}
                <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
                  {data.reception?.map((item, index) => (
                    <div
                      key={item.staffId}
                      className="mt-3 rounded-lg bg-white p-3 dark:bg-zinc-900"
                    >
                      <div className="flex items-center gap-2">
                        <strong>{item.name}</strong>
                        {index === 0 && <Badge tone="success">推荐</Badge>}
                        <span className="ml-auto text-sm">
                          {item.startAt} – {item.endAt}
                        </span>
                      </div>
                      <div className="mt-2 flex flex-wrap items-center justify-between gap-2">
                        <span className="text-sm">
                          今日接待 {item.count} 次 {item.lastStart && ' · 上次 ' + item.lastStart}
                        </span>
                        <Button
                          size="sm"
                          variant={index === 0 ? 'primary' : 'secondary'}
                          onClick={() =>
                            setEdit({
                              action: 'walk-in',
                              staffId: item.staffId,
                              startAt: item.startAt,
                            })
                          }
                        >
                          接待散客
                        </Button>
                      </div>
                    </div>
                  ))}
                </div>
              </section>
            )}
            {data.staff.map((u) => (
              <div key={u.id} className="mt-4 border-t border-salon-line pt-3 dark:border-zinc-700">
                <div className="flex flex-wrap items-center gap-3">
                  <strong>{u.name}</strong>
                  {data.entries
                    .filter((r) => r.staffId === u.id && r.kind === 'SHIFT')
                    .map((row) => (
                      <span className="text-sm" key={row.id}>
                        {row.startAt} – {row.endAt}{' '}
                        {shift && (
                          <Button
                            size="sm"
                            variant="ghost"
                            onClick={() => setEdit({ action: 'remove', row })}
                          >
                            移除
                          </Button>
                        )}
                      </span>
                    ))}
                  {!data.entries.some((r) => r.staffId === u.id && r.kind === 'SHIFT') && (
                    <Badge>未排班</Badge>
                  )}
                </div>
                {data.entries.some((r) => r.staffId === u.id && r.kind === 'SHIFT') && (
                  <div className="mt-2 text-xs text-emerald-700 dark:text-emerald-300">
                    空闲区间 · {gaps(data.entries, u.id, from).join('、') || '暂无'}
                    {service && '（下方仅列可完成该项目的起点）'}
                  </div>
                )}
                {service && (
                  <div className="mt-2 flex flex-wrap gap-2">
                    {data.slots[u.id]?.length ? (
                      data.slots[u.id].map((startAt) => (
                        <Button
                          key={startAt}
                          size="sm"
                          variant="soft"
                          disabled={!book}
                          onClick={() => setEdit({ action: 'book', staffId: u.id, startAt })}
                        >
                          {startAt}
                        </Button>
                      ))
                    ) : (
                      <span className="text-xs text-zinc-500">暂无可约时段</span>
                    )}
                  </div>
                )}
              </div>
            ))}
          </Card>
          {edit && (
            <Editor
              data={data}
              edit={edit}
              store={store}
              date={date}
              service={service}
              close={() => setEdit(undefined)}
              saved={(d) => {
                setEdit(undefined);
                setDate(d);
                reload();
              }}
            />
          )}
        </>
      )}
    </div>
  );
}
function actionLabel(action: Edit['action'], row?: Entry) {
  if (row?.walkIn && action === 'done') return '完成接待';
  if (row?.walkIn && action === 'cancel') return '取消接待';
  return labels[action];
}

function Editor({
  data,
  edit,
  store,
  date,
  service,
  close,
  saved,
}: {
  data: Agenda;
  edit: Edit;
  store: string;
  date: string;
  service: string;
  close: () => void;
  saved: (day: string) => void;
}) {
  const { row, action } = edit;
  const staffId = row?.staffId ?? edit.staffId ?? String(data.staff[0]?.id ?? '');
  const [error, setError] = useState('');
  const [options, setOptions] = useState<{ day: string; slots: string[]; duration: number }>();
  const {
    register,
    handleSubmit,
    control,
    setValue,
    formState: { errors, isSubmitting },
  } = useForm({
    resolver: zodResolver(agendaSchema(action)),
    defaultValues: {
      staffId,
      workDay: date,
      startAt: action === 'move' ? '' : (edit.startAt ?? '09:00'),
      endAt: '18:00',
      guest: '',
      phone: '',
      reason: '',
    },
  });
  const day = useWatch({ control, name: 'workDay' });
  const slots = options?.day === day ? options.slots : [];
  useEffect(() => {
    if (action !== 'move' || !day || !row) return;
    let live = true;
    api
      .day(store, day, row.serviceId, row.id)
      .then((r) => {
        if (live) {
          setError('');
          setOptions({
            day,
            duration: r.duration,
            slots: (r.slots[staffId] ?? []).filter((x) => day !== date || x !== row.startAt),
          });
        }
      })
      .catch((e) => {
        if (live) setError(e.message);
      });
    return () => {
      live = false;
    };
  }, [store, row, action, day, staffId, date]);
  return (
    <Drawer
      open
      onClose={() => {
        if (!isSubmitting) close();
      }}
      title={actionLabel(action, row)}
    >
      <form
        className="space-y-4"
        onSubmit={handleSubmit(async (v) => {
          try {
            const common = { staffId: v.staffId, workDay: v.workDay, startAt: v.startAt };
            const body =
              action === 'shift'
                ? { ...common, endAt: v.endAt }
                : action === 'walk-in'
                  ? { staffId: v.staffId, serviceId: service }
                  : action === 'book'
                    ? { ...common, serviceId: service, guest: v.guest, phone: v.phone }
                    : action === 'contacted'
                      ? {}
                      : {
                          version: row?.version,
                          reason: v.reason || labels[action],
                          ...(action === 'move' ? { workDay: v.workDay, startAt: v.startAt } : {}),
                        };
            await api.save(edit, store, body);
            saved(v.workDay);
          } catch (e) {
            setError(e instanceof Error ? e.message : '保存失败');
          }
        })}
      >
        <Card
          title={data.staff.find((x) => x.id === staffId)?.name ?? row?.staffName ?? '门店日程'}
        >
          <p>
            {row?.message ??
              [
                date,
                row?.startAt ?? edit.startAt,
                row?.serviceName ?? data.services.find((x) => x.id === service)?.name,
                row?.guest,
                row?.phone,
              ]
                .filter(Boolean)
                .join(' · ')}
          </p>
        </Card>
        {action === 'walk-in' && (
          <p className="text-sm">
            从确认时开始占用服务时段，无需填写手机号。完成接待后仍需在收银台结账。
          </p>
        )}
        {action === 'shift' && (
          <>
            <Field label="排班员工" error={errors.staffId?.message}>
              <Select invalid={!!errors.staffId} {...register('staffId')}>
                {data.staff.map((x) => (
                  <option key={x.id} value={x.id}>
                    {x.name}
                  </option>
                ))}
              </Select>
            </Field>
            <Field label="上班" error={errors.startAt?.message}>
              <Input type="time" invalid={!!errors.startAt} {...register('startAt')} />
            </Field>
            <Field label="下班" error={errors.endAt?.message}>
              <Input type="time" invalid={!!errors.endAt} {...register('endAt')} />
            </Field>
          </>
        )}
        {action === 'book' && (
          <>
            <Field label="顾客称呼" error={errors.guest?.message}>
              <Input invalid={!!errors.guest} {...register('guest')} />
            </Field>
            <Field label="联系手机" error={errors.phone?.message}>
              <Input inputMode="tel" invalid={!!errors.phone} {...register('phone')} />
            </Field>
          </>
        )}
        {action === 'move' && (
          <>
            <Field label="新的日期" error={errors.workDay?.message}>
              <Input
                type="date"
                min={today()}
                invalid={!!errors.workDay}
                {...register('workDay', {
                  onChange: () => {
                    setValue('startAt', '');
                    setOptions(undefined);
                  },
                })}
              />
            </Field>
            {options?.day === day && !slots.length && (
              <p className="text-sm">暂无其他可约时段，请更换日期。</p>
            )}
            <Field label="新的时段" error={errors.startAt?.message}>
              <Select invalid={!!errors.startAt} {...register('startAt')}>
                <option value="">请选择</option>
                {slots.map((x) => (
                  <option key={x} value={x}>
                    {x} – {finish(x, options?.duration ?? 0)}
                  </option>
                ))}
              </Select>
            </Field>
          </>
        )}
        {(action === 'move' || action === 'cancel') && (
          <Field
            label={row?.walkIn ? '取消原因' : '调整原因 · 提交后需人工联系顾客'}
            error={errors.reason?.message}
          >
            <Input invalid={!!errors.reason} {...register('reason')} />
          </Field>
        )}
        {error && (
          <p className="text-rose-500" role="alert">
            {error}
          </p>
        )}
        <Button
          disabled={action === 'move' && !slots.length}
          type="submit"
          variant={action === 'cancel' || action === 'remove' ? 'danger' : 'primary'}
          loading={isSubmitting}
        >
          确认{actionLabel(action, row)}
        </Button>
      </form>
    </Drawer>
  );
}
