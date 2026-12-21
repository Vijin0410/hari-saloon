import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';
import { URL } from 'node:url';
import ts from 'typescript';

const source = readFileSync(
  new URL('../src/features/agenda/model/availability.ts', import.meta.url),
  'utf8',
);
const { outputText } = ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
});
const result = { exports: {} };
new Function('exports', outputText)(result.exports);
test('改期释放未重叠区间，取消不占用，午休不合并', () => {
  const { gaps, finish } = result.exports;
  const row = (kind, startAt, endAt, state = 'ACTIVE') => ({
    kind,
    startAt,
    endAt,
    state,
    staffId: '1',
  });
  const entries = [
    row('SHIFT', '09:00', '12:00'),
    row('SHIFT', '13:00', '18:00'),
    row('BOOK', '10:15', '11:00'),
    row('BOOK', '10:00', '10:45', 'CANCELLED'),
  ];
  assert.deepEqual(gaps(entries, '1', '10:00'), ['10:00–10:15', '11:00–12:00', '13:00–18:00']);
  assert.equal(finish('10:15', 45), '11:00');
});
