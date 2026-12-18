import { useEffect, useState } from 'react';
import { useForm, useFieldArray, useWatch } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { douyinApi } from '@/shared/api/modules/douyinApi';
import { orderApi } from '@/shared/api/modules/orderApi';
import type { OrderStaffOption } from '@/features/order/model/orderTypes';
import { Drawer } from '@/shared/ui/Drawer';
import { Button } from '@/shared/ui/Button';
import { Field } from '@/shared/ui/Field';
import { Select } from '@/shared/ui/Select';
import { Input } from '@/shared/ui/Input';
import { Card } from '@/shared/ui/Card';
import { formatCurrency as money } from '@/shared/lib/format';
import {
  planSchema,
  verifySchema,
  type Staff,
  type Line,
  type Ticket,
} from '../model/douyinSchemas';

interface Props {
  ticket: Ticket;
  store: string;
  name: string;
  close: () => void;
}

/** 店长核对 SKU 后配置单次履约明细，重复服务各占一行。 */
export function ServicePlan({
  ticket,
  store,
  name,
  close,
  saved,
}: Props & { saved: (v: Ticket) => void }) {
  const [catalog, setCatalog] = useState<Line[]>([]);
  const [error, setError] = useState('');
  const blank = { serviceId: '', amount: '' };
  const {
    control,
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm({
    resolver: zodResolver(planSchema),
    defaultValues: {
      items: ticket.items?.map((l) => ({
        serviceId: String(l.serviceId),
        amount: String(l.amount),
      })) ?? [blank],
    },
  });
  const { fields, append, remove } = useFieldArray({ control, name: 'items' });
  const items = useWatch({ control, name: 'items' });
  useEffect(() => {
    let active = true;
    douyinApi
      .options(store)
      .then((list) => {
        if (active) {
          setCatalog(list);
          if (!list.length) setError('暂无启用的服务项目');
        }
      })
      .catch((e) => {
        if (active) setError(e.message);
      });
    return () => {
      active = false;
    };
  }, [store]);
  return (
    <Drawer
      open
      title="绑定服务套餐"
      description={name + ' · ' + ticket.title}
      onClose={() => {
        if (!isSubmitting) close();
      }}
    >
      <form
        className="space-y-4"
        onSubmit={handleSubmit(async (plan) => {
          try {
            saved(await douyinApi.bind(ticket.id, plan));
          } catch (e) {
            setError(e instanceof Error ? e.message : '保存失败');
          }
        })}
      >
        <Card title="仅限单次服务券">
          <p className="break-all text-xs">
            商品 {ticket.productId} · SKU {ticket.skuId}
          </p>
          <p className="mt-2 text-sm">
            每次服务填写一行，分项金额合计为每张券预计费前应收。保存后用于本店同款新核销。请勿绑定充值券、代金券或次卡。
          </p>
        </Card>
        {fields.map((field, k) => {
          const selected = catalog.find((c) => String(c.serviceId) === items[k]?.serviceId);
          const issue = errors.items?.[k];
          return (
            <Card
              key={field.id}
              title={'服务 ' + (k + 1)}
              extra={
                fields.length > 1 ? (
                  <Button type="button" variant="ghost" onClick={() => remove(k)}>
                    移除
                  </Button>
                ) : null
              }
            >
              <div className="space-y-3">
                <Field label="本店项目" error={issue?.serviceId?.message}>
                  <Select
                    invalid={!!issue?.serviceId}
                    {...register(('items.' + k + '.serviceId') as `items.${number}.serviceId`)}
                  >
                    <option value="">请选择服务项目</option>
                    {catalog.map((c) => (
                      <option key={c.serviceId} value={c.serviceId}>
                        {c.name} · {money(c.standardPrice)}
                      </option>
                    ))}
                  </Select>
                </Field>
                <Field label="预计费前应收（元）" error={issue?.amount?.message}>
                  <Input
                    type="text"
                    inputMode="decimal"
                    invalid={!!issue?.amount}
                    {...register(('items.' + k + '.amount') as `items.${number}.amount`)}
                    onInput={(e) => {
                      e.currentTarget.value = e.currentTarget.value.replace(/[^\d.]/g, '');
                    }}
                  />
                </Field>
                {selected && (
                  <p className="text-xs text-zinc-500">
                    门市价 {money(selected.standardPrice)} ·{' '}
                    {Number(selected.commissionable) === 0 ? '不计提' : '按服务提成规则计提'}
                  </p>
                )}
              </div>
            </Card>
          );
        })}
        {fields.length < 10 && (
          <Button variant="secondary" type="button" onClick={() => append(blank)}>
            添加服务
          </Button>
        )}
        <p>
          预计合计{' '}
          <strong>
            {money(items.reduce((n, l) => n + Math.round((Number(l.amount) || 0) * 100), 0) / 100)}
          </strong>
        </p>
        {error && (
          <p role="alert" className="text-rose-500">
            {error}
          </p>
        )}
        <Button type="submit" disabled={!catalog.length} loading={isSubmitting}>
          保存服务套餐
        </Button>
      </form>
    </Drawer>
  );
}

/** 收银员确认人员与计提金额，再发起一次核销。 */
export function ServiceVerify({
  ticket,
  store,
  name,
  close,
  submit,
}: Props & { submit: (s: Staff) => Promise<void> }) {
  const [list, setList] = useState<OrderStaffOption[]>([]);
  const [error, setError] = useState('');
  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm({
    resolver: zodResolver(verifySchema),
    defaultValues: { staffId: '', assistantId: '' },
  });
  useEffect(() => {
    let active = true;
    orderApi
      .staffOptions(store)
      .then((data) => {
        if (active) setList(data);
      })
      .catch((e) => {
        if (active) setError(e.message);
      });
    return () => {
      active = false;
    };
  }, [store]);
  return (
    <Drawer
      open
      title={ticket.demo ? '确认演示核销' : '确认扣除抖音团购券'}
      description={name + ' · ' + ticket.title}
      onClose={() => {
        if (!isSubmitting) close();
      }}
    >
      <form className="space-y-4" onSubmit={handleSubmit(submit)}>
        <Card title="本次服务">
          {ticket.items?.map((l, k) => (
            <div className="flex justify-between gap-2 py-1" key={k}>
              <span>
                {l.name} · 门市 {money(l.standardPrice)}
              </span>
              <strong>{money(l.amount)}</strong>
            </div>
          ))}
          <div className="mt-2 border-t border-salon-line pt-3 dark:border-zinc-700">
            预计应收 {money(ticket.expectedAmount)} · 顾客实付{' '}
            {ticket.buyerPaid == null ? '暂无' : money(ticket.buyerPaid)}
          </div>
        </Card>
        {(['staffId', 'assistantId'] as const).map((field) => (
          <Field
            key={field}
            label={field === 'staffId' ? '服务人员' : '助理（选填）'}
            error={errors[field]?.message}
          >
            <Select invalid={!!errors[field]} {...register(field)}>
              <option value="">{field === 'staffId' ? '请选择服务人员' : '无助理'}</option>
              {list.map((u) => (
                <option key={u.id} value={u.id}>
                  {u.name}
                </option>
              ))}
            </Select>
          </Field>
        ))}
        <p className="text-sm text-zinc-500 dark:text-zinc-400">
          确认后扣除一张券，全部服务归属以上人员。系统自动开单并登记平台应收，请勿再次收款。
        </p>
        {error && (
          <p role="alert" className="text-rose-500">
            {error}
          </p>
        )}
        <Button type="submit" loading={isSubmitting} disabled={!list.length}>
          确认核销
        </Button>
      </form>
    </Drawer>
  );
}
