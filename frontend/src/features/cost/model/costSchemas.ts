import { z } from 'zod';
export const types = {
  SALARY: '工资',
  RENT: '房租物业',
  UTILITY: '水电',
  GOODS: '商品成本',
  MATERIAL: '服务耗材',
  OTHER: '其他',
};
const amount = z.string().regex(/^\d{1,9}(\.\d{1,2})?$/, '请输入非负金额，最多两位小数');
export const costSchema = z
  .object({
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
  paidCommission?: number;
  verifiedCommission?: number;
  difference: number;
  adjustment: number;
  settlementIds?: string;
  currentSettlementIds?: string;
}
export interface Report {
  revenue: number;
  pending: number;
  salaries: number;
  expenses: number;
  estimatedProfit: number;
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
