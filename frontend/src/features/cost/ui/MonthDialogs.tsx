import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { Button } from '@/shared/ui/Button';
import { Input } from '@/shared/ui/Input';
import { Field } from '@/shared/ui/Field';
import { Modal } from '@/shared/ui/Modal';
import { Textarea } from '@/shared/ui/Textarea';
import { costApi } from '@/shared/api/modules/costApi';
import { formatCurrency as money } from '@/shared/lib/format';
import {
  reasonSchema,
  adjustmentSchema,
  adjustments,
  type AdjustmentValues,
  type Cost,
} from '../model/costSchemas';

export interface ReasonAction {
  title: string;
  description: string;
  confirm: string;
  send: (reason: string) => Promise<void>;
}
interface DialogProps {
  close: () => void;
  saved: () => void;
}
export function ReasonDialog({ action, close, saved }: DialogProps & { action: ReasonAction }) {
  const [error, setError] = useState('');
  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm({ resolver: zodResolver(reasonSchema) });
  return (
    <Modal
      open
      title={action.title}
      description={action.description}
      onClose={() => {
        if (!isSubmitting) close();
      }}
      maxWidthClassName="max-w-md"
    >
      <form
        className="space-y-4"
        onSubmit={handleSubmit(async ({ reason }) => {
          try {
            await action.send(reason);
            saved();
          } catch (e) {
            setError(e instanceof Error ? e.message : '操作失败，请重试');
          }
        })}
      >
        <Field label="说明" required error={errors.reason?.message}>
          <Textarea maxLength={255} invalid={!!errors.reason} {...register('reason')} />
        </Field>
        {error && (
          <p role="alert" className="text-sm text-rose-600">
            {error}
          </p>
        )}
        <Button type="submit" loading={isSubmitting}>
          {action.confirm}
        </Button>
      </form>
    </Modal>
  );
}
export function AdjustmentDialog({
  store,
  period,
  row,
  close,
  saved,
}: DialogProps & { store: string; period: string; row?: Cost }) {
  const [error, setError] = useState('');
  const verify = !!row && Number(row.verifiedCommission) !== Number(row.commission);
  const kind = !row ? 'EXPENSE' : verify ? 'COMMISSION' : 'SALARY';
  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<AdjustmentValues>({
    resolver: zodResolver(adjustmentSchema),
    defaultValues: { kind, amount: verify ? String(row.difference) : '', evidence: '', reason: '' },
  });
  return (
    <Modal
      open
      title={adjustments[kind] + ' · ' + (row?.staffName ?? period)}
      description={
        row
          ? '仅登记已线下处理的工资补扣。原发放记录保留。'
          : '在原月追加费用差额，完成后请重新送审。'
      }
      onClose={() => {
        if (!isSubmitting) close();
      }}
      maxWidthClassName="max-w-md"
    >
      <form
        className="space-y-4"
        onSubmit={handleSubmit(async (values) => {
          try {
            await costApi.adjust(store, period, values, row?.id);
            saved();
          } catch (e) {
            setError(e instanceof Error ? e.message : '登记失败，请重试');
          }
        })}
      >
        {verify && (
          <div className="rounded-lg bg-stone-50 p-3 text-sm dark:bg-zinc-900">
            提成从 {money(row.verifiedCommission)} 变为 {money(row.commission)}，按保底计算后应补扣{' '}
            {money(row.difference)}。
          </div>
        )}
        <Field label="调整金额（增加填正数，扣减填负数）" required error={errors.amount?.message}>
          <Input
            type="text"
            inputMode="decimal"
            readOnly={verify}
            invalid={!!errors.amount}
            {...register('amount')}
            onInput={(e) => {
              e.currentTarget.value = e.currentTarget.value
                .replace(/[^0-9.-]/g, '')
                .replace(/(?!^)-/g, '');
            }}
          />
        </Field>
        <Field label="调整凭据编号" required error={errors.evidence?.message}>
          <Input maxLength={100} invalid={!!errors.evidence} {...register('evidence')} />
        </Field>
        <Field label="调整原因" required error={errors.reason?.message}>
          <Textarea maxLength={255} invalid={!!errors.reason} {...register('reason')} />
        </Field>
        {error && (
          <p role="alert" className="text-sm text-rose-600">
            {error}
          </p>
        )}
        <Button type="submit" loading={isSubmitting}>
          确认登记{adjustments[kind]}
        </Button>
      </form>
    </Modal>
  );
}
