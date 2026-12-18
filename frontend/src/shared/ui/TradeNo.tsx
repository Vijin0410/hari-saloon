import { tradeSource } from '@/shared/lib/tradeSource';
import { Badge } from './Badge';

export function TradeNo({ no }: { no?: string | null }) {
  const channel = tradeSource(no);
  return (
    <span className="inline-flex flex-wrap items-center gap-1">
      {channel && <Badge tone={channel === '抖音' ? 'info' : 'warning'}>{channel}</Badge>}
      {no || '暂无'}
    </span>
  );
}
