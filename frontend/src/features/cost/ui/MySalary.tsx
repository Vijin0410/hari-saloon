import { useEffect, useState } from 'react';
import { costApi } from '@/shared/api/modules/costApi';
import { formatCurrency as money, formatDateTime } from '@/shared/lib/format';
import { Button } from '@/shared/ui/Button';
import { Drawer } from '@/shared/ui/Drawer';
import { Field } from '@/shared/ui/Field';
import { Input } from '@/shared/ui/Input';
import { PageLoading } from '@/shared/ui/PageLoading';
import { EmptyState } from '@/shared/ui/EmptyState';
import { StatCard } from '@/shared/ui/StatCard';
import { ReasonDialog, type ReasonAction } from './MonthDialogs';
import type { MySalary as Salary } from '../model/costSchemas';

export function MySalary({ close }: { close: () => void }) {
  const today = new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Shanghai' }).format(new Date());
  const [period, setPeriod] = useState(() =>
    new Date(Date.UTC(Number(today.slice(0, 4)), Number(today.slice(5, 7)) - 2, 1))
      .toISOString()
      .slice(0, 7),
  );
  const [rows, setRows] = useState<Salary[]>();
  const [error, setError] = useState('');
  const [version, refresh] = useState(0);
  const [action, setAction] = useState<ReasonAction>();
  function reload() {
    setRows(undefined);
    setError('');
    refresh((n) => n + 1);
  }
  useEffect(() => {
    if (!period) return;
    let live = true;
    costApi
      .salaries(period)
      .then((r) => {
        if (live) setRows(r);
      })
      .catch((e) => {
        if (live) setError(e.message);
      });
    return () => {
      live = false;
    };
  }, [period, version]);
  return (
    <>
      <Drawer
        open={!action}
        title="我的工资"
        description="按归属月查看各门店已登记发放的工资"
        onClose={close}
      >
        <div className="space-y-4">
          <Field label="归属月份">
            <Input
              type="month"
              max={today.slice(0, 7)}
              value={period}
              onChange={(e) => {
                setPeriod(e.target.value);
                reload();
              }}
            />
          </Field>
          {!period ? (
            <p>请选择月份</p>
          ) : error ? (
            <div role="alert">
              {error} <Button onClick={reload}>重试</Button>
            </div>
          ) : !rows ? (
            <PageLoading />
          ) : !rows.length ? (
            <EmptyState title="暂无已发工资" description="请核对归属月份或向门店确认发放进度。" />
          ) : (
            rows.map((row) => (
              <StatCard
                key={row.id}
                label={row.storeName + ' · 含补扣实发'}
                value={money(row.net)}
                tone="accent"
                hint={'发放登记于 ' + formatDateTime(row.paidAt)}
                extra={
                  <Button
                    size="sm"
                    variant="secondary"
                    disabled={row.issues.some((i) => !i.reviewTime)}
                    onClick={() =>
                      setAction({
                        title: '提交工资异议',
                        description: period + ' · ' + row.storeName + ' · 实发 ' + money(row.net),
                        confirm: '提交复核',
                        send: (reason) => costApi.issue(row.storeId, period, row.id, reason),
                      })
                    }
                  >
                    申请复核
                  </Button>
                }
              >
                {row.hourlyRate != null && (
                  <p className="mb-3 text-sm">
                    时薪 {money(row.hourlyRate)} × {row.workHours} 小时
                  </p>
                )}
                <div className="grid grid-cols-2 gap-2">
                  {(
                    [
                      ['底薪', row.amount],
                      ['保底', row.guarantee],
                      ['发放时提成', row.paidCommission],
                      ['补贴与奖金', row.bonus],
                      ['代扣', row.deduction],
                      ['后续补扣', row.adjustment],
                    ] as const
                  ).map(([label, value]) => (
                    <div key={label} className="rounded-lg bg-stone-50 p-3 dark:bg-zinc-900">
                      <div className="text-xs text-zinc-500">{label}</div>
                      {money(value)}
                    </div>
                  ))}
                </div>
                {row.issues.map((i) => (
                  <div key={i.id} className="mt-3 space-y-1 break-words text-sm">
                    <p className="text-xs text-zinc-500">{formatDateTime(i.createTime)}</p>
                    <p>{i.reason}</p>
                    <p className="font-medium">{i.reply ? '答复 · ' + i.reply : '待复核'}</p>
                  </div>
                ))}
              </StatCard>
            ))
          )}
        </div>
      </Drawer>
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
    </>
  );
}
