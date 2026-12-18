/**
 * 本人工作趋势。补齐无业务日期，按正负绘制提成，选择日期可进入该日全部明细。
 */
import { useState } from 'react';
import type { WorkDay } from '@/features/myWork/model/myWorkTypes';
import type { WorkRange } from '@/features/myWork/model/myWorkSchemas';
import { formatCurrency } from '@/shared/lib/format';
import { Card } from '@/shared/ui/Card';
import { Button } from '@/shared/ui/Button';

interface WorkTrendProps {
  trend: WorkDay[];
  range: WorkRange;
  onDay: (date: string) => void;
}

export function WorkTrend({ trend, range, onDay }: WorkTrendProps) {
  const [metric, setMetric] = useState<'commissionAmount' | 'serviceCount'>('commissionAmount');
  const [focus, setFocus] = useState(trend.at(-1)?.businessDate ?? range.endDate);
  const byDay = new Map(trend.map((d) => [d.businessDate, d]));
  const count = (Date.parse(range.endDate) - Date.parse(range.startDate)) / 86400000 + 1;
  const dates = Array.from({ length: count }, (_, i) =>
    new Date(Date.parse(range.startDate) + i * 86400000).toISOString().slice(0, 10),
  );
  const values = dates.map((date) => Number(byDay.get(date)?.[metric] ?? 0));
  const positive = Math.max(0, ...values);
  const negative = Math.abs(Math.min(0, ...values));
  const scale = Math.max(1, positive + negative);
  const zero = (100 * negative) / scale;
  const day = byDay.get(focus);
  return (
    <Card
      title="我的每日趋势"
      extra={
        <div className="flex gap-1">
          <Button
            size="sm"
            variant={metric === 'commissionAmount' ? 'soft' : 'ghost'}
            onClick={() => setMetric('commissionAmount')}
          >
            净提成
          </Button>
          <Button
            size="sm"
            variant={metric === 'serviceCount' ? 'soft' : 'ghost'}
            onClick={() => setMetric('serviceCount')}
          >
            服务次数
          </Button>
        </div>
      }
    >
      <div className="overflow-x-auto">
        <div className="flex gap-1" style={{ minWidth: dates.length * 48 }}>
          {dates.map((date, i) => {
            const amount = values[i];
            const text = metric === 'commissionAmount' ? formatCurrency(amount) : amount + ' 次';
            return (
              <button
                type="button"
                key={date}
                title={date + ' · ' + text}
                aria-label={date + ' · ' + text}
                aria-pressed={focus === date}
                onClick={() => setFocus(date)}
                className="min-w-0 flex-1 rounded-md p-1 text-xs text-zinc-500 hover:bg-salon-paper aria-pressed:bg-violet-50 aria-pressed:text-violet-700 dark:hover:bg-zinc-900 dark:aria-pressed:bg-violet-950 dark:aria-pressed:text-violet-200"
              >
                <span className="relative my-2 block h-24">
                  <span
                    className="absolute inset-x-0 border-b border-zinc-300 dark:border-zinc-700"
                    style={{ bottom: zero + '%' }}
                  />
                  <span
                    className={
                      'absolute left-1/2 w-4 -translate-x-1/2 rounded-sm ' +
                      (amount < 0 ? 'bg-rose-500' : 'bg-salon-accent dark:bg-violet-400')
                    }
                    style={{
                      height: (100 * Math.abs(amount)) / scale + '%',
                      bottom: (amount < 0 ? zero + (100 * amount) / scale : zero) + '%',
                    }}
                  />
                </span>
                {date.slice(5)}
              </button>
            );
          })}
        </div>
      </div>
      <div className="mt-3 flex flex-wrap items-center justify-between gap-2 rounded-md bg-stone-50 p-3 text-xs dark:bg-zinc-900">
        <strong>{focus}</strong>
        <span>服务 {day?.serviceCount ?? 0} 次</span>
        <span>商品 {day?.goodsCount ?? 0} 件</span>
        <span>充值 {formatCurrency(day?.rechargeAmount)}</span>
        <span>净提成 {formatCurrency(day?.commissionAmount)}</span>
        {Number(day?.unpricedCount) > 0 && (
          <span className="text-amber-600">{day?.unpricedCount} 条待核对</span>
        )}
        <Button size="sm" variant="secondary" onClick={() => onDay(focus)}>
          查看当天明细
        </Button>
      </div>
    </Card>
  );
}
