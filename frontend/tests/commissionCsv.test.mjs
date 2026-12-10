import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { URL } from 'node:url';
import { test } from 'node:test';
import ts from 'typescript';

const source = readFileSync(new URL('../src/features/commission/model/commissionCsv.ts', import.meta.url), 'utf8');
const { outputText } = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } });
const result = { exports: {} };
new Function('exports', 'module', outputText)(result.exports, result);
const { commissionCsv } = result.exports;
const row = { staffName: '员工', businessDate: '2026-12-07', period: '2026-12', sourceType: 'SERVICE', sourceNo: 'SO1', itemName: '剪发', staffRole: 'MAIN', faceAmount: -30, laborBasis: -30, netBasis: null, share: 1, commissionAmount: -6, ruleVersion: 1, direction: 'REFUND', status: 'PENDING' };

test('退款负金额保留数字，未知金额与零分开，全部行均导出', () => {
  const csv = commissionCsv([row, { ...row, commissionAmount: null }, { ...row, commissionAmount: 0 }]);
  assert.ok(csv.startsWith('\ufeff'));
  assert.equal(csv.split('\r\n').length, 4);
  assert.ok(csv.includes('"-30","-30","待确认","1","-6"'));
  assert.ok(csv.includes('"1","待确认","1"'));
  assert.ok(csv.includes('"1","0","1"'));
});
test('文本公式及引号转义，不改动数值', () => {
  const csv = commissionCsv([{ ...row, staffName: ' =HYPERLINK("test")', itemName: '洗,剪"吹' }]);
  assert.ok(csv.includes('"\' =HYPERLINK(""test"")"'));
  assert.ok(csv.includes('"洗,剪""吹"'));
  assert.ok(csv.includes('"-6"'));
});
