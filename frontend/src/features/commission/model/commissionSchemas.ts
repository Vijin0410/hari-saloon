import { z } from 'zod';
export const commissionRuleSchema = z.object({
  name: z.string().trim().min(1, '规则名称不能为空').max(64, '规则名称不能超过64字'),
  storeId: z.string(), sourceType: z.enum(['SERVICE', 'GOODS', 'RECHARGE']),
  mode: z.enum(['PERCENT', 'FIXED']), basis: z.enum(['LABOR', 'NET']),
  value: z.string().regex(/^\d{1,9}(\.\d{1,2})?$/, '请输入最多两位小数的数量'),
  assistantShare: z.string().regex(/^\d{1,3}(\.\d{1,2})?$/, '助理份额格式不正确').refine((v) => Number(v) <= 100, '助理份额不能超过100%'),
  refundClawback: z.union([z.literal(0), z.literal(1)]), startDate: z.string().min(1, '生效日期不能为空'),
}).superRefine((v, ctx) => { if (v.mode === 'PERCENT' && Number(v.value) > 100) ctx.addIssue({ code: 'custom', path: ['value'], message: '提成比例不能超过100%' }); });
export type CommissionRuleValues = z.infer<typeof commissionRuleSchema>;

export const commissionSettlementSchema = z.object({
  reason: z.string().trim().min(1, '结算说明不能为空').max(255, '结算说明不能超过255字'),
});
export type CommissionSettlementValues = z.infer<typeof commissionSettlementSchema>;
