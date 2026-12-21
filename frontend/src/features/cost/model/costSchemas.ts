import { z } from 'zod';
export const types = {
  SALARY: '工资',
  RENT: '房租物业',
  UTILITY: '水电',
  GOODS: '商品成本',
  MATERIAL: '服务耗材',
  OTHER: '其他',
};
export const amount = z.string().regex(/^\d{1,9}(\.\d{1,2})?$/, '请输入非负金额，最多两位小数');
export const costSchema = z
  .object({
    workHours: z.string().optional(),
    category: z.enum(['SALARY', 'RENT', 'UTILITY', 'GOODS', 'MATERIAL', 'OTHER']),
    evidence: z.string().trim().min(1, '请填写凭据编号').max(100),
    amount,
    guarantee: amount,
    bonus: amount,
    deduction: amount,
    employer: amount,
  })
  .refine((r) => r.category === 'SALARY' || Number(r.amount) > 0, {
    path: ['amount'],
    message: '费用须大于零',
  });
export interface Cost {
  id?: string;
  staffId?: string;
  staffName?: string;
  category: keyof typeof types;
  evidence?: string;
  amount: number;
  guarantee: number;
  bonus: number;
  deduction: number;
  employer: number;
  gross: number;
  net: number;
  pending: number;
  commission: number;
  paidAt?: string;
  allocationId?: string;
  allocationWeight?: number;
  profileId?: string;
  hourlyRate?: number;
  workHours?: number;
  paidCommission?: number;
  verifiedCommission?: number;
  difference: number;
  adjustment: number;
  settlementIds?: string;
  currentSettlementIds?: string;
}
export interface MonthTotals {
  revenue: number;
  pending: number;
  salaries: number;
  expenses: number;
  estimatedProfit: number;
}
export interface StoreSummary extends MonthTotals {
  storeId: string;
  storeName: string;
  closedProfit?: number | null;
  staffCount: number;
  paidCount: number;
  expenseCount: number;
}
export interface Overview extends MonthTotals {
  stores: StoreSummary[];
}
export interface Report extends MonthTotals {
  missing: number;
  rows: Cost[];
  adjustments: Adjustment[];
  issues: SalaryIssue[];
  history: CloseVersion[];
  blockers: string[];
  changed: boolean;
}

export interface CloseVersion {
  id: string;
  revision: number;
  status: 'PENDING' | 'APPROVED' | 'RETURNED';
  profit: number;
  reason: string;
  createBy: string;
  createTime: string;
  reply?: string;
  reviewBy?: string;
  reviewTime?: string;
}
export interface SalaryIssue {
  id: string;
  costId: string;
  reason: string;
  createTime: string;
  reply?: string;
  reviewTime?: string;
}
export interface MySalary {
  id: string;
  storeId: string;
  storeName: string;
  amount: number;
  guarantee: number;
  hourlyRate?: number;
  workHours?: number;
  paidCommission: number;
  bonus: number;
  adjustment: number;
  deduction: number;
  net: number;
  paidAt: string;
  issues: SalaryIssue[];
}
export const adjustments = { SALARY: '工资补扣', COMMISSION: '提成差额', EXPENSE: '费用更正' };
export type AdjustmentKind = keyof typeof adjustments;
export interface Adjustment {
  id: string;
  costId?: string;
  amount: number;
  kind: AdjustmentKind;
  reason: string;
  evidence: string;
  settlementIds?: string;
  createTime: string;
}
export const reasonSchema = z.object({
  reason: z.string().trim().min(1, '请填写说明').max(255, '说明不能超过255字'),
});
export const adjustmentSchema = reasonSchema
  .extend({
    evidence: z.string().trim().min(1, '请填写凭据编号').max(100, '凭据编号不能超过100字'),
    amount: z.string().regex(/^-?\d{1,9}(\.\d{1,2})?$/, '金额最多九位整数、两位小数'),
    kind: z.enum(['SALARY', 'COMMISSION', 'EXPENSE']),
  })
  .refine((v) => v.kind === 'COMMISSION' || Number(v.amount) !== 0, {
    path: ['amount'],
    message: '调整金额不能为零',
  });
export type AdjustmentValues = z.infer<typeof adjustmentSchema>;

export const profileSchema = z
  .object({
    effectiveMonth: z.string().regex(/^[1-9][0-9]{3}-(0[1-9]|1[0-2])$/, '请选择生效月份'),
    mode: z.enum(['MONTHLY', 'HOURLY']),
    rate: amount,
    guarantee: amount,
    reason: z.string().trim().min(1, '请填写定薪依据').max(180, '定薪依据最多180字'),
  })
  .refine((v) => v.mode !== 'HOURLY' || Number(v.rate) > 0, {
    path: ['rate'],
    message: '时薪须大于零',
  });
export type ProfileValues = z.infer<typeof profileSchema>;
export interface SalaryProfile {
  id: string;
  effectiveMonth: string;
  mode: 'MONTHLY' | 'HOURLY';
  rate: number;
  guarantee: number;
  reason: string;
  voidAt?: string;
}

export function wageSchema(period: string, hourly: boolean) {
  const maxHours =
    new Date(Date.UTC(Number(period.slice(0, 4)), Number(period.slice(5)), 0)).getUTCDate() * 24;
  return costSchema.refine(
    (v) =>
      !hourly ||
      (/^\d{1,3}(\.\d{1,2})?$/.test(v.workHours ?? '') && Number(v.workHours) <= maxHours),
    { path: ['workHours'], message: '请输入本月有效工时' },
  );
}

// 时薪、工时均最多两位小数，用整数分和百分之一小时计算后四舍五入。
export function hourlyPay(rate: number, hours: string) {
  const cents = Math.round(rate * 100);
  const units = Math.round(Number(hours) * 100);
  if (!Number.isFinite(units) || units < 0 || units > 74400) return '';
  return (Math.floor((cents * units + 50) / 100) / 100).toFixed(2);
}

export const allocationSchema = z
  .object({
    weights: z.array(
      z
        .string()
        .refine(
          (v) => !v || (/^[1-9]\d{0,6}$/.test(v) && Number(v) <= 1000000),
          '请输入1至1000000的整数',
        ),
    ),
  })
  .refine(
    (v) => {
      const count = v.weights.filter(Boolean).length;
      return count >= 2 && count <= 100;
    },
    { path: ['weights', 'root'], message: '请选择2至100家门店' },
  );
export interface AllocationRequest {
  cost: object;
  stores: { storeId: string; weight: number }[];
}
export interface CostShare {
  storeId: string;
  storeName: string;
  weight: number;
  amount: number;
  guarantee: number;
  bonus: number;
  deduction: number;
  employer: number;
}
