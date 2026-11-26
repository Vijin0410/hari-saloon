import { z } from 'zod';

export const rechargeRefundSchema = z.object({
  refundType: z.enum(['REVERSAL', 'RETURN_CARD']),
  reason: z.string().trim().min(1, '退款原因不能为空').max(500, '退款原因最多500字'),
});

export const rechargeRefundEvidenceSchema = z.object({
  evidenceReference: z.string().trim().min(1, '退款凭证不能为空').max(500, '退款凭证最多500字'),
});

export type RechargeRefundValues = z.infer<typeof rechargeRefundSchema>;
export type RechargeRefundEvidenceValues = z.infer<typeof rechargeRefundEvidenceSchema>;
