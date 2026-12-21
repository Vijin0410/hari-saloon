import { download } from '@/features/finance/model/exportFinance';
import { adjustments, types, type Report } from './costSchemas';

export function exportMonth(name: string, data: Report) {
  const staff = data.rows.filter((r) => r.category === 'SALARY');
  download(name, [
    [name],
    ['确认净收入', '待确认金额', '员工成本', '经营成本', '管理利润', '未登记人数'],
    [data.revenue, data.pending, data.salaries, data.expenses, data.estimatedProfit, data.missing],
    ['待处理', ...data.blockers],
    [],
    [
      '员工',
      '凭据',
      '计薪方式',
      '时薪',
      '核实工时',
      '底薪',
      '保底',
      '当前提成',
      '发放时提成',
      '发放关联月结单',
      '补贴',
      '代扣',
      '补扣',
      '应发',
      '实发',
      '雇主额外成本',
      '发放时间',
    ],
    ...staff.map((r) => [
      r.staffName,
      r.evidence,
      r.profileId ? (r.hourlyRate == null ? '月薪档' : '时薪档') : r.id ? '手工登记' : '待登记',
      r.hourlyRate,
      r.workHours,
      r.amount,
      r.guarantee,
      r.commission,
      r.paidCommission,
      r.settlementIds ? '单号 ' + r.settlementIds : '',
      r.bonus,
      r.deduction,
      r.adjustment,
      r.gross,
      r.net,
      r.employer,
      r.paidAt,
    ]),
    [],
    ['费用类别', '凭据', '金额'],
    ...data.rows
      .filter((r) => r.category !== 'SALARY')
      .map((r) => [types[r.category], r.evidence, r.amount]),
    [],
    ['调整类型', '凭据', '员工', '金额', '原因', '关联月结单', '登记时间'],
    ...data.adjustments.map((a) => [
      adjustments[a.kind],
      a.evidence,
      staff.find((r) => r.id === a.costId)?.staffName,
      a.amount,
      a.reason,
      a.settlementIds ? '单号 ' + a.settlementIds : '',
      a.createTime,
    ]),
  ]);
}
