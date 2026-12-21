import { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { costApi } from '@/shared/api/modules/costApi';
import { formatCurrency as money } from '@/shared/lib/format';
import { Button } from '@/shared/ui/Button';
import { Card } from '@/shared/ui/Card';
import { Badge } from '@/shared/ui/Badge';
import { Drawer } from '@/shared/ui/Drawer';
import { Field } from '@/shared/ui/Field';
import { Select } from '@/shared/ui/Select';
import { Input } from '@/shared/ui/Input';
import { PageLoading } from '@/shared/ui/PageLoading';
import { ConfirmDialog } from '@/shared/ui/ConfirmDialog';
import {
  profileSchema,
  type ProfileValues,
  type SalaryProfile,
  type Cost,
} from '../model/costSchemas';

export function SalaryProfileDrawer({
  store,
  period,
  row,
  manage,
  close,
}: {
  store: string;
  period: string;
  row: Cost;
  manage: boolean;
  close: () => void;
}) {
  const [profiles, setProfiles] = useState<SalaryProfile[]>();
  const [error, setError] = useState('');
  const [target, setTarget] = useState<SalaryProfile>();
  const [busy, setBusy] = useState(false);
  const [version, refresh] = useState(0);
  const {
    register,
    handleSubmit,
    watch,
    reset,
    formState: { errors, isSubmitting },
  } = useForm<ProfileValues>({
    resolver: zodResolver(profileSchema),
    defaultValues: {
      effectiveMonth: period,
      mode: 'MONTHLY',
      rate: '',
      guarantee: '0',
      reason: '',
    },
  });
  const staffId = String(row.staffId);
  useEffect(() => {
    let active = true;
    costApi
      .profiles(store, staffId)
      .then((data) => {
        if (active) setProfiles(data);
      })
      .catch((e) => {
        if (active) setError(e.message);
      });
    return () => {
      active = false;
    };
  }, [store, staffId, version]);
  function reload() {
    setError('');
    setProfiles(undefined);
    refresh((n) => n + 1);
  }
  const current = profiles?.find((p) => !p.voidAt && p.effectiveMonth <= period);
  return (
    <Drawer
      open
      title={row.staffName + ' · 薪酬档'}
      description={period + ' 登记工资时采用生效月份最近的有效档案'}
      onClose={() => {
        if (!isSubmitting && !busy) close();
      }}
    >
      <div className="space-y-4">
        {error && (
          <p role="alert" className="text-sm text-rose-600">
            {error}{' '}
            <Button size="sm" variant="secondary" onClick={reload}>
              刷新
            </Button>
          </p>
        )}
        {!profiles && !error && <PageLoading />}
        {manage && profiles && (
          <Card title="新增薪酬档">
            <form
              className="space-y-3"
              onSubmit={handleSubmit(async (v) => {
                try {
                  await costApi.createProfile(store, staffId, v);
                  reset();
                  reload();
                } catch (e) {
                  setError(e instanceof Error ? e.message : '建档失败');
                }
              })}
            >
              <div className="grid grid-cols-2 gap-3">
                <Field label="生效月份" required error={errors.effectiveMonth?.message}>
                  <Input
                    type="month"
                    invalid={!!errors.effectiveMonth}
                    {...register('effectiveMonth')}
                  />
                </Field>
                <Field label="计薪方式" error={errors.mode?.message}>
                  <Select invalid={!!errors.mode} {...register('mode')}>
                    <option value="MONTHLY">月薪</option>
                    <option value="HOURLY">时薪</option>
                  </Select>
                </Field>
                {(['rate', 'guarantee'] as const).map((k) => (
                  <Field
                    key={k}
                    label={
                      k === 'guarantee'
                        ? '月度保底'
                        : watch('mode') === 'MONTHLY'
                          ? '月度底薪'
                          : '每小时工资'
                    }
                    required
                    error={errors[k]?.message}
                  >
                    <Input
                      type="text"
                      inputMode="decimal"
                      invalid={!!errors[k]}
                      {...register(k)}
                      onInput={(e) => {
                        e.currentTarget.value = e.currentTarget.value.replace(/[^0-9.]/g, '');
                      }}
                    />
                  </Field>
                ))}
              </div>
              <Field label="定薪依据" required error={errors.reason?.message}>
                <Input maxLength={180} invalid={!!errors.reason} {...register('reason')} />
              </Field>
              <Button type="submit" loading={isSubmitting}>
                保存薪酬档
              </Button>
            </form>
          </Card>
        )}
        {profiles && (
          <Card title="历次定薪">
            {!profiles.length && <p className="text-sm text-zinc-500">暂无记录</p>}
            {profiles.map((p) => (
              <div
                key={p.id}
                className="space-y-2 border-b border-salon-line py-3 text-sm last:border-b-0 dark:border-zinc-800"
              >
                <div className="flex flex-wrap items-center gap-2">
                  <strong>{p.effectiveMonth} 起</strong>
                  <Badge tone={p.voidAt ? 'neutral' : current?.id === p.id ? 'success' : 'info'}>
                    {p.voidAt
                      ? '已停用'
                      : current?.id === p.id
                        ? '本月适用'
                        : p.effectiveMonth > period
                          ? '后续生效'
                          : '历史档'}
                  </Badge>
                  {row.profileId === p.id && <Badge tone="info">本单采用</Badge>}
                  {manage && !p.voidAt && (
                    <Button
                      className="ml-auto"
                      size="sm"
                      variant="danger"
                      disabled={isSubmitting}
                      onClick={() => setTarget(p)}
                    >
                      停用
                    </Button>
                  )}
                </div>
                <div>
                  {p.mode === 'MONTHLY' ? '月薪' : '时薪'} {money(p.rate)} · 保底{' '}
                  {money(p.guarantee)}
                </div>
                <p className="break-words text-zinc-500">{p.reason}</p>
              </div>
            ))}
          </Card>
        )}
      </div>
      <ConfirmDialog
        open={!!target}
        title="停用薪酬档"
        description={
          target?.effectiveMonth +
          ' 档停用后，登记时将选用上一个有效档或手工登记。已登记工资保留原档。'
        }
        danger
        loading={busy}
        confirmLabel="确认停用"
        onCancel={() => {
          if (!busy) setTarget(undefined);
        }}
        onConfirm={async () => {
          if (!target) return;
          setBusy(true);
          try {
            await costApi.voidProfile(store, staffId, target.id);
            reload();
          } catch (e) {
            setError(e instanceof Error ? e.message : '停用失败');
          } finally {
            setTarget(undefined);
            setBusy(false);
          }
        }}
      />
    </Drawer>
  );
}
