import { get, post } from '@/shared/api/client';
import type { EntityId } from '@/features/system/model/systemTypes';
import type { CommissionReport, CommissionRule, CommissionRulePayload } from '@/features/commission/model/commissionTypes';
export const commissionApi = {
  rules(): Promise<CommissionRule[]> { return get('/v1/commissions/rules'); },
  addRule(payload: CommissionRulePayload): Promise<EntityId> { return post('/v1/commissions/rules/add', payload); },
  publish(id: EntityId): Promise<void> { return post(`/v1/commissions/rules/${id}/publish`, {}); },
  report(params: { storeId?: EntityId; period?: string; sourceType?: string }): Promise<CommissionReport> { return get('/v1/commissions/report', { params }); },
  confirm(id: EntityId): Promise<void> { return post(`/v1/commissions/${id}/confirm`, {}); },
  settle(payload: { storeId: EntityId; period: string; reason: string }): Promise<EntityId> { return post('/v1/commissions/settlements/add', payload); },
};
