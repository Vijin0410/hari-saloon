import type { EntityId } from '@/features/system/model/systemTypes';
export interface CommissionRule {
  id: EntityId; name: string; storeId?: EntityId; sourceType: string; mode: string; basis: string;
  staffId?: EntityId; itemId?: EntityId; rate?: number; fixedAmount?: number; assistantShare: number;
  refundClawback: number; startDate: string; endDate?: string; status: string; versionNo: number;
}
export interface CommissionRulePayload {
  name: string; storeId?: EntityId; sourceType: string; mode: string; basis: string;
  rate?: number; fixedAmount?: number; assistantShare: number; refundClawback: number; startDate: string;
}
export interface CommissionRecord {
  id: EntityId; storeId: EntityId; staffId?: EntityId; staffName: string; sourceType: string; sourceId: EntityId;
  sourceNo: string; sourceItemId: EntityId; itemName: string; staffRole: string; faceAmount: number;
  laborBasis: number; netBasis?: number; ruleId?: EntityId; ruleVersion?: number; share: number;
  commissionAmount?: number; businessDate: string; period: string; status: string; direction: string;
  originalRecordId?: EntityId; refundId?: EntityId; settlementId?: EntityId; reason?: string;
}
export interface CommissionReport {
  records: CommissionRecord[]; faceAmount: number; commissionAmount: number; pendingCount: number; settledAmount: number;
}
