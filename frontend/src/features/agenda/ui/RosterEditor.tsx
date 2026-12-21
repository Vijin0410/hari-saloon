import { useState } from 'react';
import { useFieldArray, useForm, useWatch } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { agendaApi } from '@/shared/api/modules/agendaApi';
import {
  rosterSchema,
  previous,
  kinds,
  regular,
  type Roster,
  type Kind,
  type Staff,
} from '../model/rosterSchemas';
import { Drawer } from '@/shared/ui/Drawer';
import { Button } from '@/shared/ui/Button';
import { Input } from '@/shared/ui/Input';
import { Field } from '@/shared/ui/Field';
import { Card } from '@/shared/ui/Card';
import { Select } from '@/shared/ui/Select';

export interface EditorProps {
  data: Roster;
  dates: string[];
  person: string;
  can: boolean;
  store: string;
  saved: (count: number) => void;
  close: () => void;
}
/** 多选员工，提交前按日期校验旧班次，避免覆盖其他人的更新。 */
export function StaffPicker({
  staff,
  selected,
  change,
  error,
}: {
  staff: Staff[];
  selected: string[];
  change: (ids: string[]) => void;
  error?: string;
}) {
  return (
    <fieldset className="space-y-2">
      <legend className="mb-1 text-sm font-medium">选择员工 · 已选 {selected.length} 人</legend>
      <div className="flex flex-wrap gap-2">
        {staff.map((s) => (
          <Button
            aria-pressed={selected.includes(s.id)}
            key={s.id}
            size="sm"
            variant={selected.includes(s.id) ? 'primary' : 'secondary'}
            onClick={() =>
              change(
                selected.includes(s.id) ? selected.filter((x) => x !== s.id) : [...selected, s.id],
              )
            }
          >
            {s.name}
          </Button>
        ))}
      </div>
      {error && (
        <p role="alert" className="text-xs text-rose-600">
          {error}
        </p>
      )}
    </fieldset>
  );
}
function defaults(data: Roster, dates: string[], person: string) {
  const old = dates.length === 1 ? previous(data.entries, person, dates[0]) : [];
  return {
    staff: person ? [person] : [],
    kind: (old[0]?.kind ?? 'SHIFT') as Kind,
    periods:
      old[0]?.kind === 'SHIFT'
        ? old.map(({ startAt, endAt }) => ({ startAt, endAt }))
        : [regular()],
  };
}
export function RosterEditor({ data, dates, person, can, store, saved, close }: EditorProps) {
  const [error, setError] = useState('');
  const [replace, allow] = useState(false);
  const {
    register,
    control,
    handleSubmit,
    reset,
    setValue,
    formState: { errors, isSubmitting },
  } = useForm({
    resolver: zodResolver(rosterSchema),
    defaultValues: defaults(data, dates, person),
  });
  const { fields, remove, append } = useFieldArray({ control, name: 'periods' });
  const staff = useWatch({ control, name: 'staff' }),
    kind = useWatch({ control, name: 'kind' });
  const target = staff.flatMap((staffId) =>
    dates.map((workDay) => ({
      workDay,
      staffId,
      previous: previous(data.entries, staffId, workDay).map((e) => e.id),
    })),
  );
  const existing = target.filter((x) => x.previous.length > 0).length;
  const multiple = target.length > 1;
  const shown = data.entries.filter(
    (r) => dates.includes(r.workDay) && (!person || person === r.staffId),
  );
  const count = target.length - (multiple && !replace ? existing : 0);
  return (
    <Drawer
      open
      onClose={() => {
        if (!isSubmitting) close();
      }}
      title={dates.length === 1 ? dates[0] + ' · 员工排班' : '批量排班 · ' + dates.length + ' 天'}
      width="530px"
    >
      <div className="space-y-4">
        {dates.length > 1 && (
          <p className="text-sm">
            已选日期 ·{' '}
            {[...dates]
              .sort()
              .map((x) => x.slice(5))
              .join('、')}
          </p>
        )}
        {dates.length === 1 && (
          <Card title="当日班表">
            {!shown.length ? (
              <p className="text-sm text-zinc-500">暂无排班</p>
            ) : (
              shown.map((e) => (
                <div
                  key={e.id}
                  className="flex flex-wrap items-center justify-between gap-2 py-1 text-sm"
                >
                  <span>{data.staff.find((s) => s.id === e.staffId)?.name ?? '离店员工'}</span>
                  <span>{e.kind === 'SHIFT' ? e.startAt + ' – ' + e.endAt : kinds[e.kind]}</span>
                  {can && data.staff.some((s) => s.id === e.staffId) && (
                    <Button
                      variant="secondary"
                      size="sm"
                      onClick={() => reset(defaults(data, dates, e.staffId))}
                    >
                      编辑
                    </Button>
                  )}
                </div>
              ))
            )}
          </Card>
        )}
        {can && (
          <form
            className="space-y-4"
            onSubmit={handleSubmit(async (v) => {
              const days = target
                .filter((x) => !multiple || replace || !x.previous.length)
                .map((x) => ({ ...x, kind: v.kind, periods: v.kind === 'SHIFT' ? v.periods : [] }));
              if (!days.length) return;
              try {
                await agendaApi.roster(store, days);
                saved(days.length);
              } catch (e) {
                setError(e instanceof Error ? e.message : '保存失败');
              }
            })}
          >
            <StaffPicker
              staff={data.staff}
              selected={staff}
              error={errors.staff?.message}
              change={(ids) => {
                allow(false);
                setError('');
                if (ids.length === 1 && dates.length === 1) reset(defaults(data, dates, ids[0]));
                else setValue('staff', ids, { shouldValidate: true });
              }}
            />
            <Field label="值班状态" error={errors.kind?.message}>
              <Select {...register('kind', { onChange: () => allow(false) })}>
                {Object.entries(kinds).map(([k, v]) => (
                  <option key={k} value={k}>
                    {v}
                  </option>
                ))}
              </Select>
            </Field>
            {kind === 'SHIFT' && (
              <Card
                title="工作时间"
                extra={
                  <Button
                    size="sm"
                    variant="secondary"
                    disabled={fields.length >= 12}
                    onClick={() => append({ startAt: '18:00', endAt: '21:00' })}
                  >
                    增加时段
                  </Button>
                }
              >
                {fields.map((item, index) => (
                  <div key={item.id} className="mb-2 flex flex-wrap items-end gap-2">
                    <Field
                      className="min-w-28 flex-1"
                      label="上班"
                      error={errors.periods?.[index]?.startAt?.message}
                    >
                      <Input
                        type="time"
                        invalid={!!errors.periods?.[index]?.startAt}
                        {...register(`periods.${index}.startAt`)}
                      />
                    </Field>
                    <Field
                      className="min-w-28 flex-1"
                      label="下班"
                      error={errors.periods?.[index]?.endAt?.message}
                    >
                      <Input
                        type="time"
                        invalid={!!errors.periods?.[index]?.endAt}
                        {...register(`periods.${index}.endAt`)}
                      />
                    </Field>
                    {fields.length > 1 && (
                      <Button variant="danger" size="sm" onClick={() => remove(index)}>
                        移除
                      </Button>
                    )}
                  </div>
                ))}
              </Card>
            )}
            {multiple && existing > 0 && (
              <label className="flex items-center gap-2 text-sm">
                <input
                  type="checkbox"
                  checked={replace}
                  onChange={(e) => allow(e.target.checked)}
                />
                覆盖已有的 {existing} 份班表（含休息、请假）
              </label>
            )}
            <p className="text-sm text-zinc-500">
              将{kind === 'CLEAR' ? '清空' : '保存'} {count}{' '}
              份员工日班表。与预约或接待冲突时整批不保存。
            </p>
            {error && (
              <p role="alert" className="text-sm text-rose-600">
                {error}
              </p>
            )}
            <Button
              type="submit"
              variant={kind === 'CLEAR' ? 'danger' : 'primary'}
              disabled={!count}
              loading={isSubmitting}
            >
              {kind === 'CLEAR' ? '确认清空' : '保存排班'}
            </Button>
          </form>
        )}
      </div>
    </Drawer>
  );
}
