import { useEffect, useState } from 'react';
import { download } from '@/features/finance/model/exportFinance';
import { costApi } from '@/shared/api/modules/costApi';
import { formatCurrency as money } from '@/shared/lib/format';
import { Button } from '@/shared/ui/Button';
import { Drawer } from '@/shared/ui/Drawer';
import { EmptyState } from '@/shared/ui/EmptyState';
import { PageLoading } from '@/shared/ui/PageLoading';
import { Pagination } from '@/shared/ui/Pagination';
import { StatCard } from '@/shared/ui/StatCard';
import { Table } from '@/shared/ui/Table';
import type { Overview, StoreSummary } from '../model/costSchemas';

const pageSize = 10;

function exportOverview(period: string, data: Overview) {
  download('跨店月报-' + period, [
    [
      '归属月',
      '门店',
      '已确认净收入',
      '待确认金额',
      '员工成本',
      '经营费用',
      '暂估利润',
      '最近关账利润',
      '已发放人数',
      '应登记人数',
      '费用凭据数',
    ],
    ...data.stores.map((s) => [
      period,
      s.storeName,
      s.revenue,
      s.pending,
      s.salaries,
      s.expenses,
      s.estimatedProfit,
      s.closedProfit ?? '暂无',
      s.paidCount,
      s.staffCount,
      s.expenseCount,
    ]),
    [
      period,
      '合计',
      data.revenue,
      data.pending,
      data.salaries,
      data.expenses,
      data.estimatedProfit,
    ],
  ]);
}

export function MonthOverview({
  period,
  close,
  selectStore,
}: {
  period: string;
  close: () => void;
  selectStore: (id: string) => void;
}) {
  const [data, setData] = useState<Overview>();
  const [error, setError] = useState('');
  const [version, retry] = useState(0);
  const [page, setPage] = useState(1);
  useEffect(() => {
    let live = true;
    costApi
      .overview(period)
      .then((result) => {
        if (live) setData(result);
      })
      .catch((e) => {
        if (live) setError(e instanceof Error ? e.message : '月报加载失败');
      });
    return () => {
      live = false;
    };
  }, [period, version]);

  return (
    <Drawer
      open
      width="1100px"
      onClose={close}
      title={'跨店月报 · ' + period}
      description="汇总当前可见门店。点击门店名称查看当月工资、费用和关账记录。"
    >
      {error ? (
        <EmptyState
          title="月报加载失败"
          description={error}
          action={
            <Button
              onClick={() => {
                setError('');
                retry((n) => n + 1);
              }}
            >
              重试
            </Button>
          }
        />
      ) : !data ? (
        <PageLoading />
      ) : !data.stores.length ? (
        <EmptyState title="暂无可见门店" />
      ) : (
        <div className="space-y-4">
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
            <StatCard
              label="已确认净收入"
              value={money(data.revenue)}
              hint={'待确认 ' + money(data.pending)}
            />
            <StatCard
              label="员工成本"
              value={money(data.salaries)}
              hint="未登记工资仅计已定价提成"
            />
            <StatCard label="经营费用" value={money(data.expenses)} hint="含原月费用更正" />
            <StatCard
              label="管理利润 · 暂估"
              value={money(data.estimatedProfit)}
              tone="accent"
              hint="已确认净收入减员工成本和经营费用"
            />
          </div>
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h3 className="text-sm font-semibold">门店明细 · {data.stores.length} 家</h3>
            <Button size="sm" variant="secondary" onClick={() => exportOverview(period, data)}>
              导出全部门店
            </Button>
          </div>
          <Table<StoreSummary>
            data={data.stores.slice((page - 1) * pageSize, page * pageSize)}
            rowKey={(s) => s.storeId}
            columns={[
              {
                title: '门店',
                render: (s) => (
                  <Button size="sm" variant="soft" onClick={() => selectStore(s.storeId)}>
                    {s.storeName}
                  </Button>
                ),
              },
              { title: '已确认净收入', align: 'right', render: (s) => money(s.revenue) },
              { title: '待确认', align: 'right', render: (s) => money(s.pending) },
              { title: '员工成本', align: 'right', render: (s) => money(s.salaries) },
              {
                title: '已发 / 应登记',
                align: 'right',
                render: (s) => s.paidCount + ' / ' + s.staffCount,
              },
              {
                title: '经营费用',
                align: 'right',
                render: (s) => (
                  <>
                    {money(s.expenses)}
                    <div className="text-xs text-zinc-500">{s.expenseCount} 张凭据</div>
                  </>
                ),
              },
              {
                title: '暂估利润',
                align: 'right',
                render: (s) => <strong>{money(s.estimatedProfit)}</strong>,
              },
              {
                title: '最近关账利润',
                align: 'right',
                render: (s) => (s.closedProfit == null ? '暂无' : money(s.closedProfit)),
              },
            ]}
          />
          {data.stores.length > pageSize && (
            <Pagination
              pageNum={page}
              pageSize={pageSize}
              total={data.stores.length}
              onChange={setPage}
            />
          )}
          <p className="text-xs leading-5 text-zinc-500 dark:text-zinc-400">
            最近关账利润取当月最后一次审核通过的版本。后续补扣和费用更正先计入暂估利润，复核通过后才更新关账利润。费用张数只计有效原始凭据。
          </p>
        </div>
      )}
    </Drawer>
  );
}
