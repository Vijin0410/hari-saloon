import type { OrderPageVO } from './orderTypes';

type PendingExpiry = Pick<OrderPageVO, 'guestPendingExpireTime'>;

function expiryTime(order: PendingExpiry): number | null {
  if (!order.guestPendingExpireTime) return null;
  const value = new Date(order.guestPendingExpireTime.replace(' ', 'T')).getTime();
  return Number.isFinite(value) ? value : null;
}

/** 到点即失效；会员没有散客过期时间，最终可操作性始终由后端校验。 */
export function isPendingExpired(order: PendingExpiry, now: number): boolean {
  const expiry = expiryTime(order);
  return expiry !== null && expiry <= now;
}

/** 只为下一笔尚未到期的挂单设定时器，已过期项由列表立即过滤。 */
export function nextPendingExpiry(orders: PendingExpiry[], now: number): number | null {
  let next: number | null = null;
  for (const order of orders) {
    const expiry = expiryTime(order);
    if (expiry !== null && expiry > now && (next === null || expiry < next)) next = expiry;
  }
  return next;
}
