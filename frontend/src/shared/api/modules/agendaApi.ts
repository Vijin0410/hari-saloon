import type { Roster, Change } from '@/features/agenda/model/rosterSchemas';
import { get, post } from '@/shared/api/client';
import type { Agenda, Edit } from '@/features/agenda/model/agendaSchemas';
const base = '/v1/agenda/';
export const agendaApi = {
  month: (storeId: string, month: string) =>
    get<Roster>(base + 'month', { params: { storeId, date: month + '-01' } }),
  roster: (storeId: string, days: Change[]) => post<void>(base + 'roster/add', { storeId, days }),
  day: (storeId: string, workDay: string, serviceId?: string, excludeId?: string) =>
    get<Agenda>(base + 'day', {
      params: { storeId, workDay, serviceId: serviceId || undefined, excludeId },
    }),
  save: ({ row, action }: Edit, storeId: string, data: object) =>
    row
      ? post<void>(base + row.id + '/' + action, data, { params: { storeId } })
      : post<void>(base + action + '/add', { storeId, ...data }),
};
