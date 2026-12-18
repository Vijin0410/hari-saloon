import { z } from 'zod';

export const rangeSchema = z
  .object({
    startDate: z.iso.date('请选择开始日期'),
    endDate: z.iso.date('请选择结束日期'),
  })
  .refine(
    ({ startDate, endDate }) => {
      const days = (Date.parse(endDate) - Date.parse(startDate)) / 86400000;
      return days >= 0 && days <= 365;
    },
    { path: ['endDate'], message: '日期范围须为1至366天' },
  );
export type WorkRange = z.infer<typeof rangeSchema>;

export function workRange(label: string): WorkRange {
  const today = new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Shanghai' }).format(new Date());
  const ago = (days: number) =>
    new Date(Date.parse(today) - days * 86400000).toISOString().slice(0, 10);
  if (label === '昨天') return { startDate: ago(1), endDate: ago(1) };
  return {
    startDate: label === '本月' ? today.slice(0, 8) + '01' : label === '近7天' ? ago(6) : today,
    endDate: today,
  };
}
