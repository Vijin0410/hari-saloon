import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { costApi } from '@/shared/api/modules/costApi';
import { formatCurrency as money } from '@/shared/lib/format';
import { Card } from '@/shared/ui/Card';
import { Button } from '@/shared/ui/Button';
import { Input } from '@/shared/ui/Input';
import { Field } from '@/shared/ui/Field';
import { Table } from '@/shared/ui/Table';
import type { StoreOption } from '@/features/system/model/systemTypes';
import { allocationSchema, type AllocationRequest, type CostShare } from '../model/costSchemas';

export function CostAllocation({
  cost,
  store,
  stores,
  salary,
  setBusy,
  back,
  saved,
}: {
  cost: object;
  store: string;
  stores: StoreOption[];
  salary: boolean;
  setBusy: (value: boolean) => void;
  back: () => void;
  saved: () => void;
}) {
  const [preview, setPreview] = useState<{ payload: AllocationRequest; rows: CostShare[] }>();
  const [error, setError] = useState('');
  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm({
    resolver: zodResolver(allocationSchema),
    defaultValues: { weights: stores.map((s) => (String(s.value) === store ? '1' : '')) },
  });
  return (
    <form
      className="space-y-4"
      onSubmit={handleSubmit(async (values) => {
        setBusy(true);
        setError('');
        try {
          if (preview) {
            await costApi.allocate(preview.payload);
            saved();
          } else {
            const selected = stores.flatMap((s, i) =>
              values.weights[i]
                ? [{ storeId: String(s.value), weight: Number(values.weights[i]) }]
                : [],
            );
            if (!selected.some((s) => s.storeId === store)) {
              setError('请填写当前门店的权重');
              return;
            }
            const payload = { cost, stores: selected };
            setPreview({ payload, rows: await costApi.preview(payload) });
          }
        } catch (e) {
          setError(e instanceof Error ? e.message : '分摊失败，请重试');
        } finally {
          setBusy(false);
        }
      })}
    >
      <Card title="分摊权重">
        <p className="mb-3 text-sm text-zinc-500">
          填写参与门店的相对权重，留空跳过。例如 1 和 2 分别承担三分之一和三分之二。
        </p>
        <div className="grid gap-3 sm:grid-cols-2">
          {stores.map((s, i) => (
            <Field
              key={s.value}
              label={s.label}
              required={String(s.value) === store}
              error={errors.weights?.[i]?.message}
            >
              <Input
                type="text"
                inputMode="numeric"
                readOnly={!!preview || isSubmitting}
                invalid={!!errors.weights?.[i]}
                {...register(`weights.${i}`)}
                onInput={(e) => {
                  e.currentTarget.value = e.currentTarget.value.replace(/\D/g, '');
                }}
              />
            </Field>
          ))}
        </div>
        {errors.weights?.root?.message && (
          <p className="mt-2 text-sm text-rose-600">{errors.weights.root.message}</p>
        )}
      </Card>
      {preview && (
        <Card title="各店入账金额">
          <Table
            data={preview.rows}
            rowKey={(r) => r.storeId}
            columns={[
              { title: '门店', render: (r) => r.storeName },
              { title: salary ? '底薪' : '费用', render: (r) => money(r.amount) },
              ...(salary
                ? [
                    {
                      title: '保底 / 补贴',
                      render: (r: CostShare) => money(r.guarantee) + ' / ' + money(r.bonus),
                    },
                    {
                      title: '代扣 / 雇主成本',
                      render: (r: CostShare) => money(r.deduction) + ' / ' + money(r.employer),
                    },
                  ]
                : []),
            ]}
          />
          {salary && (
            <p className="mt-2 text-xs text-zinc-500">
              提成归原店。各店分别用分摊后的底薪加本店提成与分摊后的保底取高，实发合计可能高于合并保底。
            </p>
          )}
          <p className="mt-2 text-xs text-zinc-500">
            按同一凭据编号一次登记全部门店，作废时须整组处理。
          </p>
        </Card>
      )}
      {error && (
        <p role="alert" className="text-sm text-rose-600">
          {error}
        </p>
      )}
      <div className="flex gap-2">
        <Button
          disabled={isSubmitting}
          variant="secondary"
          onClick={() => {
            setError('');
            if (preview) setPreview(undefined);
            else back();
          }}
        >
          {preview ? '修改权重' : '返回凭据'}
        </Button>
        <Button type="submit" loading={isSubmitting}>
          {preview ? '确认分摊' : '预览分摊'}
        </Button>
      </div>
    </form>
  );
}
