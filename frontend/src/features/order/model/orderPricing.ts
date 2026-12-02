/**
 * 收银金额纯函数：金额按分计算，行折扣按正数金额 HALF_UP 保留两位。
 * 订单头的折前金额使用收银确认价，不使用基准单价。
 */

export const MONEY_TEXT_RE = /^\d{1,9}(\.\d{0,2})?$/;

export interface PricingLine {
  price: number | string;
  quantity: number;
  discountRate: number;
}

export interface OrderPricingTotals {
  itemAmount: number;
  payable: number;
  discountAmount: number;
}

function cents(value: number | string): number {
  const amount = typeof value === 'string' ? Number(value) : value;
  return Number.isFinite(amount) ? Math.round(amount * 100) : 0;
}

/** 历史0按旧规则视为不折；非法折扣须显式核对，不能掩盖成正常优惠。 */
export function effectiveDiscountRate(rate: number): number {
  if (rate === 0) return 1;
  if (!Number.isFinite(rate) || rate < 0 || rate > 1) throw new Error('会员等级折扣必须在0到1之间');
  return rate;
}

export function lineSubtotal(line: PricingLine): number {
  const grossCents = cents(line.price) * line.quantity;
  const rateHundredths = Math.round(effectiveDiscountRate(line.discountRate) * 100);
  return Number((BigInt(grossCents) * BigInt(rateHundredths) + 50n) / 100n) / 100;
}

export function calculateOrderTotals(lines: PricingLine[]): OrderPricingTotals {
  const itemCents = lines.reduce((sum, line) => sum + cents(line.price) * line.quantity, 0);
  const payableCents = lines.reduce(
    (sum, line) => sum + Math.round(lineSubtotal(line) * 100),
    0,
  );
  return {
    itemAmount: itemCents / 100,
    payable: payableCents / 100,
    discountAmount: (itemCents - payableCents) / 100,
  };
}
