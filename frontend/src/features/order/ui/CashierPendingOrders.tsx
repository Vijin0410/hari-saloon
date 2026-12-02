/** 收银挂单池：随门店/选中会员切换查询，过期即时隐藏，分页、自动刷新及取单/取消。 */
import { useEffect, useState } from 'react';
import { Trash2 } from 'lucide-react';
import type { EntityId } from '@/features/system/model/systemTypes';
import type { OrderPageVO } from '@/features/order/model/orderTypes';
import { isPendingExpired, nextPendingExpiry } from '@/features/order/model/orderPending';
import { orderApi } from '@/shared/api/modules/orderApi';
import { formatCurrency } from '@/shared/lib/format';
import { Button } from '@/shared/ui/Button';
import { Card } from '@/shared/ui/Card';
import { Pagination } from '@/shared/ui/Pagination';

interface CashierPendingOrdersProps {
  storeId: string;
  member: { id: EntityId; name: string } | null;
  revision: number;
  disabled: boolean;
  error: string;
  onLoad: (id: string) => Promise<void>;
  onCancel?: (order: OrderPageVO) => void;
}

interface PendingResult {
  key: string;
  orders: OrderPageVO[];
  total: number;
  loading: boolean;
  error: string;
}

const PAGE_SIZE = 10;

export function CashierPendingOrders({
  storeId, member, revision, disabled, error, onLoad, onCancel,
}: CashierPendingOrdersProps) {
  const memberId = member?.id;
  const scope = `${storeId}:${memberId ?? ''}`;
  const [page, setPage] = useState({ scope, revision, value: 1 });
  const pageNum = page.scope === scope && page.revision === revision ? page.value : 1;
  const key = `${scope}:${pageNum}`;
  const [refresh, setRefresh] = useState(0);
  const [now, setNow] = useState(Date.now);
  const [result, setResult] = useState<PendingResult>({
    key: '', orders: [], total: 0, loading: false, error: '',
  });
  // 范围切换的首帧也不展示上一门店/会员的数据；旧请求由 effect 清理标记拦截。
  const current = result.key === key ? result : {
    key, orders: [], total: 0, loading: Boolean(storeId), error: '',
  };
  const visibleOrders = current.orders.filter((order) => !isPendingExpired(order, now));
  const total = Math.max(0, current.total - (current.orders.length - visibleOrders.length));
  const nextExpiry = nextPendingExpiry(current.orders, now);

  // 页面停留时按最近到期时刻唤醒，同时重查总数及后续页，不等待后台归档或30秒同步。
  useEffect(() => {
    if (nextExpiry === null) return;
    const timer = window.setTimeout(() => {
      setNow(Date.now());
      setRefresh((value) => value + 1);
    }, Math.max(0, nextExpiry - Date.now()) + 1);
    return () => window.clearTimeout(timer);
  }, [nextExpiry, now]);

  // 后台标签页的定时器可能延后，重新可见/聚焦时立即校验并同步服务器。
  useEffect(() => {
    function syncVisible(): void {
      if (document.visibilityState !== 'visible') return;
      setNow(Date.now());
      setRefresh((value) => value + 1);
    }
    document.addEventListener('visibilitychange', syncVisible);
    window.addEventListener('focus', syncVisible);
    return () => {
      document.removeEventListener('visibilitychange', syncVisible);
      window.removeEventListener('focus', syncVisible);
    };
  }, []);

  useEffect(() => {
    if (!storeId) return;
    let active = true;
    let request = 0;
    async function load(): Promise<void> {
      const sequence = ++request;
      setResult((previous) => previous.key === key
        ? { ...previous, loading: true, error: '' }
        : { key, orders: [], total: 0, loading: true, error: '' });
      try {
        const data = await orderApi.pending({ storeId, memberId, pageNum, pageSize: PAGE_SIZE });
        if (!active || sequence !== request) return;
        setNow(Date.now());
        setResult({ key, orders: data.list ?? [], total: data.total, loading: false, error: '' });
        const maxPage = Math.max(1, Math.ceil(data.total / PAGE_SIZE));
        if (pageNum > maxPage) setPage({ scope, revision, value: maxPage });
      } catch (cause: unknown) {
        if (!active || sequence !== request) return;
        setResult({ key, orders: [], total: 0, loading: false,
          error: cause instanceof Error ? cause.message : '挂单加载失败，请重试' });
      }
    }
    void load();
    const timer = window.setInterval(() => void load(), 30_000);
    return () => { active = false; window.clearInterval(timer); };
  }, [storeId, memberId, scope, key, pageNum, revision, refresh]);

  return (
    <Card title={`${member ? '会员挂单' : '本店散客挂单'}（${total}）`}>
      <p className="mb-3 text-xs text-zinc-500 dark:text-zinc-400">
        {member ? `${member.name}的历史挂单，可查看有权限门店；将在当前收银门店结算，跨店需重新选择本店服务人员。`
          : '仅显示当前门店散客挂单，开单3小时后自动过期。选择上方会员可查看其历史挂单。'}
      </p>
      {error || current.error ? (
        <div className="mb-2 space-y-2">
          <p role="alert" className="text-xs text-rose-500">{error || current.error}</p>
          {current.error ? <Button size="sm" variant="secondary" onClick={() => setRefresh((value) => value + 1)}>重新加载</Button> : null}
        </div>
      ) : null}
      {!storeId ? (
        <div className="py-2 text-center text-xs text-zinc-400">请先选择门店</div>
      ) : current.loading && current.orders.length === 0 ? (
        <div role="status" className="py-2 text-center text-xs text-zinc-400">正在加载挂单…</div>
      ) : !current.error && visibleOrders.length === 0 ? (
        <div className="py-2 text-center text-xs text-zinc-400">{member ? '该会员暂无挂单' : '本店暂无有效散客挂单'}</div>
      ) : (
        <div className="space-y-2">
          {visibleOrders.map((order) => (
            <div key={String(order.id)} className="rounded-md border border-salon-line p-2 text-sm dark:border-zinc-800">
              <button
                type="button"
                className="flex w-full items-center justify-between text-left hover:text-salon-accent disabled:opacity-50"
                disabled={disabled || current.loading}
                onClick={() => void onLoad(String(order.id))}
              >
                <div className="min-w-0">
                  <div className="truncate font-medium">{order.orderNo}</div>
                  <div className="text-xs text-zinc-500">{order.storeName ?? '暂无门店'} · {order.memberName ?? '散客'}</div>
                  <div className="text-xs text-zinc-500">{order.createTime ?? '暂无开单时间'}</div>
                  {order.guestPendingExpireTime ? (
                    <div className="text-xs text-amber-600 dark:text-amber-400">{order.guestPendingExpireTime.slice(11, 16)} 过期</div>
                  ) : null}
                </div>
                <span className="ml-2 shrink-0 font-semibold">{formatCurrency(order.payableAmount ?? 0)}</span>
              </button>
              {onCancel ? (
                <div className="mt-2 flex justify-end">
                  <Button disabled={disabled || current.loading} icon={<Trash2 className="size-3.5" />}
                    onClick={() => onCancel(order)} size="sm" variant="danger">取消挂单</Button>
                </div>
              ) : null}
            </div>
          ))}
        </div>
      )}
      {total > PAGE_SIZE ? (
        <Pagination className="mt-3" pageNum={pageNum} pageSize={PAGE_SIZE} total={total}
          onChange={(value) => setPage({ scope, revision, value })} />
      ) : null}
    </Card>
  );
}
