export interface ReconStatementLine {
  id: string;
  transactionId: string;
  outTradeNo: string;
  payRecordId?: string;
  amount: number;
  merchantGrossAmount?: number;
  feeAmount?: number;
  merchantAmount?: number;
  matchStatus: 'UNMATCHED' | 'MATCHED' | 'EXCEPTION';
  differenceReason?: string;
}
export interface ReconStatement {
  id: string;
  storeId: string;
  channel: string;
  merchantAccountId: string;
  statementDate: string;
  statementNo: string;
  status: string;
  totalCount: number;
  matchedCount: number;
  exceptionCount: number;
  totalAmount: number;
  platformSettleAmount?: number;
  bankSettleAmount?: number;
  lines?: ReconStatementLine[];
}
export interface ReconcilePaymentPayload {
  merchantAccountId: string;
  transactionId: string;
  merchantGrossAmount: number;
  feeAmount: number;
  merchantAmount: number;
  settleDate?: string;
  statementBatchId?: string;
  reason: string;
  evidenceReference: string;
}
