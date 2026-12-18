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
}
export interface Report {
  revenue: number;
  pending: number;
  salaries: number;
  expenses: number;
  estimatedProfit: number;
  missing: number;
  rows: Cost[];
}
