import { get, post } from '@/shared/api/client';
import type { Report } from '@/features/cost/model/costSchemas';
const base = '/v1/month-cost/';
export const costApi = {
  report: (storeId: string, period: string) =>
    get<Report>(base + 'report', { params: { storeId, period } }),
  add: (storeId: string, period: string, data: object) =>
    post<void>(base + 'add', { storeId, period, ...data }),
  mark: (storeId: string, period: string, id: string, action: 'paid' | 'void') =>
    post<void>(base + id + '/' + action, undefined, { params: { storeId, period } }),
};
