import type { CommissionRecord } from './commissionTypes';

const SOURCE: Record<string, string> = {
  SERVICE: '服务履约',
  GOODS: '商品销售',
  RECHARGE: '充值销售',
};
const STATUS: Record<string, string> = {
  NEEDS_RULE: '待配置规则',
  NEEDS_STAFF: '待补归属',
  PENDING_FUNDS: '待资金确认',
  PENDING: '待确认',
  CONFIRMED: '已确认',
  SETTLED: '已结算',
};

/** 导出完整筛选台账；负金额保留数字，文本防止被表格解释成公式。 */
export function commissionCsv(records: CommissionRecord[]): string {
  const rows: (string | number)[][] = [
    [
      '员工',
      '业务日期',
      '月份',
      '来源',
      '原单号',
      '项目',
      '角色',
      '业绩面额',
      '劳动基数',
      '经营净值',
      '份额',
      '提成',
      '规则版本',
      '方向',
      '状态',
    ],
    ...records.map((r) => [
      r.staffName,
      r.businessDate,
      r.period,
      SOURCE[r.sourceType] ?? r.sourceType,
      r.sourceNo,
      r.itemName,
      r.staffRole,
      r.faceAmount,
      r.laborBasis,
      r.netBasis ?? '待确认',
      r.share,
      r.commissionAmount ?? '待确认',
      r.ruleVersion ?? (r.reason?.startsWith('人工核定') ? '人工核定' : '待配置'),
      r.direction,
      STATUS[r.status] ?? r.status,
    ]),
  ];
  return (
    '\ufeff' +
    rows
      .map((row) =>
        row
          .map((value) => {
            const text = String(value ?? '');
            return (
              '"' +
              (typeof value === 'string' && /^(?:\s*[=+@-]|[\t\r\n])/.test(text)
                ? "'" + text
                : text
              ).replaceAll('"', '""') +
              '"'
            );
          })
          .join(','),
      )
      .join('\r\n')
  );
}
