import type { Entry } from './agendaSchemas';

export function finish(start: string, duration: number) {
  const [h, m] = start.split(':').map(Number);
  const total = h * 60 + m + duration;
  return [Math.floor(total / 60), total % 60].map((n) => String(n).padStart(2, '0')).join(':');
}

export function gaps(entries: Entry[], staffId: string, from: string) {
  const rows = entries
    .filter((r) => r.staffId === staffId && r.state !== 'CANCELLED')
    .sort((a, b) => a.startAt.localeCompare(b.startAt));
  const busy = rows.filter((r) => r.kind === 'BOOK');
  const free: string[] = [];
  for (const shift of rows.filter((r) => r.kind === 'SHIFT')) {
    let cursor = shift.startAt > from ? shift.startAt : from;
    for (const booking of busy) {
      if (booking.endAt <= cursor || booking.startAt >= shift.endAt) continue;
      if (booking.startAt > cursor) free.push(cursor + '–' + booking.startAt);
      cursor = booking.endAt;
    }
    if (cursor < shift.endAt) free.push(cursor + '–' + shift.endAt);
  }
  return free;
}
