import { get, post } from '@/shared/api/client';
import type { PageData } from '@/types';
import type { Ticket } from '@/features/douyin/model/douyinSchemas';
const base = '/v1/douyin-vouchers';
export const douyinApi = {
  page: (storeId: string, pageNum: number) =>
    get<PageData<Ticket>>(base + '/page', { params: { storeId, pageNum, pageSize: 10 } }),
  prepare: (storeId: string, code: string) => post<Ticket[]>(base + '/prepare', { storeId, code }),
  verify: (id: string) => post<Ticket>(base + '/' + id + '/verify'),
  cancel: (id: string, reason: string) => post<Ticket>(base + '/' + id + '/cancel', { reason }),
  check: (id: string) => post<Ticket>(base + '/' + id + '/check'),
};
