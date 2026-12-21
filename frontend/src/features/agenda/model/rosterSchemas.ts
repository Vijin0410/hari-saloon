import { z } from 'zod';
export interface Staff {
  id: string;
  name: string;
}
export const kinds = { SHIFT: '值班', REST: '休息', LEAVE: '请假', CLEAR: '清空' } as const;
export type Kind = keyof typeof kinds;
export interface Period {
  startAt: string;
  endAt: string;
}
export interface Shift extends Period {
  id: string;
  staffId: string;
  workDay: string;
  kind: Exclude<Kind, 'CLEAR'>;
}
export interface Roster {
  today: string;
  staff: Staff[];
  entries: Shift[];
}
export interface Change {
  staffId: string;
  workDay: string;
  kind: Kind;
  periods: Period[];
  previous: string[];
}
const time = z.string().regex(/^([01]\d|2[0-3]):[0-5]\d$/, '请选择时间');
export const period = z
  .object({ startAt: time, endAt: time })
  .refine((p) => p.endAt > p.startAt, { path: ['endAt'], message: '结束时间须晚于开始时间' });
export const team = z
  .array(z.string().regex(/^[1-9]\d*$/))
  .min(1, '请选择员工')
  .max(100, '一次最多选择100人');
export const rosterSchema = z
  .object({
    staff: team,
    kind: z.enum(['SHIFT', 'REST', 'LEAVE', 'CLEAR']),
    periods: z.array(period).max(12, '每天最多12段'),
  })
  .superRefine((v, ctx) => {
    if (v.kind !== 'SHIFT') return;
    if (!v.periods.length)
      ctx.addIssue({ code: 'custom', path: ['periods'], message: '请添加工作时段' });
    v.periods.forEach((p, i) => {
      if (i && p.startAt < v.periods[i - 1].endAt)
        ctx.addIssue({
          code: 'custom',
          path: ['periods', i, 'startAt'],
          message: '请按先后顺序填写，时段不能重叠',
        });
    });
  });
export const regular = () => ({ startAt: '09:00', endAt: '18:00' });
export function previous(entries: Shift[], staffId: string, workDay: string) {
  return entries.filter((e) => e.staffId === staffId && e.workDay === workDay);
}
export function range(month: string) {
  const [year, m] = month.split('-').map(Number);
  return Array.from(
    { length: new Date(Date.UTC(year, m, 0)).getUTCDate() },
    (_, i) => month + '-' + String(i + 1).padStart(2, '0'),
  );
}
export const weekday = (date: string) => (new Date(date + 'T00:00:00Z').getUTCDay() + 6) % 7;
export function slide(month: string, delta: number) {
  const [year, m] = month.split('-').map(Number);
  return new Date(Date.UTC(year, m - 1 + delta, 1)).toISOString().slice(0, 7);
}

export const ruleSchema = z.object({
  staff: team,
  mode: z.enum(['weekly', 'cycle', 'rotate']),
  off: z.array(z.number().int().min(0).max(6)).max(6, '至少保留一个工作日'),
  anchor: z.iso.date('请选择周期起始日'),
  work: z.string().regex(/^([1-9]|1[0-4])$/, '请选择工作天数'),
  rest: z.string().regex(/^[1-7]$/, '请选择休息天数'),
  early: period,
  late: period,
  stagger: z.boolean(),
});
export type Rule = z.infer<typeof ruleSchema>;
export function plan(data: Roster, dates: string[], rule: Rule) {
  const blocked = new Set(data.entries.map((e) => e.staffId + '-' + e.workDay));
  const days: Change[] = [];
  let skipped = 0;
  const work = Number(rule.work),
    cycle = work + Number(rule.rest);
  for (const workDay of dates) {
    if (workDay < data.today) continue;
    const delta = Math.floor((Date.parse(workDay) - Date.parse(rule.anchor)) / 86400000);
    if (rule.mode !== 'weekly' && (!Number.isFinite(delta) || delta < 0)) continue;
    rule.staff.forEach((staffId, index) => {
      if (blocked.has(staffId + '-' + workDay)) {
        skipped++;
        return;
      }
      const offset = rule.stagger ? index : 0;
      const rest =
        rule.mode === 'cycle'
          ? (delta + offset) % cycle >= work
          : rule.off.includes(weekday(workDay));
      const late = rule.mode === 'rotate' && (Math.floor(delta / 7) + offset) % 2 === 1;
      days.push({
        staffId,
        workDay,
        kind: rest ? 'REST' : 'SHIFT',
        periods: rest ? [] : [late ? rule.late : rule.early],
        previous: [],
      });
    });
  }
  return { days, skipped };
}
