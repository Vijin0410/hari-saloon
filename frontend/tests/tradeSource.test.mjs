import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';
import { URL } from 'node:url';
import ts from 'typescript';

const source = readFileSync(new URL('../src/shared/lib/tradeSource.ts', import.meta.url), 'utf8');
const { outputText } = ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
});
const result = { exports: {} };
new Function('exports', outputText)(result.exports);
test('渠道订单、充值及撤销单号标记，普通订单及未知来源不猜测', () => {
  const { tradeSource } = result.exports;
  for (const id of ['DY2133830848460627969', 'DR1', 'DYC9']) assert.equal(tradeSource(id), '抖音');
  assert.equal(tradeSource('MT123'), '美团');
  for (const id of [undefined, 'SO123', 'DY', 'DYNAMIC', 'ABC']) assert.equal(tradeSource(id), null);
});
