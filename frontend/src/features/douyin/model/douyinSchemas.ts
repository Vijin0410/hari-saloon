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
  giftAmount?: number;
  memberId?: string;
  planId?: string;
  items?: Line[];
  expectedAmount?: number;
  orderNo?: string;
  settledAt?: string;
  settledGross?: number;
  settledFee?: number;
  settledNet?: number;
  settlementVersion?: number;
  statementRef?: string;
  receivedDate?: string;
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
    memberId: z
      .string()
      .regex(/^[1-9]\d*$/, '请选择充值会员')
      .optional(),
    assistantId: z.string().regex(/^([1-9]\d*)?$/, '请选择助理'),
  })
  .refine((v) => !v.assistantId || v.staffId !== v.assistantId, {
    path: ['assistantId'],
    message: '服务人员和助理不能为同一人',
  });
export type Staff = z.infer<typeof verifySchema>;
export type Plan = z.infer<typeof planSchema>;

const amount = z.string().regex(/^\d{1,9}(\.\d{1,2})?$/, '请填写非负金额，最多两位小数');
export const settlementSchema = z
  .object({
    version: z.number().int().min(0).optional(),
    reason: z.string().trim().max(200).optional(),
    statementRef: z
      .string()
      .trim()
      .regex(/^[A-Za-z0-9_./:-]{1,80}$/, '请填写有效账单明细编号'),
    receivedDate: z.iso.date('请选择到账日期'),
    settledGross: amount.refine((v) => Number(v) > 0, '费前分账须大于零'),
    settledFee: amount,
    settledNet: amount,
  })
  .refine(
    (v) =>
      Math.round(Number(v.settledGross) * 100) - Math.round(Number(v.settledFee) * 100) ===
      Math.round(Number(v.settledNet) * 100),
    { message: '费前分账减手续费必须等于实际到账', path: ['settledNet'] },
  );
export const syncSchema = z.object({ billDate: z.iso.date('请选择核销日期') });
export interface SyncResult {
  message: string;
  more: boolean;
  records?: {
    ledgerId?: string;
    orderNo?: string;
    platformOrder?: string;
    comparison: string;
    paid?: number;
    buyerPaid?: number;
    giftAmount?: number;
    memberId?: string;
  }[];
}
export type Settlement = z.infer<typeof settlementSchema>;

const creditMoney = z.string().regex(/^\d{1,8}(\.\d{1,2})?$/, '请输入正确金额');
export const creditSchema = z.object({
  principal: creditMoney.refine((n) => Number(n) > 0, '本金须大于零'),
  gift: creditMoney,
});
export const memberSearch = z.object({
  phone: z.string().regex(/^1[3-9]\d{9}$/, '手机号格式不正确'),
});
