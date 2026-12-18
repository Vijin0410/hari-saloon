import { z } from 'zod';

export const prepareSchema = z.object({
  code: z
    .string()
    .trim()
    .regex(/^[0-9]{6,32}$/, '请输入6至32位数字券码'),
});
export const cancelSchema = z.object({
  reason: z.string().trim().min(1, '请填写撤销原因').max(200, '撤销原因不超过200字'),
});
export interface Ticket {
  id: string;
  title: string;
  certificateId: string;
  verifyId?: string;
  status: string;
  demo: boolean;
  verifiedAt?: string;
  cancelledAt?: string;
  cancelReason?: string;
}
