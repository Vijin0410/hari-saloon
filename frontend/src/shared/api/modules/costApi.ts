import { get, post } from '@/shared/api/client';
import type {
  Report,
  Overview,
  MySalary,
  AdjustmentValues,
  SalaryProfile,
  ProfileValues,
  AllocationRequest,
  CostShare,
} from '@/features/cost/model/costSchemas';
const base = '/v1/month-cost/';
export const costApi = {
  preview: (payload: AllocationRequest) => post<CostShare[]>(base + 'allocations/preview', payload),
  allocate: (payload: AllocationRequest) => post<void>(base + 'allocations/add', payload),
  voidAllocation: (storeId: string, period: string, id: string) =>
    post<void>(base + 'allocations/' + id + '/void', undefined, { params: { storeId, period } }),
  profiles: (storeId: string, staffId: string) =>
    get<SalaryProfile[]>(base + 'profiles', { params: { storeId, staffId } }),
  createProfile: (storeId: string, staffId: string, values: ProfileValues) =>
    post<void>(base + 'profiles/add', { storeId, staffId, ...values }),
  voidProfile: (storeId: string, staffId: string, id: string) =>
    post<void>(base + 'profiles/' + id + '/void', undefined, { params: { storeId, staffId } }),
  overview: (period: string) => get<Overview>(base + 'overview', { params: { period } }),
  report: (storeId: string, period: string) =>
    get<Report>(base + 'report', { params: { storeId, period } }),
  add: (storeId: string, period: string, data: object) =>
    post<void>(base + 'add', { storeId, period, ...data }),
  mark: (storeId: string, period: string, id: string, action: 'paid' | 'void') =>
    post<void>(base + id + '/' + action, undefined, { params: { storeId, period } }),
  snapshot: (storeId: string, period: string, id: string) =>
    get<Report>(base + 'close/' + id + '/detail', { params: { storeId, period } }),
  submit: (storeId: string, period: string, reason: string) =>
    post<void>(base + 'close/submit', { reason }, { params: { storeId, period } }),
  review: (
    storeId: string,
    period: string,
    id: string,
    action: 'approve' | 'return',
    reason: string,
  ) => post<void>(base + 'close/' + id + '/' + action, { reason }, { params: { storeId, period } }),
  adjust: (storeId: string, period: string, values: AdjustmentValues, costId?: string) =>
    post<void>(base + 'adjustments/add', { ...values, costId }, { params: { storeId, period } }),
  resolve: (storeId: string, period: string, id: string, reason: string) =>
    post<void>(base + 'issues/' + id + '/resolve', { reason }, { params: { storeId, period } }),
  salaries: (period: string) => get<MySalary[]>('/v1/my-work/salaries', { params: { period } }),
  issue: (storeId: string, period: string, id: string, reason: string) =>
    post<void>(
      '/v1/my-work/salaries/' + id + '/issues/add',
      { reason },
      { params: { storeId, period } },
    ),
};
