import { useEffect, useState } from 'react';
import { zodResolver } from '@hookform/resolvers/zod';
import { useForm } from 'react-hook-form';
import type { CommissionRecord } from '../model/commissionTypes';
import { commissionResolveSchema, type CommissionResolveValues } from '../model/commissionSchemas';
import type { OrderStaffOption } from '@/features/order/model/orderTypes';
import { commissionApi } from '@/shared/api/modules/commissionApi';
import { orderApi } from '@/shared/api/modules/orderApi';
import { Button } from '@/shared/ui/Button';
import { Card } from '@/shared/ui/Card';
import { Field } from '@/shared/ui/Field';
import { Input } from '@/shared/ui/Input';
import { Select } from '@/shared/ui/Select';
import { Textarea } from '@/shared/ui/Textarea';

export function CommissionResolution({ row, saved }: { row: CommissionRecord; saved: () => void }) {
  const [options, setOptions] = useState<OrderStaffOption[]>();
  const [error, setError] = useState('');
  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<CommissionResolveValues>({
    resolver: zodResolver(commissionResolveSchema),
    defaultValues: {
      staffId: String(row.staffId ?? ''),
      amount: String(row.commissionAmount ?? ''),
      reason: '',
    },
  });
  useEffect(() => {
    if (row.staffId) return;
    let live = true;
    orderApi
      .staffOptions(row.storeId)
      .then((list) => {
        if (live) setOptions(list);
      })
      .catch((e) => {
        if (live) setError(e.message);
      });
    return () => {
      live = false;
    };
  }, [row.staffId, row.storeId]);
  return (
    <Card title="人工核定">
      <form
        className="space-y-3"
        onSubmit={handleSubmit(async (values) => {
          try {
            await commissionApi.resolve(row.id, values);
            saved();
          } catch (e) {
            setError(e instanceof Error ? e.message : '核定失败');
          }
        })}
      >
        <p className="text-xs text-zinc-500">
          请按原工单核定本条份额。保存后进入待确认，后续退款按原政策回冲，缺规则时按退款比例回冲。
        </p>
        {!row.staffId && (
          <Field label="归属员工" required error={errors.staffId?.message}>
            <Select invalid={!!errors.staffId} {...register('staffId')}>
              <option value="">
                {error
                  ? '请重试'
                  : !options
                    ? '加载中'
                    : options.length
                      ? '请选择员工'
                      : '暂无可用员工'}
              </option>
              {options?.map((s) => (
                <option key={s.id} value={s.id}>
                  {s.name}
                </option>
              ))}
            </Select>
          </Field>
        )}
        <Field label="本条提成金额" required error={errors.amount?.message}>
          <Input
            type="text"
            inputMode="decimal"
            readOnly={row.commissionAmount != null}
            invalid={!!errors.amount}
            {...register('amount')}
            onInput={(e) => {
              e.currentTarget.value = e.currentTarget.value.replace(/[^0-9.]/g, '');
            }}
          />
        </Field>
        <Field label="核定依据" required error={errors.reason?.message}>
          <Textarea invalid={!!errors.reason} maxLength={180} {...register('reason')} />
        </Field>
        {error && (
          <p role="alert" className="text-sm text-rose-600">
            {error}
          </p>
        )}
        <Button type="submit" loading={isSubmitting} disabled={!row.staffId && !options?.length}>
          核定并提交确认
        </Button>
      </form>
    </Card>
  );
}
