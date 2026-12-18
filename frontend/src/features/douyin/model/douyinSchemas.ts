import { z } from 'zod';

export const prepareSchema = z.object({
  code: z
    .string()
    .trim()
    .regex(
      /^(?:[0-9]{6,32}|https:\/\/v\.douyin\.com\/[a-zA-Z0-9_-]+\/?)$/,
      '请输入6至32位数字券码或扫描抖音团购码',
    ),
});
export const cancelSchema = z.object({
  reason: z.string().trim().min(1, '请填写撤销原因').max(200, '撤销原因不超过200字'),
});
export interface Ticket {
  id: string;
  title: string;
  certificateId: string;
  productId?: string;
  skuId?: string;
  platformOrder?: string;
  buyerPaid?: number;
  planId?: string;
  items?: Line[];
  expectedAmount?: number;
  orderNo?: string;
  verifyId?: string;
  status: string;
  demo: boolean;
  verifiedAt?: string;
  cancelledAt?: string;
  cancelReason?: string;
}

export interface Line {
  serviceId: string;
  name: string;
  standardPrice: number;
  amount: number;
  commissionable: number;
}
export const planSchema = z.object({
  items: z
    .array(
      z.object({
        serviceId: z.string().regex(/^[1-9]\d*$/, '请选择服务项目'),
        amount: z
          .string()
          .regex(/^\d{1,8}(\.\d{1,2})?$/, '请填写金额，最多两位小数')
          .refine((v) => Number(v) > 0, '金额须大于零'),
      }),
    )
    .min(1)
    .max(10),
});
export const verifySchema = z
  .object({
    staffId: z.string().regex(/^[1-9]\d*$/, '请选择服务人员'),
    assistantId: z.string().regex(/^([1-9]\d*)?$/, '请选择助理'),
  })
  .refine((v) => !v.assistantId || v.staffId !== v.assistantId, {
    path: ['assistantId'],
    message: '服务人员和助理不能为同一人',
  });
export type Staff = z.infer<typeof verifySchema>;
export type Plan = z.infer<typeof planSchema>;
