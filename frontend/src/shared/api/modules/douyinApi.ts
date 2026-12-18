import { get, post } from '@/shared/api/client';
import type { PageData } from '@/types';
import type {
  Ticket,
  Line,
  Plan,
  Staff,
  Settlement,
  SyncResult,
} from '@/features/douyin/model/douyinSchemas';
const base = '/v1/douyin-vouchers';
export const douyinApi = {
  page: (storeId: string, pageNum: number) =>
    get<PageData<Ticket>>(base + '/page', { params: { storeId, pageNum, pageSize: 10 } }),
  prepare: (storeId: string, code: string) => post<Ticket[]>(base + '/prepare', { storeId, code }),
  options: (storeId: string) => get<Line[]>(base + '/options', { params: { storeId } }),
  credit: (id: string, data: { principal: string; gift: string }) =>
    post<Ticket>(base + '/' + id + '/credit', data),
  bind: (id: string, plan: Plan) => post<Ticket>(base + '/' + id + '/bind', plan),
  verify: (ticket: Ticket, staff: Staff) =>
    post<Ticket>(base + '/' + ticket.id + '/verify', {
      planId: ticket.planId,
      memberId: staff.memberId,
      staffId: staff.staffId,
      assistantId: staff.assistantId || null,
    }),
  probe: (storeId: string) => get<SyncResult>(base + '/probe', { params: { storeId } }),
  sync: (storeId: string, billDate: string) =>
    post<SyncResult>(base + '/sync', { storeId, billDate }),
  settle: (id: string, data: Settlement) => post<Ticket>(base + '/' + id + '/settle', data),
  cancel: (id: string, reason: string) => post<Ticket>(base + '/' + id + '/cancel', { reason }),
  check: (id: string) => post<Ticket>(base + '/' + id + '/check'),
};
