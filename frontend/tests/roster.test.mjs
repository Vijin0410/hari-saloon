import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';
import { URL } from 'node:url';
import ts from 'typescript';

const source = readFileSync(
  new URL('../src/features/agenda/model/rosterSchemas.ts', import.meta.url),
  'utf8',
);
const { outputText } = ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
});
const result = { exports: {} };
import { createRequire } from 'node:module';
new Function('exports', 'require', outputText)(result.exports, createRequire(import.meta.url));

const { range, weekday, slide, plan, regular, rosterSchema } = result.exports;
const data = {
  today: '2026-12-21',
  entries: [{ staffId: '1', workDay: '2026-12-24', kind: 'LEAVE' }],
};
const rule = {
  mode: 'weekly',
  off: [1],
  anchor: '2026-12-21',
  staff: ['1', '2'],
  work: '2',
  rest: '1',
  early: regular(),
  late: { startAt: '12:00', endAt: '21:00' },
  stagger: true,
};
test('月历处理闰年、大小月和年界', () => {
  assert.deepEqual(
    ['2028-02', '2027-02', '2026-11', '2026-12'].map((m) => range(m).length),
    [29, 28, 30, 31],
  );
  assert.equal(slide('2026-12', 1), '2027-01');
  assert.equal(weekday('2026-12-21'), 0);
});
test('固定周二休息，保留历史和请假', () => {
  const { days, skipped } = plan(data, range('2026-12'), rule);
  assert.equal(days.length, 21);
  assert.equal(skipped, 1);
  assert.equal(days.filter((x) => x.kind === 'REST').length, 4);
  assert.ok(days.every((x) => x.workDay >= data.today));
});
test('周期错峰、轮换、隔月延续', () => {
  const { days } = plan(data, range('2026-12'), { ...rule, mode: 'cycle' });
  assert.deepEqual(
    days.slice(0, 6).map((x) => x.kind),
    ['SHIFT', 'SHIFT', 'SHIFT', 'REST', 'REST', 'SHIFT'],
  );
  const rotate = plan(data, range('2027-01'), { ...rule, mode: 'rotate' }).days;
  assert.equal(rotate[0].periods[0].startAt, '12:00');
  assert.equal(rotate[1].periods[0].startAt, '09:00');
});
test('拒绝重叠和逆序时段', () => {
  assert.equal(
    rosterSchema.safeParse({ staff: ['1'], kind: 'SHIFT', periods: [regular(), regular()] })
      .success,
    false,
  );
});
