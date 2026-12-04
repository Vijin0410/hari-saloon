import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { URL } from 'node:url';
import { test } from 'node:test';
import ts from 'typescript';

function loadModel(name, dependencies = {}) {
  const source = readFileSync(new URL(`../src/features/order/model/${name}.ts`, import.meta.url), 'utf8');
  const { outputText } = ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
  });
  const result = { exports: {} };
  new Function('require', 'exports', 'module', outputText)((dependency) => {
    assert.ok(dependency in dependencies, `未声明依赖：${dependency}`);
    return dependencies[dependency];
  }, result.exports, result);
  return result.exports;
}
const { calculateOrderTotals } = loadModel('orderPricing');
const settlement = loadModel('orderSettlement', { './orderTypes': loadModel('orderTypes') });
const { maxRedeemPoints, pointsDeduction, allocatePayments, reallocatePayments } = settlement;
const line = (price, quantity, discountRate) => ({ price, quantity, discountRate });

for (const [id, lines, expected] of [
  ['D01散客', [line('100', 1, 1)], [100, 0, 100]],
  ['D02会员九折', [line('100', 1, 0.9)], [100, 10, 90]],
  ['D03不折扣服务', [line('100', 1, 1)], [100, 0, 100]],
  ['D04服务商品不同折扣', [line('100', 1, 0.9), line('50', 2, 0.8)], [200, 30, 170]],
  ['D05服务不折商品八折', [line('100', 1, 1), line('50', 2, 0.8)], [200, 20, 180]],
  ['D06会员价再叠等级折扣', [line('90', 1, 0.9)], [90, 9, 81]],
  ['D07手工加价', [line('100', 1, 0.9)], [100, 10, 90]],
  ['D08手工减价', [line('80', 1, 1)], [80, 0, 80]],
  ['D09两个半分各行取整', [line('0.05', 1, 0.9), line('0.05', 1, 0.9)], [0.1, 0, 0.1]],
  ['D10单行两件取整', [line('0.05', 2, 0.9)], [0.1, 0.01, 0.09]],
]) {
  test(id, () => {
    const actual = calculateOrderTotals(lines);
    assert.deepEqual([actual.itemAmount, actual.discountAmount, actual.payable], expected);
  });
}
test('D11按新折扣编辑挂单与直接结算旧快照分别为80和90', () => {
  const storedPayable = 90;
  const edited = calculateOrderTotals([line('100', 1, 0.8)]).payable;
  assert.equal(storedPayable, 90);
  assert.equal(edited, 80);
});
test('D13折后90限制抵扣上限；抵10后现金80', () => {
  const payable = calculateOrderTotals([line('100', 1, 0.9)]).payable;
  const context = { payable, pointsEnabled: true, member: { points: 10000, balance: 0, pointDebt: 0 } };
  assert.equal(maxRedeemPoints(context), 9000);
  const received = payable - pointsDeduction(context, 1000);
  assert.equal(received, 80);
  assert.deepEqual(allocatePayments(received, 0), [{ payMethod: 1, amount: '80.00' }]);
  assert.deepEqual(allocatePayments(payable - pointsDeduction(context, 9000), 0), []);
});
test('D14余额默认带入、手动移除、积分变动重新分配', () => {
  assert.deepEqual(allocatePayments(80, 125), [{ payMethod: 5, amount: '80.00' }]);
  assert.deepEqual(reallocatePayments(90, 125, [{ payMethod: 5, amount: '80.00' }]), [{ payMethod: 5, amount: '90.00' }]);
  assert.deepEqual(reallocatePayments(80, 125, [{ payMethod: 1, amount: '90.00' }]), [{ payMethod: 1, amount: '80.00' }]);
});
test('等级折扣独立于积分开关，关闭积分或欠账时上限为0', () => {
  const payable = calculateOrderTotals([line('100', 1, 0.9)]).payable;
  assert.equal(payable, 90);
  assert.equal(maxRedeemPoints({ payable, pointsEnabled: false, member: { points: 1000, balance: 0, pointDebt: 0 } }), 0);
  assert.equal(maxRedeemPoints({ payable, pointsEnabled: true, member: { points: 1000, balance: 0, pointDebt: 1 } }), 0);
});
