import { useState } from 'react';
import { useAuthStore } from '@/store/useAuthStore';
import { costApi } from '@/shared/api/modules/costApi';
import { formatCurrency as money, formatDateTime } from '@/shared/lib/format';
import { Badge } from '@/shared/ui/Badge';
import { Button } from '@/shared/ui/Button';
import { Card } from '@/shared/ui/Card';
import { Drawer } from '@/shared/ui/Drawer';
import { Table } from '@/shared/ui/Table';
import { StatCard } from '@/shared/ui/StatCard';
import { adjustments, types, type Report, type CloseVersion } from '../model/costSchemas';
import { ReasonDialog, type ReasonAction } from './MonthDialogs';
import { exportMonth } from '../model/exportMonth';

const states = { PENDING: '待复核', APPROVED: '已关账', RETURNED: '已退回' };
export function MonthReview({
  store,
  period,
  name,
  data,
  reload,
}: {
  store: string;
  period: string;
  name: string;
  data: Report;
  reload: () => void;
}) {
  const manage = useAuthStore((s) => s.hasPermission('biz:cost:manage'));
  const review = useAuthStore((s) => s.hasPermission('biz:cost:review'));
  const [action, setAction] = useState<ReasonAction>();
  const [snapshot, setSnapshot] = useState<{ version: CloseVersion; report: Report }>();
  const [error, setError] = useState('');
  const [loading, setLoading] = useState('');
  const latest = data.history[0];
  const approved = data.history.find((h) => h.status === 'APPROVED');
  const pending = latest?.status === 'PENDING';
  const status = pending
    ? '待复核'
    : approved
      ? data.changed
        ? '关账后有变更'
        : '已关账'
      : latest
        ? '已退回'
        : '未关账';
  const staff = data.rows.filter((r) => r.category === 'SALARY');
  const paid = staff.filter((r) => r.paidAt).length;
  const canSubmit = manage && !pending && !data.blockers.length && (!approved || data.changed);
  const label = approved ? '送审重述' : '送审关账';
  const staffName = (id?: string) => staff.find((r) => r.id === id)?.staffName ?? '暂无';
  async function show(version: CloseVersion) {
    setLoading(version.id);
    setError('');
    try {
      setSnapshot({ version, report: await costApi.snapshot(store, period, version.id) });
    } catch (e) {
      setError(e instanceof Error ? e.message : '读取快照失败');
    } finally {
      setLoading('');
    }
  }
  return (
    <>
      <Card
        title={
          <span className="flex items-center gap-2">
            月度关账<Badge tone={status === '已关账' ? 'success' : 'warning'}>{status}</Badge>
          </span>
        }
        extra={
          <div className="flex flex-wrap gap-2">
            <Button
              size="sm"
              variant="secondary"
              onClick={() => exportMonth(name + '-当前核算', data)}
            >
              导出月报
            </Button>
            {canSubmit && (
              <Button
                size="sm"
                onClick={() =>
                  setAction({
                    title: label,
                    description: name + ' · 请核实工资、费用凭据及未发生的费用，送审后暂停编辑。',
                    confirm: label,
                    send: (reason) => costApi.submit(store, period, reason),
                  })
                }
              >
                {label}
              </Button>
            )}
            {pending && review && (
              <>
                <Button
                  size="sm"
                  variant="secondary"
                  onClick={() =>
                    setAction({
                      title: '退回月报',
                      description: name,
                      confirm: '确认退回',
                      send: (reason) => costApi.review(store, period, latest.id, 'return', reason),
                    })
                  }
                >
                  退回
                </Button>
                <Button
                  size="sm"
                  disabled={!!data.blockers.length}
                  onClick={() =>
                    setAction({
                      title: '复核通过并关账',
                      description:
                        name +
                        ' · 第 ' +
                        latest.revision +
                        ' 版 · 送审利润 ' +
                        money(latest.profit) +
                        '。通过后只能追加差额。',
                      confirm: '确认关账',
                      send: (reason) => costApi.review(store, period, latest.id, 'approve', reason),
                    })
                  }
                >
                  复核关账
                </Button>
              </>
            )}
          </div>
        }
      >
        <div className="flex flex-wrap gap-x-6 gap-y-2 text-sm">
          <span>
            工资已发放 {paid} / {staff.length} 人
          </span>
          <span>费用凭据 {data.rows.length - staff.length} 张</span>
          <span>差额凭据 {data.adjustments.length} 张</span>
          {approved && (
            <span>
              最近关账利润 {money(approved.profit)} · 差额{' '}
              {money(Number(data.estimatedProfit) - Number(approved.profit))}
            </span>
          )}
        </div>
        {!!data.blockers.length && (
          <div className="mt-3 flex flex-wrap gap-2">
            {data.blockers.map((text) => (
              <Badge key={text} tone="warning">
                {text}
              </Badge>
            ))}
          </div>
        )}
        {latest?.status === 'RETURNED' && (
          <p className="mt-2 break-words text-sm text-amber-700 dark:text-amber-300">
            退回意见 · {latest.reply}
          </p>
        )}
        {!!data.history.length && (
          <div className="mt-4">
            <Table
              data={data.history}
              rowKey={(h) => h.id}
              columns={[
                { title: '版本', render: (h) => '第 ' + h.revision + ' 版' },
                { title: '状态', render: (h) => states[h.status] },
                { title: '送审利润', render: (h) => money(h.profit) },
                {
                  title: '送审说明 / 时间',
                  render: (h) => (
                    <div className="max-w-xs break-words">
                      {h.reason}
                      <p className="text-xs text-zinc-500">
                        {formatDateTime(h.createTime)} · ID {h.createBy}
                      </p>
                    </div>
                  ),
                },
                {
                  title: '复核意见 / 时间',
                  render: (h) =>
                    h.reviewTime ? (
                      <div className="max-w-xs break-words">
                        {h.reply}
                        <p className="text-xs text-zinc-500">
                          {formatDateTime(h.reviewTime)} · ID {h.reviewBy}
                        </p>
                      </div>
                    ) : (
                      '待复核'
                    ),
                },
                {
                  title: '操作',
                  render: (h) => (
                    <Button
                      size="sm"
                      variant="secondary"
                      disabled={!!loading}
                      loading={loading === h.id}
                      onClick={() => void show(h)}
                    >
                      查看快照
                    </Button>
                  ),
                },
              ]}
            />
          </div>
        )}
        {error && (
          <p role="alert" className="mt-2 text-rose-600">
            {error}
          </p>
        )}
      </Card>
      {!!data.issues.length && (
        <Card title="工资异议">
          <Table
            data={data.issues}
            rowKey={(r) => r.id}
            columns={[
              { title: '员工', render: (r) => staffName(r.costId) },
              { title: '提交时间', render: (r) => formatDateTime(r.createTime) },
              {
                title: '问题',
                render: (r) => <div className="max-w-xs break-words">{r.reason}</div>,
              },
              {
                title: '复核答复',
                render: (r) =>
                  r.reply ? (
                    <div className="max-w-xs break-words">{r.reply}</div>
                  ) : manage ? (
                    <Button
                      size="sm"
                      onClick={() =>
                        setAction({
                          title: '答复工资异议',
                          description: staffName(r.costId) + ' · ' + r.reason,
                          confirm: '确认答复',
                          send: (reason) => costApi.resolve(store, period, r.id, reason),
                        })
                      }
                    >
                      答复
                    </Button>
                  ) : (
                    '待复核'
                  ),
              },
            ]}
          />
        </Card>
      )}
      {!!data.adjustments.length && (
        <Card title="差额凭据">
          <Table
            data={data.adjustments}
            rowKey={(a) => a.id}
            columns={[
              { title: '登记时间', render: (a) => formatDateTime(a.createTime) },
              {
                title: '类别',
                render: (a) => adjustments[a.kind] + (a.costId ? ' · ' + staffName(a.costId) : ''),
              },
              { title: '金额', render: (a) => money(a.amount) },
              { title: '凭据', render: (a) => a.evidence },
              {
                title: '原因',
                render: (a) => <div className="max-w-xs break-words">{a.reason}</div>,
              },
              { title: '提成月结单', render: (a) => a.settlementIds || '暂无' },
            ]}
          />
        </Card>
      )}
      {action && (
        <ReasonDialog
          action={action}
          close={() => setAction(undefined)}
          saved={() => {
            setAction(undefined);
            reload();
          }}
        />
      )}
      {snapshot && (
        <Drawer
          open
          title={'月报快照 · 第 ' + snapshot.version.revision + ' 版'}
          description={name}
          width="720px"
          onClose={() => setSnapshot(undefined)}
          footer={
            <Button
              onClick={() =>
                exportMonth(name + '-第' + snapshot.version.revision + '版', snapshot.report)
              }
            >
              导出此版
            </Button>
          }
        >
          <div className="space-y-4">
            <div className="grid gap-3 sm:grid-cols-2">
              {(
                [
                  ['已确认净收入', snapshot.report.revenue],
                  ['员工成本', snapshot.report.salaries],
                  ['经营费用', snapshot.report.expenses],
                  ['管理利润', snapshot.report.estimatedProfit],
                ] as const
              ).map(([key, v]) => (
                <StatCard key={key} label={key} value={money(v)} />
              ))}
            </div>
            <Card title="原始凭据与工资">
              <Table
                data={snapshot.report.rows}
                rowKey={(r) => r.id!}
                columns={[
                  { title: '类别 / 员工', render: (r) => r.staffName || types[r.category] },
                  { title: '凭据', render: (r) => r.evidence },
                  { title: '应发 / 费用', render: (r) => money(r.gross ?? r.amount) },
                  { title: '实发', render: (r) => (r.net == null ? '暂无' : money(r.net)) },
                ]}
              />
            </Card>
            <Card title="差额凭据">
              <Table
                data={snapshot.report.adjustments}
                rowKey={(a) => a.id}
                columns={[
                  { title: '凭据', render: (a) => a.evidence },
                  { title: '金额', render: (a) => money(a.amount) },
                  { title: '原因', render: (a) => a.reason },
                ]}
              />
            </Card>
          </div>
        </Drawer>
      )}
    </>
  );
}
