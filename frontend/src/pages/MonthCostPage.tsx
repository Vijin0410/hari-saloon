import { CostAllocation } from '@/features/cost/ui/CostAllocation';
import { SalaryProfileDrawer } from '@/features/cost/ui/SalaryProfileDrawer';
import { MonthReview } from '@/features/cost/ui/MonthReview';
import { AdjustmentDialog } from '@/features/cost/ui/MonthDialogs';
import { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { costApi as api } from '@/shared/api/modules/costApi';
import { financeApi } from '@/shared/api/modules/financeApi';
import { MonthOverview } from '@/features/cost/ui/MonthOverview';
import { useAuthStore } from '@/store/useAuthStore';
import type { StoreOption } from '@/features/system/model/systemTypes';
import {
  wageSchema,
  hourlyPay,
  type SalaryProfile,
  types,
  type Report,
  type Cost,
} from '@/features/cost/model/costSchemas';
import { formatCurrency as money } from '@/shared/lib/format';
import { Input } from '@/shared/ui/Input';
import { Field } from '@/shared/ui/Field';
import { Button } from '@/shared/ui/Button';
import { Select } from '@/shared/ui/Select';
import { Table } from '@/shared/ui/Table';
import { Drawer } from '@/shared/ui/Drawer';
import { Badge } from '@/shared/ui/Badge';
import { Card } from '@/shared/ui/Card';
import { EmptyState } from '@/shared/ui/EmptyState';
import { PageLoading } from '@/shared/ui/PageLoading';
import { StatCard } from '@/shared/ui/StatCard';
import { ConfirmDialog } from '@/shared/ui/ConfirmDialog';

const month = new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Shanghai' })
  .format(new Date())
  .slice(0, 7);
export function MonthCostPage() {
  const [stores, setStores] = useState<StoreOption[]>();
  const [store, setStore] = useState('');
  const [period, setPeriod] = useState(month);
  const [overview, setOverview] = useState(false);
  const [data, setData] = useState<Report>();
  const [error, setError] = useState('');
  const [version, refresh] = useState(0);
  const [edit, setEdit] = useState<{ row?: Cost; profile?: SalaryProfile }>();
  const [employee, setEmployee] = useState<Cost>();
  const [fetching, setFetching] = useState('');
  async function registerSalary(row: Cost) {
    if (!row.staffId) return;
    setFetching(row.staffId);
    setError('');
    try {
      const list = await api.profiles(store, row.staffId);
      setEdit({ row, profile: list.find((p) => !p.voidAt && p.effectiveMonth <= period) });
    } catch (e) {
      setError(e instanceof Error ? e.message : '读取薪酬档失败');
    } finally {
      setFetching('');
    }
  }
  const [adjustment, setAdjustment] = useState<{ row?: Cost }>();
  const closed = data?.history.some((h) => h.status === 'APPROVED');
  const pending = data?.history[0]?.status === 'PENDING';
  const [target, setTarget] = useState<{
    id: string;
    action: 'paid' | 'void' | 'group';
    label: string;
  }>();
  const [busy, setBusy] = useState(false);
  const can = useAuthStore((s) => s.hasPermission('biz:cost:manage'));
  useEffect(() => {
    if (store) return;
    let live = true;
    financeApi
      .storeOptions()
      .then((list) => {
        if (live) {
          setStores(list);
          setStore(String(list[0]?.value ?? ''));
          setError('');
        }
      })
      .catch((e) => {
        if (live) setError(e.message);
      });
    return () => {
      live = false;
    };
  }, [store, version]);
  useEffect(() => {
    if (!store || !period) return;
    let live = true;
    api
      .report(store, period)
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
  }, [store, period, version]);
  function reload() {
    if (!store) setStores(undefined);
    setData(undefined);
    setError('');
    refresh((n) => n + 1);
  }
  function actions(row: Cost) {
    const id = row.id;
    if (!can || pending) return '暂无';
    if (row.paidAt) {
      const verify = Number(row.verifiedCommission) !== Number(row.commission);
      return (
        <Button
          size="sm"
          variant="secondary"
          disabled={verify && Number(row.pending) > 0}
          onClick={() => setAdjustment({ row })}
        >
          {verify ? '核定差额' : '登记补扣'}
        </Button>
      );
    }
    if (closed && row.category !== 'SALARY') return '已关账';
    if (closed && !id && !row.currentSettlementIds) return '待提成月结';
    if (!id)
      return row.staffId ? (
        <Button
          size="sm"
          variant="soft"
          loading={fetching === row.staffId}
          disabled={!!fetching}
          onClick={() => void registerSalary(row)}
        >
          登记工资
        </Button>
      ) : (
        '待补归属'
      );
    return (
      <div className="flex gap-1">
        {row.staffId && period < month && Number(row.pending) === 0 && (
          <Button
            size="sm"
            onClick={() =>
              setTarget({ id, action: 'paid', label: row.staffName + ' · ' + money(row.net) })
            }
          >
            登记发放
          </Button>
        )}
        <Button
          size="sm"
          variant="danger"
          onClick={() =>
            setTarget({
              id,
              action: row.allocationId ? 'group' : 'void',
              label: row.evidence ?? '',
            })
          }
        >
          {row.allocationId ? '整组作废' : '作废'}
        </Button>
      </div>
    );
  }
  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold">工资与成本</h1>
          <p className="text-sm text-zinc-500 dark:text-zinc-400">
            按归属月核算 · 本月收入截至今天
          </p>
        </div>
        {can && !pending && closed && (
          <Button onClick={() => setAdjustment({})}>登记费用差额</Button>
        )}
        {can && !pending && !closed && (
          <Button disabled={!data || !!fetching} onClick={() => setEdit({})}>
            登记费用
          </Button>
        )}
      </div>
      <Card>
        <div className="flex flex-wrap items-end gap-3">
          <Field label="门店">
            <Select
              disabled={!!fetching}
              value={store}
              onChange={(e) => {
                setStore(e.target.value);
                reload();
              }}
            >
              {stores?.map((s) => (
                <option key={s.value} value={s.value}>
                  {s.label}
                </option>
              ))}
            </Select>
          </Field>
          <Field label="归属月份">
            <Input
              type="month"
              disabled={!!fetching}
              value={period}
              max={month}
              onChange={(e) => {
                setPeriod(e.target.value);
                reload();
              }}
            />
          </Field>
          <Button variant="secondary" disabled={!!fetching} onClick={reload}>
            刷新
          </Button>
          <Button
            variant="soft"
            disabled={!period || !store || !!fetching}
            onClick={() => setOverview(true)}
          >
            跨店月报
          </Button>
        </div>
      </Card>
      {overview && (
        <MonthOverview
          period={period}
          close={() => setOverview(false)}
          selectStore={(id) => {
            setOverview(false);
            setStore(id);
            reload();
          }}
        />
      )}
      {error && (
        <p role="alert" className="text-rose-500">
          {error}
        </p>
      )}
      {!store && stores?.length === 0 ? (
        <EmptyState title="暂无可见门店" description="请核对当前租户和门店授权，更新后点击刷新。" />
      ) : !period ? (
        <p>请选择月份</p>
      ) : !data ? (
        !error && <PageLoading />
      ) : (
        <>
          <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
            <StatCard
              label="已确认净收入"
              value={money(data.revenue)}
              hint={'待确认 ' + money(data.pending)}
            />
            <StatCard
              label="员工成本"
              value={money(data.salaries)}
              hint={data.missing + ' 人未登记，仅含已定价提成'}
            />
            <StatCard label="其他经营成本" value={money(data.expenses)} hint="以已录入凭据为准" />
            <StatCard
              label="管理利润 · 暂估"
              value={money(data.estimatedProfit)}
              hint="净收入减员工与其他成本"
              tone="accent"
            />
          </div>
          <MonthReview
            store={store}
            period={period}
            data={data}
            reload={reload}
            name={(stores?.find((s) => String(s.value) === store)?.label ?? store) + '-' + period}
          />
          <Card
            title="员工工资"
            extra={
              data.rows.some((r) => Number(r.pending) > 0) && (
                <Badge tone="warning">未月结提成暂估</Badge>
              )
            }
          >
            <Table<Cost>
              data={data.rows.filter((r) => r.category === 'SALARY')}
              rowKey={(r) => r.staffId ?? 'missing'}
              columns={[
                {
                  title: '员工 / 凭据',
                  render: (r) => (
                    <>
                      {r.staffId ? (
                        <Button
                          size="sm"
                          variant="ghost"
                          disabled={!!fetching}
                          onClick={() => setEmployee(r)}
                        >
                          {r.staffName} · 薪酬档
                        </Button>
                      ) : (
                        r.staffName
                      )}
                      <div className="text-xs text-zinc-500">
                        {r.evidence ?? '未登记'}
                        {r.allocationId && ' · 分摊权重 ' + r.allocationWeight}
                      </div>
                    </>
                  ),
                },
                {
                  title: '底薪 / 保底',
                  render: (r) =>
                    r.id ? (
                      <>
                        {money(r.amount)} / {money(r.guarantee)}
                        {r.hourlyRate != null && (
                          <div className="text-xs text-zinc-500">
                            {money(r.hourlyRate)} × {r.workHours} 小时
                          </div>
                        )}
                      </>
                    ) : (
                      '暂无'
                    ),
                },
                {
                  title: '提成',
                  render: (r) => (
                    <>
                      {money(r.verifiedCommission ?? r.commission)}
                      {r.settlementIds && (
                        <div className="text-xs text-zinc-500">月结单 {r.settlementIds}</div>
                      )}
                      <div>
                        {Number(r.pending) > 0
                          ? r.pending + ' 条未月结'
                          : r.paidAt && Number(r.commission) !== Number(r.verifiedCommission)
                            ? '应补扣 ' + money(r.difference)
                            : ''}
                      </div>
                    </>
                  ),
                },
                {
                  title: '补贴 / 代扣',
                  render: (r) => (r.id ? money(r.bonus) + ' / ' + money(r.deduction) : '暂无'),
                },
                {
                  title: '应发 / 雇主额外成本',
                  render: (r) => (r.id ? money(r.gross) + ' / ' + money(r.employer) : '暂无'),
                },
                { title: '后续补扣', render: (r) => (r.paidAt ? money(r.adjustment) : '暂无') },
                {
                  title: '含补扣实发',
                  render: (r) => (r.id ? <strong>{money(r.net)}</strong> : '暂无'),
                },
                {
                  title: '状态',
                  render: (r) => (r.paidAt ? '已登记发放' : r.id ? '待发放' : '待登记'),
                },
                { title: '操作', render: actions },
              ]}
            />
            <p className="mt-3 text-xs text-zinc-500">
              底薪加提成与保底取高，再加补贴。实发扣除代扣，雇主成本按应发加额外成本计算。跨店分摊按各店份额独立计算保底。
            </p>
          </Card>
          <Card title="费用凭据">
            <Table<Cost>
              rowKey={(r) => r.id ?? ''}
              data={data.rows.filter((r) => r.category !== 'SALARY')}
              columns={[
                { title: '类别', render: (r) => types[r.category] },
                {
                  title: '凭据',
                  render: (r) =>
                    r.evidence + (r.allocationId ? ' · 分摊权重 ' + r.allocationWeight : ''),
                },
                { title: '金额', render: (r) => money(r.amount) },
                { title: '操作', render: actions },
              ]}
            />
            <p className="mt-3 text-xs text-zinc-500">
              商品、耗材按当期实际消耗录入。净收入已扣渠道手续费，勿重复登记。尚未覆盖的成本会影响利润估算。
            </p>
          </Card>
        </>
      )}
      {adjustment && (
        <AdjustmentDialog
          store={store}
          period={period}
          row={adjustment.row}
          close={() => setAdjustment(undefined)}
          saved={() => {
            setAdjustment(undefined);
            reload();
          }}
        />
      )}
      {employee && (
        <SalaryProfileDrawer
          store={store}
          period={period}
          row={employee}
          manage={can}
          close={() => setEmployee(undefined)}
        />
      )}
      {edit && (
        <CostForm
          store={store}
          period={period}
          row={edit.row}
          profile={edit.profile}
          stores={closed ? [] : (stores ?? [])}
          close={() => setEdit(undefined)}
          saved={() => {
            setEdit(undefined);
            reload();
          }}
        />
      )}
      <ConfirmDialog
        open={!!target}
        danger={target?.action !== 'paid'}
        title={
          target?.action === 'group'
            ? '确认作废全部门店的同组凭据'
            : target?.action === 'paid'
              ? '确认已线下发放工资'
              : '确认作废原凭据'
        }
        description={
          target?.label +
          ' · ' +
          (target?.action === 'paid' ? '登记后锁定，不发起转账。' : '作废后可重新登记。')
        }
        confirmLabel="确认"
        loading={busy}
        onCancel={() => {
          if (!busy) setTarget(undefined);
        }}
        onConfirm={async () => {
          if (!target) return;
          setBusy(true);
          try {
            if (target.action === 'group') await api.voidAllocation(store, period, target.id);
            else await api.mark(store, period, target.id, target.action);
            reload();
          } catch (e) {
            setError(e instanceof Error ? e.message : '登记失败');
          } finally {
            setBusy(false);
            setTarget(undefined);
          }
        }}
      />
    </div>
  );
}
function CostForm({
  stores,
  profile,
  row,
  store,
  period,
  close,
  saved,
}: {
  stores: StoreOption[];
  profile?: SalaryProfile;
  row?: Cost;
  store: string;
  period: string;
  close: () => void;
  saved: () => void;
}) {
  const [error, setError] = useState('');
  const [allocating, setAllocating] = useState(false);
  const [allocation, setAllocation] = useState<object>();
  const [useProfile, setUseProfile] = useState(!!profile);
  const hourly = useProfile && profile?.mode === 'HOURLY';
  const schema = wageSchema(period, hourly);
  const {
    register,
    watch,
    setValue,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<import('zod').infer<typeof schema>>({
    resolver: zodResolver(schema),
    defaultValues: {
      category: row ? 'SALARY' : 'RENT',
      amount: profile ? String(hourly ? 0 : profile.rate) : '',
      guarantee: String(profile?.guarantee ?? 0),
      bonus: '0',
      deduction: '0',
      employer: '0',
      evidence: '',
    },
  });
  return (
    <Drawer
      open
      title={allocation ? '跨店分摊' : row ? '登记工资 · ' + row.staffName : '登记费用'}
      description={period}
      onClose={() => {
        if (!isSubmitting && !allocating) close();
      }}
    >
      {allocation ? (
        <CostAllocation
          setBusy={setAllocating}
          cost={allocation}
          store={store}
          stores={stores}
          salary={!!row}
          back={() => setAllocation(undefined)}
          saved={saved}
        />
      ) : (
        <form
          className="space-y-4"
          onSubmit={handleSubmit(async (v) => {
            try {
              await api.add(store, period, {
                ...v,
                staffId: row?.staffId,
                profileId: useProfile ? profile?.id : undefined,
                workHours: hourly ? v.workHours : undefined,
              });
              saved();
            } catch (e) {
              setError(e instanceof Error ? e.message : '保存失败');
            }
          })}
        >
          {profile && (
            <Card title="计薪依据">
              <Select
                aria-label="计薪依据"
                value={useProfile ? 'profile' : 'manual'}
                onChange={(e) => {
                  const apply = e.target.value === 'profile';
                  setUseProfile(apply);
                  setValue(
                    'amount',
                    apply
                      ? profile.mode === 'MONTHLY'
                        ? String(profile.rate)
                        : hourlyPay(profile.rate, watch('workHours') ?? '')
                      : '',
                  );
                  setValue('guarantee', apply ? String(profile.guarantee) : '0');
                }}
              >
                <option value="profile">
                  {profile.effectiveMonth} 起 · {profile.mode === 'HOURLY' ? '时薪' : '月薪'}{' '}
                  {money(profile.rate)}
                </option>
                <option value="manual">手工登记</option>
              </Select>
              {hourly && (
                <Field
                  className="mt-3"
                  label="核实工时（小时）"
                  required
                  error={errors.workHours?.message}
                >
                  <Input
                    type="text"
                    inputMode="decimal"
                    invalid={!!errors.workHours}
                    {...register('workHours', {
                      onChange: (e) =>
                        setValue('amount', hourlyPay(profile.rate, e.target.value), {
                          shouldValidate: true,
                        }),
                    })}
                    onInput={(e) => {
                      e.currentTarget.value = e.currentTarget.value.replace(/[^0-9.]/g, '');
                    }}
                  />
                </Field>
              )}
            </Card>
          )}
          {!row && (
            <Field label="费用类别" error={errors.category?.message}>
              <Select invalid={!!errors.category} {...register('category')}>
                {Object.entries(types)
                  .filter(([k]) => k !== 'SALARY')
                  .map(([k, v]) => (
                    <option key={k} value={k}>
                      {v}
                    </option>
                  ))}
              </Select>
            </Field>
          )}
          <Field label="凭据编号" error={errors.evidence?.message}>
            <Input maxLength={100} invalid={!!errors.evidence} {...register('evidence')} />
          </Field>
          {(['amount', 'guarantee', 'bonus', 'deduction', 'employer'] as const)
            .filter((k) => row || k === 'amount')
            .map((k, index) => (
              <Field
                key={k}
                label={
                  row
                    ? ['月度底薪', '保底金额', '奖金与补贴', '代扣', '雇主额外成本'][index]
                    : '本月费用'
                }
                error={errors[k]?.message}
              >
                <Input
                  type="text"
                  inputMode="decimal"
                  readOnly={useProfile && (k === 'amount' || k === 'guarantee')}
                  invalid={!!errors[k]}
                  {...register(k)}
                  onInput={(e) => {
                    e.currentTarget.value = e.currentTarget.value.replace(/[^0-9.]/g, '');
                  }}
                />
              </Field>
            ))}
          {error && (
            <p role="alert" className="text-rose-500">
              {error}
            </p>
          )}
          <div className="flex flex-wrap gap-2">
            <Button type="submit" loading={isSubmitting}>
              保存本店凭据
            </Button>
            {stores.length > 1 && !useProfile && (
              <Button
                variant="secondary"
                disabled={isSubmitting}
                onClick={handleSubmit((v) => {
                  setAllocation({
                    ...v,
                    workHours: undefined,
                    storeId: store,
                    period,
                    staffId: row?.staffId,
                  });
                })}
              >
                跨店分摊
              </Button>
            )}
          </div>
        </form>
      )}
    </Drawer>
  );
}
