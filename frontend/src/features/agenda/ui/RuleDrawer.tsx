import { useState } from 'react';
import { useForm, useWatch } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { plan, regular, ruleSchema, weekday, type Rule } from '../model/rosterSchemas';
import { StaffPicker, type EditorProps } from './RosterEditor';
import { agendaApi } from '@/shared/api/modules/agendaApi';
import { Drawer } from '@/shared/ui/Drawer';
import { Input } from '@/shared/ui/Input';
import { Select } from '@/shared/ui/Select';
import { Field } from '@/shared/ui/Field';
import { Button } from '@/shared/ui/Button';
import { Card } from '@/shared/ui/Card';

/** 用本月可排日和当前班表生成逐日预览，仅提交空白日期。 */
export function RuleDrawer({ data, dates, person, store, saved, close }: EditorProps) {
  const [error, setError] = useState('');
  const {
    control,
    register,
    setValue,
    handleSubmit,
    formState: { isSubmitting, errors },
  } = useForm<Rule>({
    resolver: zodResolver(ruleSchema),
    defaultValues: {
      staff: person ? [person] : [],
      mode: 'weekly',
      off: [1],
      anchor: dates[0],
      work: '5',
      rest: '1',
      early: regular(),
      late: { startAt: '12:00', endAt: '21:00' },
      stagger: true,
    },
  });
  const rule = useWatch({ control });
  const staff = rule.staff ?? [],
    off = rule.off ?? [];
  const parsed = ruleSchema.safeParse(rule);
  const { days, skipped } = parsed.success
    ? plan(data, dates, parsed.data)
    : { days: [], skipped: 0 };
  const rest = days.filter((d) => d.kind === 'REST').length;
  const names = new Map(data.staff.map((s) => [s.id, s.name]));
  const slots = rule.mode === 'rotate' ? (['early', 'late'] as const) : (['early'] as const);
  return (
    <Drawer
      open
      title={'规则排班 · ' + dates[0].slice(0, 7)}
      width="580px"
      onClose={() => {
        if (!isSubmitting) close();
      }}
    >
      <form
        className="space-y-4"
        onSubmit={handleSubmit(async (v) => {
          const rows = plan(data, dates, v).days;
          if (!rows.length) return;
          try {
            await agendaApi.roster(store, rows);
            saved(rows.length);
          } catch (e) {
            setError(e instanceof Error ? e.message : '保存失败');
          }
        })}
      >
        <Field label="排班规则">
          <Select
            {...register('mode', {
              onChange: () => {
                setValue('off', [1]);
                setValue('anchor', dates[0]);
                setValue('late', { startAt: '12:00', endAt: '21:00' });
              },
            })}
          >
            <option value="weekly">每周固定休息</option>
            <option value="cycle">做几休几</option>
            <option value="rotate">早晚班每 7 天轮换</option>
          </Select>
        </Field>
        {rule.mode !== 'cycle' ? (
          <fieldset className="space-y-2">
            <legend className="text-sm font-medium">每周休息日 · 可多选</legend>
            <div className="flex flex-wrap gap-1">
              {'一二三四五六日'.split('').map((w, i) => (
                <Button
                  key={w}
                  size="sm"
                  variant={off.includes(i) ? 'primary' : 'secondary'}
                  aria-pressed={off.includes(i)}
                  onClick={() =>
                    setValue('off', off.includes(i) ? off.filter((n) => n !== i) : [...off, i], {
                      shouldValidate: true,
                    })
                  }
                >
                  周{w}
                </Button>
              ))}
            </div>
            {errors.off && <p className="text-xs text-rose-600">{errors.off.message}</p>}
          </fieldset>
        ) : (
          <div className="grid grid-cols-2 gap-2">
            {(['work', 'rest'] as const).map((k) => (
              <Field key={k} label={k === 'work' ? '连续工作' : '连续休息'}>
                <Select {...register(k)}>
                  {Array.from({ length: k === 'work' ? 14 : 7 }, (_, i) => (
                    <option key={i} value={i + 1}>
                      {i + 1} 天
                    </option>
                  ))}
                </Select>
              </Field>
            ))}
          </div>
        )}
        {rule.mode !== 'weekly' && (
          <Field
            label="周期第一天"
            error={errors.anchor?.message}
            hint="可以选上月日期延续周期。只生成起始日起本月尚未过去的日期。"
          >
            <Input type="date" max={dates[dates.length - 1]} {...register('anchor')} />
          </Field>
        )}
        {slots.map((k) => (
          <div key={k} className="grid grid-cols-2 gap-3">
            {(['startAt', 'endAt'] as const).map((t) => (
              <Field
                key={t}
                label={
                  (rule.mode === 'rotate' ? (k === 'early' ? '早班 · ' : '晚班 · ') : '') +
                  (t === 'startAt' ? '上班' : '下班')
                }
                error={errors[k]?.[t]?.message}
              >
                <Input invalid={!!errors[k]?.[t]} type="time" {...register(`${k}.${t}`)} />
              </Field>
            ))}
          </div>
        ))}
        <StaffPicker
          staff={data.staff}
          selected={staff}
          error={errors.staff?.message}
          change={(ids) => setValue('staff', ids, { shouldValidate: true })}
        />
        {rule.mode !== 'weekly' && staff.length > 1 && (
          <label className="flex items-center gap-2 text-sm">
            <input type="checkbox" {...register('stagger')} />
            {rule.mode === 'rotate'
              ? '按选择顺序交替从早班、晚班开始'
              : '按选择顺序每人将周期提前一天'}
          </label>
        )}
        <Card title="生成预览">
          <p className="mb-2 text-sm">
            值班 {days.length - rest} 人次 · 休息 {rest} 人次 · 保留已有安排 {skipped} 人次
          </p>
          <div className="max-h-44 space-y-2 overflow-auto text-xs">
            {dates.map((date) => {
              const list = days.filter((d) => d.workDay === date);
              if (!list.length) return null;
              return (
                <div key={date} className="flex gap-2">
                  <strong className="shrink-0">
                    {date.slice(5)} 周{'一二三四五六日'[weekday(date)]}
                  </strong>
                  <span>
                    {list
                      .map(
                        (x) =>
                          names.get(x.staffId) +
                          ' ' +
                          (x.kind === 'REST'
                            ? '休息'
                            : x.periods[0].startAt + '–' + x.periods[0].endAt),
                      )
                      .join('、')}
                  </span>
                </div>
              );
            })}
            {!days.length && (
              <p>
                {!staff.length
                  ? '选择员工后预览班表'
                  : !parsed.success
                    ? '请检查规则与时间'
                    : '暂无可生成日期'}
              </p>
            )}
          </div>
        </Card>
        <p className="text-xs text-zinc-500">
          只补本月空白日期，已排班、休息和请假均保留。生成后可逐日调整。
        </p>
        {error && (
          <p role="alert" className="text-sm text-rose-600">
            {error}
          </p>
        )}
        <Button loading={isSubmitting} type="submit" disabled={parsed.success && !days.length}>
          确认生成班表
        </Button>
      </form>
    </Drawer>
  );
}
