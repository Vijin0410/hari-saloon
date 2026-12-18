/**
 * 按已提交的财务筛选范围显示异常笔数，打开核对清单查看单号及处理建议。
 * 同一单据可涉及多项差异，不将金额相加或自动生成补账。
 */
import { useEffect, useState } from 'react';
import type { FinanceIssue, FinanceQuery } from '@/features/finance/model/financeTypes';
import { financeApi } from '@/shared/api/modules/financeApi';
import { formatCurrency } from '@/shared/lib/format';
import { Button } from '@/shared/ui/Button';
import { Card } from '@/shared/ui/Card';
import { Badge } from '@/shared/ui/Badge';
import { Drawer } from '@/shared/ui/Drawer';
import { Pagination } from '@/shared/ui/Pagination';
import { RequestError } from '@/shared/ui/RequestError';
import { Table } from '@/shared/ui/Table';

const hints = {
  PAYMENT: '比对收款、退款凭证和组合支付明细',
  BALANCE: '核对原消费及退款对应的本金与赠送批次',
  BATCH: '核对充值凭证、余额流水和原始批次',
  ACCRUAL: '核对成交时的人员、提成资格及生效规则',
};

export function FinanceIssues({ query }: { query: FinanceQuery }) {
  const [page, setPage] = useState(1);
  const [open, setOpen] = useState(false);
  const [list, setList] = useState<FinanceIssue[]>();
  const [total, setTotal] = useState(0);
  const [error, setError] = useState('');
  const [revision, setRevision] = useState(0);
  useEffect(() => {
    let active = true;
    financeApi
      .issues({ ...query, pageNum: page, pageSize: 10 })
      .then((r) => {
        if (active) {
          setList(r.list);
          setTotal(Number(r.total));
          setError('');
        }
      })
      .catch((e) => {
        if (active) setError(e instanceof Error ? e.message : '核查失败');
      });
    return () => {
      active = false;
    };
  }, [page, query, revision]);
  const retry = <RequestError message={error} onRetry={() => setRevision((v) => v + 1)} />;
  return (
    <Card
      title="本期账目核查"
      extra={
        list &&
        total > 0 && (
          <Button size="sm" variant="secondary" onClick={() => setOpen(true)}>
            查看核对清单
          </Button>
        )
      }
    >
      {error ? (
        retry
      ) : !list ? (
        <span className="text-sm text-zinc-500">正在核查本期单据…</span>
      ) : (
        <div className="flex flex-wrap items-center gap-3">
          <Badge tone={total > 0 ? 'warning' : 'success'}>
            {total > 0 ? total + ' 项待核对' : '未发现差异'}
          </Badge>
          <span className="text-xs text-zinc-500 dark:text-zinc-400">
            核对支付金额、储值分摊、充值批次和原始计提。渠道到账请查看支付对账。
          </span>
        </div>
      )}
      <Drawer
        title={'核对清单 · ' + total + ' 项'}
        description={
          query.startDate +
          ' 至 ' +
          query.endDate +
          '，同一单据可有多项差异，涉及金额不能直接视为损失或欠薪。'
        }
        width="860px"
        open={open}
        onClose={() => setOpen(false)}
      >
        {error ? (
          retry
        ) : (
          <Table<FinanceIssue>
            data={list ?? []}
            loading={!list}
            rowKey={(r) => r.issueKey}
            columns={[
              {
                title: '业务单号 / 门店',
                render: (r) => (
                  <div>
                    {r.bizNo}
                    <p className="text-xs text-zinc-500">
                      {r.businessDate} · {r.storeName}
                    </p>
                  </div>
                ),
              },
              {
                title: '核对内容',
                render: (r) => (
                  <div>
                    {r.itemName}
                    <p className="text-xs text-zinc-500">{hints[r.category]}</p>
                  </div>
                ),
              },
              { title: '涉及金额', align: 'right', render: (r) => formatCurrency(r.amount) },
            ]}
          />
        )}
        <Pagination
          className="mt-3"
          pageNum={page}
          pageSize={10}
          total={total}
          onChange={(n) => {
            setList(undefined);
            setPage(n);
          }}
        />
      </Drawer>
    </Card>
  );
}
