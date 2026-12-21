import type { CommissionGroup, CommissionReport } from '../model/commissionTypes';
import { Card } from '@/shared/ui/Card';
import { Table } from '@/shared/ui/Table';
import { Button } from '@/shared/ui/Button';
import { StatCard } from '@/shared/ui/StatCard';
import { formatCurrency } from '@/shared/lib/format';

const SOURCE: Record<string, string> = {
  SERVICE: '服务履约',
  GOODS: '商品销售',
  RECHARGE: '充值销售',
};

/** 店长核对三类业绩与退款影响，从员工排行进入同范围明细。 */
export function CommissionReportPanels({
  report,
  period,
  onStaff,
}: {
  report: CommissionReport;
  period: string;
  onStaff: (row: CommissionGroup) => void;
}) {
  if (!report.total) return null;
  const days = /^\d{4}-\d{2}$/.test(period)
    ? new Date(Number(period.slice(0, 4)), Number(period.slice(5)), 0).getDate()
    : 0;
  const trend = Array.from({ length: days }, (_, i) => {
    const key = `${period}-${String(i + 1).padStart(2, '0')}`;
    return { key, value: report.trend.find((r) => r.key === key)?.commissionAmount ?? 0 };
  });
  const max = Math.max(1, ...trend.map((r) => Math.abs(r.value)));
  return (
    <div className="space-y-4">
      <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
        <StatCard
          label="业绩面额净额"
          value={formatCurrency(report.faceAmount)}
          hint="含当期退款与人员更正"
        />
        <StatCard
          label="已计金额的应计提成"
          value={
            report.total === report.unpricedCount
              ? '待定价'
              : formatCurrency(report.commissionAmount)
          }
          hint={`另有 ${report.unpricedCount} 条金额待确定`}
          tone="accent"
        />
        <StatCard
          label="待确认 / 待处理"
          value={String(report.pendingCount)}
          hint={`筛选范围共 ${report.total} 条记录`}
        />
        <StatCard
          label="已结算提成"
          value={formatCurrency(report.settledAmount)}
          hint="原月结快照保持不变"
        />
      </div>
      <div className="grid gap-3 md:grid-cols-3">
        {Object.entries(SOURCE).map(([key, label]) => {
          const row = report.sources.find((s) => s.key === key);
          return (
            <StatCard
              key={key}
              label={label}
              value={row ? formatCurrency(row.faceAmount) : '暂无'}
              hint={
                row
                  ? `提成 ${row.recordCount === row.unpricedCount ? '待定价' : formatCurrency(row.commissionAmount)} · 待定 ${row.unpricedCount} 条`
                  : '暂无记录'
              }
            />
          );
        })}
      </div>
      <Card title="消费客次与客单价">
        <div className="flex flex-wrap gap-x-6 gap-y-2 text-sm">
          <strong>{report.visits} 客次</strong>
          <strong>
            客单价 {report.averageTicket == null ? '暂无' : formatCurrency(report.averageTicket)}
          </strong>
          <span className="text-xs text-zinc-500">
            按原始计提的消费订单去重，金额取分摊面额。充值、退款与人员更正不计入。
          </span>
        </div>
      </Card>
      <Card
        title="每日应计提成趋势"
        extra={<span className="text-xs text-zinc-500">{period} · 含回冲，红色为负</span>}
      >
        <div className="overflow-x-auto">
          <div
            className="flex min-w-[640px] items-end gap-1"
            role="img"
            aria-label={`${period} 每日应计提成，包含退款与更正`}
          >
            {trend.map((row) => (
              <div
                key={row.key}
                className="flex min-w-4 flex-1 flex-col items-center gap-2"
                title={`${row.key}：${formatCurrency(row.value)}`}
              >
                <div className="flex h-28 w-full items-end rounded bg-stone-50 dark:bg-zinc-900">
                  <div
                    className={`w-full rounded-t ${row.value < 0 ? 'bg-rose-400' : 'bg-salon-accent/75'}`}
                    style={{
                      height: `${(Math.abs(row.value) / max) * 100}%`,
                      minHeight: row.value ? 2 : 0,
                    }}
                  />
                </div>
                <span className="text-[10px] text-zinc-500">{row.key.slice(-2)}</span>
              </div>
            ))}
          </div>
        </div>
        <p className="mt-3 text-xs text-zinc-500">
          按业务日期归属当期；未确定的提成金额不计入柱高。将鼠标移到日期柱上可查看金额。
        </p>
      </Card>
      <Card
        title="员工业绩排行"
        extra={<span className="text-xs text-zinc-500">按已计金额的应计提成排序</span>}
      >
        <Table
          data={report.staff}
          rowKey={(r) => r.key}
          columns={[
            {
              title: '员工',
              render: (r, i) => (
                <span>
                  {i + 1}. {r.label || '待补归属'}
                </span>
              ),
            },
            { title: '消费客次', render: (r) => r.visits, align: 'right' },
            {
              title: '客单价',
              render: (r) => (r.averageTicket == null ? '暂无' : formatCurrency(r.averageTicket)),
              align: 'right',
            },
            { title: '业绩面额净额', render: (r) => formatCurrency(r.faceAmount), align: 'right' },
            {
              title: '应计提成',
              render: (r) =>
                r.unpricedCount === r.recordCount ? '待定价' : formatCurrency(r.commissionAmount),
              align: 'right',
            },
            {
              title: '待处理 / 金额待定',
              render: (r) => `${r.pendingCount} / ${r.unpricedCount}`,
              align: 'right',
            },
            {
              title: '操作',
              render: (r) =>
                r.key !== 'UNASSIGNED' ? (
                  <Button size="sm" variant="secondary" onClick={() => onStaff(r)}>
                    查看明细
                  </Button>
                ) : (
                  '待补归属'
                ),
            },
          ]}
        />
      </Card>
    </div>
  );
}
