import { useEffect, useState } from 'react';
import { ChevronLeft, ChevronRight, CalendarDays, CheckCheck } from 'lucide-react';
import { agendaApi } from '@/shared/api/modules/agendaApi';
import { storeApi } from '@/shared/api/modules/systemApi';
import { useAuthStore } from '@/store/useAuthStore';
import type { StoreOption } from '@/features/system/model/systemTypes';
import {
  range,
  slide,
  weekday,
  kinds,
  type Roster,
  type Shift,
} from '@/features/agenda/model/rosterSchemas';
import { RuleDrawer } from '@/features/agenda/ui/RuleDrawer';
import { RosterEditor } from '@/features/agenda/ui/RosterEditor';
import { Card } from '@/shared/ui/Card';
import { Button } from '@/shared/ui/Button';
import { Select } from '@/shared/ui/Select';
import { Input } from '@/shared/ui/Input';
import { PageLoading } from '@/shared/ui/PageLoading';
import { cn } from '@/shared/lib/cn';

function current() {
  return new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Shanghai' })
    .format(new Date())
    .slice(0, 7);
}
/** 选择门店、月份和员工。普通模式点单日，批量模式连续选日。 */
export function RosterPage() {
  const [stores, setStores] = useState<StoreOption[]>([]);
  const [store, setStore] = useState('');
  const [month, setMonth] = useState(current);
  const [version, refresh] = useState(0);
  const [data, setData] = useState<Roster>();
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');
  const [person, select] = useState('');
  const [batch, setBatch] = useState(false);
  const [dates, choose] = useState<string[]>([]);
  const [rule, showRule] = useState(false);
  const [open, show] = useState(false);
  const can = useAuthStore((s) => s.hasPermission)('biz:agenda:shift');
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
    if (!store || !month) return;
    let live = true;
    agendaApi
      .month(store, month)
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
  }, [store, month, version]);
  function reset() {
    showRule(false);
    setData(undefined);
    choose([]);
    show(false);
    setBatch(false);
    setError('');
    setMessage('');
    refresh((x) => x + 1);
  }
  function go(value: string) {
    if (!/^\d{4}-\d{2}$/.test(value)) return;
    setMonth(value);
    reset();
  }
  const days = range(month);
  const names = new Map(data?.staff.map((s) => [s.id, s.name]));
  const groups = new Map<string, Shift[]>();
  for (const e of data?.entries ?? []) {
    if (person && person !== e.staffId) continue;
    const list = groups.get(e.workDay) ?? [];
    list.push(e);
    groups.set(e.workDay, list);
  }
  function saved(count: number) {
    reset();
    setMessage('已更新 ' + count + ' 份员工日班表，预约空档已同步');
  }
  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold">员工排班</h1>
          <p className="text-sm text-zinc-500 dark:text-zinc-400">
            {can ? '点击日期安排班次、休息或请假' : '查看门店班次、休息与请假'}
          </p>
        </div>
        {can && (
          <div className="flex flex-wrap gap-2">
            <Button
              variant="secondary"
              disabled={!data}
              icon={<CheckCheck size={16} />}
              onClick={() => {
                setBatch(!batch);
                choose([]);
                setMessage('');
              }}
            >
              {batch ? '退出多选' : '批量排班'}
            </Button>
            <Button
              disabled={!data?.staff.length || days[days.length - 1] < data.today}
              onClick={() => showRule(true)}
            >
              规则排班
            </Button>
          </div>
        )}
      </div>
      <Card>
        <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
          <div className="flex flex-wrap items-center gap-2">
            <Select
              aria-label="排班门店"
              className="w-auto max-w-full"
              value={store}
              onChange={(e) => {
                setStore(e.target.value);
                select('');
                reset();
              }}
            >
              {stores.map((x) => (
                <option key={x.value} value={x.value}>
                  {x.label}
                </option>
              ))}
            </Select>
            <Select
              aria-label="查看员工"
              className="w-auto max-w-full"
              value={person}
              onChange={(e) => {
                select(e.target.value);
                choose([]);
              }}
            >
              <option value="">全部员工</option>
              {data?.staff.map((x) => (
                <option key={x.id} value={x.id}>
                  {x.name}
                </option>
              ))}
            </Select>
          </div>
          <div className="flex items-center gap-1">
            <Button
              size="sm"
              variant="secondary"
              aria-label="上个月"
              onClick={() => go(slide(month, -1))}
            >
              <ChevronLeft size={15} />
            </Button>
            <Input
              type="month"
              className="max-w-40"
              aria-label="排班月份"
              value={month}
              onChange={(e) => go(e.target.value)}
            />
            <Button
              size="sm"
              variant="secondary"
              aria-label="下个月"
              onClick={() => go(slide(month, 1))}
            >
              <ChevronRight size={15} />
            </Button>
            <Button size="sm" variant="secondary" onClick={() => go(current())}>
              本月
            </Button>
          </div>
        </div>
        {message && (
          <p role="status" className="mb-3 text-sm text-emerald-700 dark:text-emerald-300">
            {message}
          </p>
        )}
        {error ? (
          <p role="alert">
            {error}{' '}
            <Button variant="secondary" onClick={reset}>
              重试
            </Button>
          </p>
        ) : !data ? (
          <PageLoading />
        ) : !data.staff.length ? (
          <p>暂无在店员工</p>
        ) : (
          <>
            {batch && (
              <div className="mb-3 flex flex-wrap items-center gap-3 text-sm">
                <strong>已选 {dates.length} 天</strong>
                <Button
                  variant="secondary"
                  size="sm"
                  onClick={() => choose(days.filter((d) => d >= data.today))}
                >
                  全选可排日期
                </Button>
                <Button variant="secondary" size="sm" onClick={() => choose([])}>
                  清除选择
                </Button>
                <Button size="sm" disabled={!dates.length} onClick={() => show(true)}>
                  设置班次
                </Button>
              </div>
            )}
            <div className="grid grid-cols-7 gap-px overflow-hidden rounded-lg border border-salon-line bg-salon-line dark:border-zinc-700 dark:bg-zinc-700">
              {'一二三四五六日'.split('').map((w, i) => (
                <div
                  key={w}
                  className={cn(
                    'bg-stone-50 py-2 text-center text-xs dark:bg-zinc-800',
                    i >= 5
                      ? 'text-violet-600 dark:text-violet-300'
                      : 'text-zinc-500 dark:text-zinc-300',
                  )}
                >
                  周{w}
                </div>
              ))}
              {Array.from({ length: weekday(days[0]) }, (_, i) => (
                <div key={i} className="bg-stone-50 dark:bg-zinc-800" />
              ))}
              {days.map((d) => {
                const list = groups.get(d) ?? [];
                const working = new Set(
                  list.filter((e) => e.kind === 'SHIFT').map((e) => e.staffId),
                );
                const rest = list.filter((e) => e.kind === 'REST').length,
                  leave = list.filter((e) => e.kind === 'LEAVE').length;
                const selected = batch && dates.includes(d);
                return (
                  <button
                    type="button"
                    aria-label={d}
                    aria-pressed={selected}
                    key={d}
                    disabled={batch && d < data.today}
                    onClick={() => {
                      setMessage('');
                      if (batch) choose(selected ? dates.filter((x) => x !== d) : [...dates, d]);
                      else {
                        choose([d]);
                        show(true);
                      }
                    }}
                    className={cn(
                      'flex min-h-20 min-w-0 flex-col items-center gap-1 bg-white p-1 text-left text-[11px] hover:bg-violet-50 focus-visible:z-10 focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-violet-500 sm:min-h-24 sm:items-start sm:p-2 sm:text-xs dark:bg-zinc-900 dark:hover:bg-zinc-800',
                      d < data.today && 'bg-stone-50 text-zinc-500 dark:bg-zinc-800',
                      selected &&
                        'bg-violet-50 ring-2 ring-inset ring-violet-500 dark:bg-violet-950',
                    )}
                  >
                    <span
                      className={cn(
                        'inline-flex size-6 items-center justify-center rounded-full text-sm font-semibold',
                        d === data.today && 'bg-salon-accent text-white',
                      )}
                    >
                      {Number(d.slice(-2))}
                    </span>
                    {person ? (
                      list.map((e) => (
                        <span
                          key={e.id}
                          className={cn(
                            'max-w-full break-words font-medium',
                            e.kind === 'LEAVE'
                              ? 'text-amber-700 dark:text-amber-300'
                              : e.kind === 'SHIFT'
                                ? 'text-emerald-700 dark:text-emerald-300'
                                : 'text-zinc-500',
                          )}
                        >
                          {e.kind === 'SHIFT' ? e.startAt + '–' + e.endAt : kinds[e.kind]}
                        </span>
                      ))
                    ) : (
                      <>
                        {!!working.size && (
                          <span className="font-medium text-emerald-700 dark:text-emerald-300">
                            {working.size} 值班
                          </span>
                        )}
                        {!!working.size && (
                          <span className="hidden w-full truncate text-zinc-500 sm:block dark:text-zinc-400">
                            {Array.from(working, (id) => names.get(id) ?? '离店员工').join('、')}
                          </span>
                        )}
                        <span className="flex flex-wrap gap-x-2">
                          {!!rest && <span>{rest} 休</span>}
                          {!!leave && (
                            <span className="text-amber-700 dark:text-amber-300">{leave} 假</span>
                          )}
                        </span>
                      </>
                    )}
                    {!list.length && <span className="hidden text-zinc-400 sm:block">未排班</span>}
                  </button>
                );
              })}
              {Array.from({ length: (7 - ((weekday(days[0]) + days.length) % 7)) % 7 }, (_, i) => (
                <div key={'tail' + i} className="bg-stone-50 dark:bg-zinc-800" />
              ))}
            </div>
            <p className="mt-3 flex gap-2 text-xs text-zinc-500 dark:text-zinc-400">
              <CalendarDays size={15} />
              按上海时间显示，过往日期仅供查看。选择员工可查看每天的工作时间。
            </p>
            {rule && (
              <RuleDrawer
                data={data}
                dates={days}
                person={person}
                can={can}
                store={store}
                saved={saved}
                close={() => showRule(false)}
              />
            )}
            {open && (
              <RosterEditor
                data={data}
                dates={dates}
                person={person}
                can={can && dates.every((d) => d >= data.today)}
                store={store}
                saved={saved}
                close={() => show(false)}
              />
            )}
          </>
        )}
      </Card>
    </div>
  );
}
