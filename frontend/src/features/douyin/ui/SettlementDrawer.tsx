import { useState } from 'react';
import { useForm, useWatch } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { douyinApi } from '@/shared/api/modules/douyinApi';
import { Drawer } from '@/shared/ui/Drawer';
import { Button } from '@/shared/ui/Button';
import { Field } from '@/shared/ui/Field';
import { Input } from '@/shared/ui/Input';
import { Card } from '@/shared/ui/Card';
import { formatCurrency as money } from '@/shared/lib/format';
import { settlementSchema, type Ticket } from '../model/douyinSchemas';

/** 一张券对应一条可核对的分账明细，必须先查到银行入账。 */
export function SettlementDrawer({
  ticket,
  close,
  saved,
}: {
  ticket: Ticket;
  close: () => void;
  saved: () => void;
}) {
  const [error, setError] = useState('');
  const {
    register,
    control,
    handleSubmit,
    formState: { errors, isSubmitting },
    setError: fieldError,
  } = useForm({
    resolver: zodResolver(settlementSchema),
    defaultValues: ticket.settledAt
      ? {
          statementRef: ticket.statementRef,
          receivedDate: ticket.receivedDate,
          settledGross: String(ticket.settledGross),
          settledFee: String(ticket.settledFee),
          settledNet: String(ticket.settledNet),
          version: ticket.settlementVersion,
        }
      : {},
  });
  const gross = useWatch({ control, name: 'settledGross' });
  const difference =
    Math.round(Number(gross) * 100) - Math.round(Number(ticket.expectedAmount) * 100);
  return (
    <Drawer
      open
      title={ticket.settledAt ? '更正已确认账单' : '核对团购到账'}
      description={ticket.title + ' · ' + ticket.orderNo}
      onClose={() => {
        if (!isSubmitting) close();
      }}
    >
      <form
        className="space-y-4"
        onSubmit={handleSubmit(async (v) => {
          setError('');
          try {
            if (ticket.settledAt && !v.reason) {
              fieldError('reason', { message: '请填写更正原因' });
              return;
            }
            await douyinApi.settle(ticket.id, v);
            saved();
          } catch (e) {
            setError(e instanceof Error ? e.message : '核对失败');
          }
        })}
      >
        <Card title="请核对同一张券">
          <div className="grid grid-cols-2 gap-3 text-sm">
            {[
              ['平台订单', ticket.platformOrder ?? '暂无'],
              ['核销流水', ticket.verifyId ?? '暂无'],
              ['顾客实付', ticket.buyerPaid == null ? '暂无' : money(ticket.buyerPaid)],
              ['预计应收', money(ticket.expectedAmount)],
            ].map(([k, v]) => (
              <div key={k} className="break-all rounded-md bg-salon-paper p-3 dark:bg-zinc-900">
                <p className="text-xs text-zinc-500">{k}</p>
                {v}
              </div>
            ))}
          </div>
        </Card>
        <Field label="账单明细唯一编号" error={errors.statementRef?.message}>
          <Input
            {...register('statementRef')}
            invalid={!!errors.statementRef}
            placeholder="请使用逐券明细编号，勿填整批单号"
          />
        </Field>
        <Field label="银行到账日期" error={errors.receivedDate?.message}>
          <Input
            type="date"
            min={ticket.verifiedAt?.slice(0, 10)}
            invalid={!!errors.receivedDate}
            {...register('receivedDate')}
          />
        </Field>
        {(['settledGross', 'settledFee', 'settledNet'] as const).map((key, index) => (
          <Field
            key={key}
            label={['费前分账（元）', '手续费（元）', '实际到账（元）'][index]}
            error={errors[key]?.message}
          >
            <Input
              type="text"
              inputMode="decimal"
              invalid={!!errors[key]}
              {...register(key)}
              onInput={(e) => {
                e.currentTarget.value = e.currentTarget.value.replace(/[^\d.]/g, '');
              }}
            />
          </Field>
        ))}
        {gross && Number.isFinite(difference) && (
          <p className="text-sm">
            费前金额比预计应收{difference >= 0 ? '多' : '少'} {money(Math.abs(difference) / 100)}
          </p>
        )}
        <p className="text-sm text-amber-700 dark:text-amber-400">
          请核对抖音账单与银行流水。确认后不能重复记账或撤销核销，原提成按套餐约定金额保留。
        </p>
        {ticket.settledAt && (
          <Field label="更正原因" error={errors.reason?.message}>
            <Input maxLength={200} invalid={!!errors.reason} {...register('reason')} />
          </Field>
        )}
        {error && (
          <p role="alert" className="text-rose-500">
            {error}
          </p>
        )}
        <Button type="submit" loading={isSubmitting}>
          {ticket.settledAt ? '确认更正' : '确认已到账'}
        </Button>
      </form>
    </Drawer>
  );
}
