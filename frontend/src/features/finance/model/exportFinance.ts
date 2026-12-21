import type { FinanceReport, FinanceLedger } from './financeTypes';
/** CSV 单元格统一引用并防止用户文本触发电子表格公式。 */
export function download(name: string, rows: (string | number | null | undefined)[][]) {
  const csv = rows
    .map((row) =>
      row
        .map((v) => {
          const s = String(v ?? '');
          return '"' + (typeof v === 'string' && /^(?:\s*[=+@-]|[\t\r\n])/.test(s) ? "'" + s : s).replaceAll('"', '""') + '"';
        })
        .join(','),
    )
    .join('\r\n');
  const url = URL.createObjectURL(new Blob(['\uFEFF', csv], { type: 'text/csv;charset=utf-8' }));
  const a = document.createElement('a');
  a.href = url;
  a.download = name + '.csv';
  a.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
export function exportLedger(rows: FinanceLedger[], name: string) {
  download(name, [
    [
      '类型',
      '单号',
      '原订单号',
      '成功时间',
      '门店',
      '会员',
      '权益面额',
      '本金核销/恢复',
      '赠送核销/恢复',
      '费前收入',
      '净收入',
      '待确认金额',
      '外部金额',
      '赠送金额',
      '积分折算',
      '操作人ID',
    ],
    ...rows.map((r) => [
      ({ ORDER: '消费', RECHARGE: '充值', REFUND: '退款', RECHARGE_REFUND: '退卡 / 充值撤销', CHANNEL_REFUND: '渠道退款资金' } as Record<string, string>)[r.kind],
      r.bizNo,
      r.relatedNo,
      r.eventTime,
      r.storeName,
      r.memberName ?? '散客',
      r.faceAmount,
      r.principalAmount,
      r.giftPaymentAmount,
      r.grossRevenue,
      r.netRevenue == null ? '待确认' : r.netRevenue,
      r.pendingAmount,
      r.externalAmount,
      r.giftAmount,
      r.pointAmount,
      r.operatorId,
    ]),
  ]);
}
export function exportReport(r: FinanceReport, name: string) {
  download(name, [
    ['经营报表', '金额/数量'],
    ['消费权益面额', r.summary.faceAmount],
    ['成功退款', r.summary.refundAmount],
    ['费前消费收入', r.summary.grossRevenue],
    ['消费净收入', r.summary.netRevenue == null ? '待确认' : r.summary.netRevenue],
    ['待确认金额', r.summary.pendingAmount],
    ['平台已对账交易净额', r.summary.reconciledTransactionNet],
    ['平台结算到账', r.summary.platformSettleAmount ?? '待确认'],
    ['银行到账', r.summary.bankSettleAmount ?? '待确认'],
    ['充值本金', r.summary.rechargeAmount],
    ['充值赠送', r.summary.rechargeGift],
    ['退卡 / 充值撤销本金', r.summary.rechargeRefundAmount],
    ['外部净收款（未扣手续费）', r.summary.netCashflow],
    [],
    ['会员资产', '期初', '净变动', '期末'],
    ['本金', r.summary.principalOpening, r.summary.principalChange, r.summary.principalClosing],
    ['赠送（含冻结）', r.summary.giftOpening, r.summary.giftChange, r.summary.giftClosing],
    ['冻结', r.summary.frozenOpening, r.summary.frozenChange, r.summary.frozenClosing],
    ['可用面额', r.summary.availableOpening, r.summary.availableChange, r.summary.availableClosing],
    [],
    [r.trendPeriod === 'MONTH' ? '月份' : '日期', '消费订单数', '消费面额', '成功退款', '充值本金', '费前收入', '净收入', '待确认金额'],
    ...r.trend.map((x) => [x.label, x.count, x.faceAmount, x.refundAmount, x.rechargeAmount, x.grossRevenue, x.netRevenue ?? '待确认', x.pendingAmount]),
    [],
    ['门店', '消费订单数', '消费面额', '当期退款', '充值本金', '费前收入', '净收入', '待确认金额'],
    ...r.stores.map((x) => [x.label, x.count, x.faceAmount, x.refundAmount, x.rechargeAmount, x.grossRevenue, x.netRevenue ?? '待确认', x.pendingAmount]),
    ...(['services', 'goods', 'members'] as const).flatMap((k) => [
      [],
      [
        {
          services: '服务排行（已扣退款）',
          goods: '商品排行（已扣退款）',
          members: '会员排行（已扣退款）',
        }[k],
        '数量',
        '面额', '费前收入', '净收入', '待确认金额',
      ],
      ...r[k].map((x) => [x.label, x.count, x.faceAmount, x.grossRevenue, x.netRevenue ?? '待确认', x.pendingAmount]),
    ]),
  ]);
}
