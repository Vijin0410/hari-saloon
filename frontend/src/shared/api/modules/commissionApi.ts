import { get, post } from '@/shared/api/client';
import type { EntityId } from '@/features/system/model/systemTypes';
import type {
  CommissionRecord,
  CommissionGroup,
  CommissionQuery,
  CommissionReport,
  CommissionRule,
  CommissionRulePayload,
} from '@/features/commission/model/commissionTypes';

function normalizeGroup(row: CommissionGroup): CommissionGroup {
  return {
    ...row,
    visits: Number(row.visits),
    recordCount: Number(row.recordCount),
    pendingCount: Number(row.pendingCount),
    unpricedCount: Number(row.unpricedCount),
  };
}
export const commissionApi = {
  rules(): Promise<CommissionRule[]> {
    return get('/v1/commissions/rules');
  },
  addRule(payload: CommissionRulePayload): Promise<EntityId> {
    return post('/v1/commissions/rules/add', payload);
  },
  publish(id: EntityId): Promise<void> {
    return post(`/v1/commissions/rules/${id}/publish`, {});
  },
  async report(params: CommissionQuery): Promise<CommissionReport> {
    const data = await get<CommissionReport>('/v1/commissions/report', { params });
    // 框架将Long序列化为字符串；数量用于分页，ID仍保持字符串精度。
    return {
      ...data,
      visits: Number(data.visits),
      total: Number(data.total),
      pendingCount: Number(data.pendingCount),
      unpricedCount: Number(data.unpricedCount),
      sources: data.sources.map(normalizeGroup),
      trend: data.trend.map(normalizeGroup),
      staff: data.staff.map(normalizeGroup),
    };
  },
  export(params: CommissionQuery): Promise<CommissionRecord[]> {
    return get('/v1/commissions/export', { params });
  },
  detail(id: EntityId): Promise<CommissionRecord> {
    return get(`/v1/commissions/${id}/detail`);
  },
  resolve(
    id: EntityId,
    payload: { staffId: string; amount: string; reason: string },
  ): Promise<void> {
    return post(`/v1/commissions/${id}/resolve`, payload);
  },
  confirm(id: EntityId): Promise<void> {
    return post(`/v1/commissions/${id}/confirm`, {});
  },
  settle(payload: { storeId: EntityId; period: string; reason: string }): Promise<EntityId> {
    return post('/v1/commissions/settlements/add', payload);
  },
};
