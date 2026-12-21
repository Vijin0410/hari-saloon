export type Source = 'SERVICE' | 'GOODS' | 'RECHARGE';
export interface WorkRecord {
  rowKey: string;
  businessDate: string;
  paidTime?: string;
  storeName: string;
  sourceType: Source;
  sourceNo: string;
  itemName: string;
  staffRole: string;
  quantity?: number;
  amount?: number;
  commissionAmount?: number;
  status: string;
  direction: string;
}
export interface WorkDay {
  businessDate: string;
  serviceCount: string;
  goodsCount: string;
  rechargeAmount: number;
  commissionAmount: number;
  unpricedCount: string;
}
export interface WorkReport {
  visits: string;
  averageTicket?: number;
  trend: WorkDay[];
  serviceCount: string;
  assistantCount: string;
  goodsCount: string;
  goodsAmount: number;
  rechargeCount: string;
  rechargeAmount: number;
  commissionAmount: number;
  serviceCommission: number;
  goodsCommission: number;
  rechargeCommission: number;
  settledAmount: number;
  refundAmount: number;
  unpricedCount: string;
  total: string;
  records: WorkRecord[];
}
