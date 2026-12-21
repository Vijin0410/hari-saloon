import { z } from 'zod';
export interface Entry {
  id: string;
  staffId: string;
  staffName: string;
  serviceId: string;
  serviceName: string;
  guest: string;
  phone: string;
  startAt: string;
  endAt: string;
  walkIn: boolean;
  cancelReason?: string;
  kind: string;
  state: string;
  message: string;
  version: number;
}
interface Option {
  id: string;
  name: string;
  duration?: number;
}
export interface Agenda {
  duration: number;
  reception: {
    staffId: string;
    name: string;
    count: number;
    lastStart?: string;
    startAt: string;
    endAt: string;
  }[];
  staff: Option[];
  services: Option[];
  entries: Entry[];
  notices: Entry[];
  slots: Record<string, string[]>;
}
export type Action =
  'walk-in' | 'shift' | 'book' | 'move' | 'remove' | 'cancel' | 'done' | 'contacted';
export interface Edit {
  action: Action;
  row?: Entry;
  staffId?: string;
  startAt?: string;
}
const time = z.string().regex(/^([01]\d|2[0-3]):[0-5]\d$/, '请选择时间');
export const agendaSchema = (action: Action) =>
  z
    .object({
      staffId: z.string().min(1, '请选择员工'),
      startAt: time,
      endAt: action === 'shift' ? time : z.string(),
      workDay: z.iso.date('请选择日期'),
      guest:
        action === 'book'
          ? z.string().trim().min(1, '请填写顾客称呼').max(40, '称呼不超过40字')
          : z.string(),
      phone: action === 'book' ? z.string().regex(/^1[3-9]\d{9}$/, '手机号格式不正确') : z.string(),
      reason:
        action === 'move' || action === 'cancel'
          ? z.string().trim().min(1, '请填写原因').max(120, '原因不超过120字')
          : z.string(),
    })
    .refine((v) => action !== 'shift' || v.startAt < v.endAt, {
      message: '结束时间须晚于开始时间',
      path: ['endAt'],
    });
