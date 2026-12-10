import { z } from 'zod';
import { CARD_TEMPLATE_KEYS } from './memberCardTemplates';

const statusSchema = z.union([z.literal(0), z.literal(1)]);

/** 金额/比率（可空）：允许 0.9 / 1.5 / 0.1 等，最多两位小数 */
const rateOptional = z
  .union([z.literal(''), z.string().trim().regex(/^\d{1,9}(\.\d{0,2})?$/, '请输入有效数字')])
  .optional();

function discountOptional(label: string) {
  return z.string().trim().optional()
    .refine((value) => !value || Number(value) >= 0, `${label}不能为负数`)
    .refine((value) => !value || Number(value) <= 1, `${label}不能超过1`)
    .refine((value) => !value || /^\d(\.\d{1,2})?$/.test(value), `${label}最多两位小数`);
}

/** 整数（必填） */
const intRequired = z
  .string()
  .trim()
  .min(1, '不能为空')
  .regex(/^\d{1,9}$/, '请输入正整数');

/** 整数（可空） */
const intOptional = z
  .union([z.literal(''), z.string().trim().regex(/^\d{1,9}$/, '请输入正整数')])
  .optional();

/**
 * 会员等级表单 schema。数字字段用 string 承载中间态，提交时转 number。
 */
export const memberLevelFormSchema = z.object({
  cardTemplate: z.enum(CARD_TEMPLATE_KEYS, { error: '卡面模板不正确' }),
  levelType: z.enum(['REGULAR', 'ACTIVITY'], { error: '等级类型不正确' }),
  name: z.string().trim().min(1, '等级名称不能为空'),
  levelNo: intRequired,
  cardImage: z.string().trim().max(255, '卡面贴图对象键不能超过255个字符').nullable().optional(),
  serviceDiscount: discountOptional('服务折扣'),
  goodsDiscount: discountOptional('商品折扣'),
  pointRate: rateOptional,
  rechargeGiftRate: rateOptional,
  upgradeThreshold: rateOptional,
  rights: z.string().trim().optional(),
  sort: intOptional,
  status: statusSchema,
  remark: z.string().trim().optional(),
});

export type MemberLevelFormValues = z.infer<typeof memberLevelFormSchema>;

/**
 * 会员标签表单 schema。
 */
export const memberTagFormSchema = z.object({
  name: z.string().trim().min(1, '标签名称不能为空'),
  color: z.string().trim().optional(),
  sort: intOptional,
  status: statusSchema,
  remark: z.string().trim().optional(),
});

export type MemberTagFormValues = z.infer<typeof memberTagFormSchema>;

/**
 * 会员表单 schema。手机号可空但格式校验，所属门店必填。
 */
export const memberFormSchema = z.object({
  name: z.string().trim().min(1, '会员姓名不能为空').max(64, '会员姓名不能超过64个字符'),
  phone: z
    .union([
      z.literal(''),
      z
        .string()
        .trim()
        .regex(/^1[3-9]\d{9}$/, '手机号格式不正确'),
    ])
    .optional(),
  gender: z.union([z.literal(0), z.literal(1), z.literal(2)]),
  birthday: z
    .string()
    .trim()
    .optional()
    .refine(
      (v) =>
        !v ||
        (/^\d{4}-\d{2}-\d{2}$/.test(v) &&
          v < new Date().toLocaleDateString('sv-SE', { timeZone: 'Asia/Shanghai' })),
      '生日必须早于今天',
    ),
  levelId: z.string().trim().optional(),
  source: z.string().trim().max(32, '来源不能超过32个字符').optional(),
  storeId: z.string().trim().min(1, '请选择所属门店'),
  status: z.union([z.literal(0), z.literal(1)]),
  remark: z.string().trim().max(255, '备注不能超过255个字符').optional(),
});

export type MemberFormValues = z.infer<typeof memberFormSchema>;
