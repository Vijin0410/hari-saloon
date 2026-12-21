import { MySalary } from '@/features/cost/ui/MySalary';
import { TradeNo } from '@/shared/ui/TradeNo';
/**
 * 发型师、助理和销售核对本人今日工作。先看提成与工作量，再按业务分类逐笔核对。
 * 期间汇总不随明细分页或分类改变，抽屉只显示本人相关字段。
 */
import { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { RefreshCw, Scissors, ShoppingBag, Wallet, Coins } from 'lucide-react';
import { rangeSchema, workRange, type WorkRange } from '@/features/myWork/model/myWorkSchemas';
import type { WorkRecord, WorkReport, Source } from '@/features/myWork/model/myWorkTypes';
import { WorkTrend } from '@/features/myWork/ui/WorkTrend';
import { getMyWork } from '@/shared/api/modules/myWorkApi';
import { formatCurrency as money } from '@/shared/lib/format';
import { useAuthStore } from '@/store/useAuthStore';
import { Badge } from '@/shared/ui/Badge';
import { Button } from '@/shared/ui/Button';
import { Card } from '@/shared/ui/Card';
import { Drawer } from '@/shared/ui/Drawer';
import { EmptyState } from '@/shared/ui/EmptyState';
import { Field } from '@/shared/ui/Field';
import { Input } from '@/shared/ui/Input';
import { PageLoading } from '@/shared/ui/PageLoading';
import { Pagination } from '@/shared/ui/Pagination';
import { StatCard } from '@/shared/ui/StatCard';
import { Table, type TableColumn } from '@/shared/ui/Table';

const categories = { SERVICE: '服务', GOODS: '商品', RECHARGE: '充值' };
const statuses: Record<string, string> = {
  PENDING: '待确认',
  CONFIRMED: '已确认',
  SETTLED: '已结算',
  NEEDS_RULE: '待配规则',
  PENDING_FUNDS: '待确认资金',
  NEEDS_STAFF: '待补人员',
  EXCLUDED: '不计提成',
  NO_SHARE: '无助理计提',
  NO_RECORD: '未匹配台账',
};
const pageSize = 10;
function activity(row: WorkRecord) {
  if (row.direction === 'REFUND') return '退款冲回';
  if (row.direction === 'CORRECTION') return '归属更正';
  if (row.quantity == null) return '原计提';
  if (row.staffRole === 'ASSISTANT') return '助理';
  return row.sourceType === 'SERVICE' ? '主理' : '销售';
}
function commission(row: WorkRecord) {
  return row.commissionAmount == null
    ? (statuses[row.status] ?? '待核对')
    : money(row.commissionAmount);
}
function when(row: WorkRecord) {
  return [row.businessDate, row.paidTime?.slice(0, 5)].filter(Boolean).join(' ');
}

export function MyWorkPage() {
  const user = useAuthStore((s) => s.user);
  const [range, setRange] = useState(() => workRange('今天'));
  const [salary, setSalary] = useState(false);
  const [custom, setCustom] = useState(false);
  const [sourceType, setSource] = useState<Source>();
  const [pageNum, setPage] = useState(1);
  const [reload, setReload] = useState(0);
  const [data, setData] = useState<WorkReport>();
  const [error, setError] = useState('');
  const [selected, select] = useState<WorkRecord>();
  const {
    register,
    handleSubmit,
    reset,
    formState: { errors, isSubmitting },
  } = useForm<WorkRange>({ resolver: zodResolver(rangeSchema), defaultValues: range });
  function apply(next: WorkRange) {
    setRange(next);
    reset(next);
    setPage(1);
    setCustom(false);
  }
  useEffect(() => {
    let active = true;
    async function load() {
      setError('');
      setData(undefined);
      try {
        const result = await getMyWork({ ...range, sourceType, pageNum, pageSize });
        if (active) setData(result);
      } catch (e) {
        if (active) setError(e instanceof Error ? e.message : '加载失败，请重试');
      }
    }
    void load();
    return () => {
      active = false;
    };
  }, [range, sourceType, pageNum, reload]);

  const columns: TableColumn<WorkRecord>[] = [
    {
      title: '项目 / 单号',
      render: (r) => (
        <button className="rounded-md px-2 py-1 border border-zinc-300 hover:border-zinc-400 dark:border-zinc-600 dark:hover:border-zinc-500 block text-left hover:text-salon-accent" onClick={() => select(r)}>
          <span className="font-semibold">
            {r.itemName || categories[r.sourceType]} {r.quantity != null && '× ' + r.quantity}
          </span>
          <span className="mt-1 block text-xs text-zinc-500"><TradeNo no={r.sourceNo} /></span>
          <span className="block text-xs text-zinc-500 sm:hidden">
            {when(r)} · {activity(r)}
          </span>
        </button>
      ),
    },
    {
      title: '时间 / 门店',
      className: 'hidden sm:table-cell',
      render: (r) => (
        <>
          {when(r)}
          <div className="text-xs text-zinc-500">{r.storeName}</div>
        </>
      ),
    },
    {
      title: '业务',
      className: 'hidden sm:table-cell',
      render: (r) => (
        <Badge
          tone={
            r.direction === 'REFUND'
              ? 'danger'
              : r.direction === 'CORRECTION'
                ? 'warning'
                : 'neutral'
          }
        >
          {categories[r.sourceType]} · {activity(r)}
        </Badge>
      ),
    },
    {
      title: '成交小计',
      align: 'right',
      className: 'hidden lg:table-cell tabular-nums',
      render: (r) => (r.amount == null ? '暂无' : money(r.amount)),
    },
    {
      title: '我的提成',
      align: 'right',
      render: (r) => (
        <button onClick={() => select(r)} className="rounded-md px-2 py-1 border border-zinc-300 hover:border-zinc-400 dark:border-zinc-600 dark:hover:border-zinc-500 whitespace-nowrap text-right">
          <span
            className={
              (r.commissionAmount ?? 0) < 0
                ? 'font-semibold text-rose-500'
                : 'font-semibold tabular-nums text-salon-accent dark:text-violet-300'
            }
          >
            {commission(r)}
          </span>
          {r.commissionAmount != null && (
            <span className="block text-xs text-zinc-500">{statuses[r.status]}</span>
          )}
        </button>
      ),
    },
  ];
  return (
    <div className="space-y-4">
      <header className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold">我的业绩</h1>
          <p className="mt-1 text-sm text-zinc-500 dark:text-zinc-400">
            {user?.nickname || user?.username} · {range.startDate}
            {range.startDate !== range.endDate && ' 至 ' + range.endDate}
          </p>
        </div>
        {salary && <MySalary close={() => setSalary(false)} />}
        <div className="flex flex-wrap items-center gap-1">
          <Button variant="secondary" size="sm" onClick={() => setSalary(true)}>
            我的工资
          </Button>
          {['今天', '昨天', '近7天', '本月'].map((label) => {
            const next = workRange(label);
            return (
              <Button
                key={label}
                className="max-sm:px-1.5"
                size="sm"
                variant={
                  !custom && range.startDate === next.startDate && range.endDate === next.endDate
                    ? 'primary'
                    : 'ghost'
                }
                onClick={() => apply(next)}
              >
                {label}
              </Button>
            );
          })}
          <Button
            size="sm"
            variant={custom ? 'soft' : 'secondary'}
            onClick={() => {
              reset(range);
              setCustom(!custom);
            }}
          >
            自选日期
          </Button>
          <Button
            size="sm"
            variant="ghost"
            aria-label="刷新"
            onClick={() => setReload((n) => n + 1)}
          >
            <RefreshCw size={15} />
          </Button>
        </div>
      </header>
      {custom && (
        <Card>
          <form className="flex flex-wrap items-end gap-3" onSubmit={handleSubmit(apply)}>
            <Field label="开始日期" error={errors.startDate?.message}>
              <Input type="date" invalid={!!errors.startDate} {...register('startDate')} />
            </Field>
            <Field label="结束日期" error={errors.endDate?.message}>
              <Input type="date" invalid={!!errors.endDate} {...register('endDate')} />
            </Field>
            <Button type="submit" loading={isSubmitting}>
              查询
            </Button>
          </form>
        </Card>
      )}
      {error ? (
        <Card>
          <p role="alert" className="mb-3 text-sm text-rose-500">
            {error}
          </p>
          <Button onClick={() => setReload((n) => n + 1)}>重试</Button>
        </Card>
      ) : !data ? (
        <PageLoading />
      ) : (
        <>
          <div className="grid grid-cols-2 gap-3 xl:grid-cols-4">
            <StatCard
              label="我的净提成"
              value={<span className="dark:text-violet-300">{money(data.commissionAmount)}</span>}
              hint={'已结算 ' + money(data.settledAmount)}
              tone="accent"
              extra={<Coins size={18} className="text-salon-accent" />}
              className="border-violet-200 bg-violet-50/70 dark:border-violet-800 dark:bg-violet-950/30"
            >
              <div className="text-xs">退款冲回 {money(data.refundAmount)}</div>
            </StatCard>
            <StatCard
              label="参与服务"
              value={data.serviceCount + ' 次'}
              hint={'含助理 ' + data.assistantCount + ' 次'}
              extra={<Scissors size={18} className="text-salon-accent" />}
            >
              <div className="text-xs">服务提成 {money(data.serviceCommission)}</div>
            </StatCard>
            <StatCard
              label="商品销售"
              value={data.goodsCount + ' 件'}
              hint={'成交 ' + money(data.goodsAmount)}
              extra={<ShoppingBag size={18} className="text-salon-accent" />}
            >
              <div className="text-xs">商品提成 {money(data.goodsCommission)}</div>
            </StatCard>
            <StatCard
              label="会员充值"
              value={data.rechargeCount + ' 笔'}
              hint={'本金 ' + money(data.rechargeAmount)}
              extra={<Wallet size={18} className="text-salon-accent" />}
            >
              <div className="text-xs">充值提成 {money(data.rechargeCommission)}</div>
            </StatCard>
          </div>
          <div className="flex flex-wrap items-center gap-x-5 gap-y-1 text-sm">
            <strong>参与消费 {data.visits} 客次</strong>
            <strong>客单价 {data.averageTicket == null ? '暂无' : money(data.averageTicket)}</strong>
            <span className="text-xs text-zinc-500">按本人参与项目的退款前小计计算，同一消费订单计一次。</span>
          </div>
          {range.startDate !== range.endDate && data.trend?.length > 0 && (
            <WorkTrend
              trend={data.trend}
              range={range}
              onDay={(date) => {
                setSource(undefined);
                apply({ startDate: date, endDate: date });
              }}
            />
          )}
          {Number(data.unpricedCount) > 0 && (
            <Badge tone="warning">{data.unpricedCount} 条待定价或未匹配台账，未计入净提成</Badge>
          )}
          <Card
            title={'工作明细 · ' + data.total + ' 条'}
            extra={
              <div className="flex gap-1">
                {([undefined, 'SERVICE', 'GOODS', 'RECHARGE'] as const).map((key) => (
                  <Button
                    key={key ?? 'all'}
                    variant={key === sourceType ? 'soft' : 'ghost'}
                    size="sm"
                    onClick={() => {
                      setSource(key);
                      setPage(1);
                    }}
                  >
                    {key ? categories[key] : '全部'}
                  </Button>
                ))}
              </div>
            }
          >
            <Table
              columns={columns}
              rowKey={(r) => r.rowKey}
              data={data.records}
              onRowClick={select}
              empty={
                <EmptyState
                  title="暂无记录"
                  description="当前日期和分类下没有本人记录，可切换日期或分类。"
                />
              }
            />
            {Number(data.total) > pageSize && (
              <Pagination
                pageNum={pageNum}
                pageSize={pageSize}
                total={Number(data.total)}
                onChange={setPage}
                className="mt-3"
              />
            )}
            <p className="mt-3 text-xs leading-5 text-zinc-500 dark:text-zinc-400">
              工作量按支付日和当前归属统计，成交额为退款前小计。净提成按入账日汇总已定价记录，含待确认、退款冲回和归属更正。分类仅筛选明细。
            </p>
          </Card>
        </>
      )}
      <Drawer
        open={!!selected}
        onClose={() => select(undefined)}
        title="工作明细"
        description={selected?.sourceNo}
      >
        {selected && (
          <div className="space-y-4">
            <StatCard
              label={selected.itemName}
              value={commission(selected)}
              tone="accent"
              hint={statuses[selected.status]}
            />
            <Card title="业务信息">
              <div className="grid grid-cols-2 gap-3">
                {[
                  ['业务日期', when(selected)],
                  ['门店', selected.storeName],
                  ['业务类别', categories[selected.sourceType]],
                  ['参与或变动', activity(selected)],
                  ['数量', selected.quantity],
                  ['成交小计', selected.amount == null ? '暂无' : money(selected.amount)],
                ].map(([title, value]) => (
                  <div key={title} className="rounded-md bg-stone-50 p-3 dark:bg-zinc-900">
                    <p className="text-xs text-zinc-500">{title}</p>
                    <p className="mt-1 text-sm font-medium">{value ?? '暂无'}</p>
                  </div>
                ))}
              </div>
            </Card>
          </div>
        )}
      </Drawer>
    </div>
  );
}
