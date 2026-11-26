import { z } from 'zod';

const amount = z.string().trim().regex(/^\d{1,10}(\.\d{1,2})?$/, '请输入最多2位小数的非负金额');
const date = z.string().regex(/^\d{4}-\d{2}-\d{2}$/, '请选择日期');
export const reconcilePaymentSchema = z.object({
  merchantAccountId: z.string().trim().min(1, '渠道商户号不能为空').max(128, '渠道商户号长度不能超过128'),
  transactionId: z.string().trim().min(1, '渠道交易号不能为空').max(128, '渠道交易号长度不能超过128'),
  merchantGrossAmount: amount,
  feeAmount: amount,
  merchantAmount: amount,
  settleDate: z.union([z.literal(''), date]),
  reason: z.string().trim().min(1, '对账说明不能为空').max(500, '对账说明长度不能超过500'),
  evidenceReference: z.string().trim().min(1, '对账凭证不能为空').max(500, '对账凭证长度不能超过500'),
}).refine((v) => Math.round(Number(v.merchantGrossAmount) * 100) - Math.round(Number(v.feeAmount) * 100) === Math.round(Number(v.merchantAmount) * 100), {
  path: ['merchantAmount'], message: '费前所得减手续费必须等于交易净额',
});
const billLine = z.object({
  transactionId: z.string().min(1).max(128), outTradeNo: z.string().min(1).max(64),
  amount: z.number().nonnegative(), payerAmount: z.number().nonnegative().optional(),
  merchantGrossAmount: z.number().nonnegative(), feeAmount: z.number().nonnegative(), merchantAmount: z.number().nonnegative(),
  settleDate: date.optional(), rawLine: z.string().min(1).max(10000),
});
export const statementPayloadSchema = z.object({
  storeId: z.union([z.string().min(1), z.number().positive()]),
  channel: z.enum(['wxpay', 'alipay', 'shouqianba', 'saibe', 'fuzhanggui', 'manual']),
  merchantAccountId: z.string().min(1).max(128), statementDate: date,
  statementNo: z.string().min(1).max(128), sourceFile: z.string().min(1).max(500),
  platformSettleAmount: z.number().nonnegative().optional(), bankSettleAmount: z.number().nonnegative().optional(),
  lines: z.array(billLine).min(1).max(1000),
});
export const statementUploadSchema = z.object({ fileName: z.string().min(1, '请选择规范化账单JSON文件') });
export type ReconcilePaymentValues = z.infer<typeof reconcilePaymentSchema>;
export type StatementPayload = z.infer<typeof statementPayloadSchema>;
