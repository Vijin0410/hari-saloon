import { z } from 'zod';

/** 金额：最多两位小数 */
const AMOUNT_RE = /^\d{1,9}(\.\d{1,2})?$/;
const INT_RE = /^\d{1,9}$/;
function validIds(value: string): boolean {
  if (!value.trim()) return true;
  try {
    const parsed: unknown = JSON.parse(value);
    return Array.isArray(parsed) && parsed.every((id: unknown) => /^[1-9]\d{0,18}$/.test(String(id)));
  } catch { return false; }
}

export const rechargeActivityFormSchema = z.object({
  name: z.string().trim().min(1, '活动名称不能为空').max(64, '活动名称长度不能超过64'),
  thresholdAmount: z.string().trim().min(1, '充值门槛不能为空').regex(AMOUNT_RE, '充值门槛格式不正确（最多两位小数）'),
  giftAmount: z.string().trim().refine((v) => !v || AMOUNT_RE.test(v), '赠送金额格式不正确（最多两位小数）'),
  giftMode: z.enum(['FIXED', 'RATE']),
  giftRate: z.string().trim().refine((v) => !v || AMOUNT_RE.test(v), '赠送比例格式不正确'),
  giftCap: z.string().trim().refine((v) => !v || AMOUNT_RE.test(v), '赠送上限格式不正确'),
  freezeMode: z.enum(['NONE', 'DAYS', 'NEXT_MONTH', 'UNTIL_DATE']),
  freezeDays: z.string().trim().refine((v) => !v || INT_RE.test(v), '冻结天数须为整数'),
  unfreezeDate: z.string(),
  giftValidDays: z.string().trim().refine((v) => !v || INT_RE.test(v), '有效天数须为整数'),
  giftExpireDate: z.string(),
  principalUsableWhenFrozen: z.union([z.literal(0), z.literal(1)]),
  giftIndependentUse: z.union([z.literal(0), z.literal(1)]),
  nearExpiryPriority: z.union([z.literal(0), z.literal(1)]),
  minConsumeAmount: z.string().trim().refine((v) => !v || AMOUNT_RE.test(v), '最低消费格式不正确'),
  singleUseLimit: z.string().trim().refine((v) => !v || AMOUNT_RE.test(v), '单笔上限格式不正确'),
  periodUseLimit: z.string().trim().refine((v) => !v || AMOUNT_RE.test(v), '周期上限格式不正确'),
  periodDays: z.string().trim().refine((v) => !v || INT_RE.test(v), '周期天数须为整数'),
  allowMemberDiscount: z.union([z.literal(0), z.literal(1)]),
  allowPoints: z.union([z.literal(0), z.literal(1)]),
  allowOtherDiscount: z.union([z.literal(0), z.literal(1)]),
  allowedStoreIds: z.string().max(4096, '适用门店数量过多').refine(validIds, '适用门店必须为有效ID数组'),
  allowedItemTypes: z.string().max(64, '适用类型数量过多').refine(validIds, '适用类型必须为有效ID数组'),
  allowedItemIds: z.string().max(8192, '适用项目数量过多').refine(validIds, '适用项目必须为有效ID数组'),
  startTime: z.string(),
  endTime: z.string(),
  sort: z.string().trim().refine((v) => !v || INT_RE.test(v), '排序须为整数'),
  status: z.union([z.literal(0), z.literal(1)]),
  remark: z.string().trim().max(255, '备注长度不能超过255'),
}).superRefine((v, ctx) => {
  if (v.giftMode === 'FIXED' && !v.giftAmount) {
    ctx.addIssue({ code: 'custom', path: ['giftAmount'], message: '固定赠送金额不能为空' });
  }
  if (v.giftMode === 'RATE' && !v.giftRate) {
    ctx.addIssue({ code: 'custom', path: ['giftRate'], message: '按比例赠送比例不能为空' });
  }
  if (v.giftMode === 'RATE' && (Number(v.giftRate) <= 0 || Number(v.giftRate) > 100)) ctx.addIssue({ code: 'custom', path: ['giftRate'], message: '赠送比例须大于0且不超过100%' });
  if (v.freezeMode === 'DAYS' && (!v.freezeDays || Number(v.freezeDays) <= 0)) ctx.addIssue({ code: 'custom', path: ['freezeDays'], message: '冻结天数必须大于0' });
  if (v.freezeMode === 'UNTIL_DATE' && !v.unfreezeDate) ctx.addIssue({ code: 'custom', path: ['unfreezeDate'], message: '指定日期解冻时必须填写解冻日期' });
  if (v.giftValidDays && v.giftExpireDate) ctx.addIssue({ code: 'custom', path: ['giftExpireDate'], message: '赠送有效天数与固定失效日期只能选择一种' });
  if (Boolean(v.periodUseLimit) !== Boolean(v.periodDays)) ctx.addIssue({ code: 'custom', path: ['periodDays'], message: '周期使用上限和周期天数必须同时填写' });
});

export type RechargeActivityFormValues = z.infer<typeof rechargeActivityFormSchema>;
