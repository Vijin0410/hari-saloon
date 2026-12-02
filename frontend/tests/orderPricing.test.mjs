import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';
import { URL } from 'node:url';
import ts from 'typescript';
import { z } from 'zod';

function loadModel(path, dependencies = {}) {
  const source = readFileSync(new URL(`../src/features/${path}.ts`, import.meta.url), 'utf8');
  const { outputText } = ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
  });
  const result = { exports: {} };
  new Function('require', 'exports', 'module', outputText)((name) => {
    assert.ok(name in dependencies, `未声明依赖：${name}`);
    return dependencies[name];
  }, result.exports, result);
  return result.exports;
}
const pricing = loadModel('order/model/orderPricing');
const schemas = loadModel('order/model/orderSchemas', { zod: { z }, './orderSettlement': {} });
const memberSchemas = loadModel('member/model/memberSchemas', {
  zod: { z }, './memberCardTemplates': { CARD_TEMPLATE_KEYS: ['auto', 'lilac'] },
});

for (const [name, price, rate, gross, discount, due] of [
  ['散客加价', 100, 1, 100, 0, 100],
  ['散客减价', 80, 1, 80, 0, 80],
  ['会员普通折扣', 100, 0.9, 100, 10, 90],
  ['手工加价叠等级折扣', 100, 0.9, 100, 10, 90],
  ['服务已有会员价', 90, 0.9, 90, 9, 81],
]) test(name, () => {
  assert.deepEqual(pricing.calculateOrderTotals([{ price, quantity: 1, discountRate: rate }]), {
    itemAmount: gross, discountAmount: discount, payable: due,
  });
});

test('服务商品不同折扣、不折行、多件、逐行分币', () => {
  assert.deepEqual(pricing.calculateOrderTotals([
    { price: '0.05', quantity: 3, discountRate: 0.9 },
    { price: '0.07', quantity: 2, discountRate: 0.8 },
    { price: '0.11', quantity: 2, discountRate: 1 },
  ]), { itemAmount: 0.51, discountAmount: 0.04, payable: 0.47 });
  assert.equal(pricing.lineSubtotal({ price: 0.25, quantity: 1, discountRate: 0.58 }), 0.15);
  assert.equal(pricing.lineSubtotal({ price: 0.05, quantity: 1, discountRate: 0.9 }), 0.05);
});

test('历史0折扣仍按不折处理', () => {
  assert.equal(pricing.effectiveDiscountRate(0), 1);
  assert.equal(pricing.lineSubtotal({ price: 100, quantity: 1, discountRate: 0 }), 100);
});

test('单价拒绝超过两位小数和非金额请求，允许输入中间态', () => {
  for (const value of ['1.005', '-1', '1e2', '1000000000', '', '1.'])
    assert.equal(schemas.orderPriceSchema.safeParse(value).success, false, value);
  for (const value of ['0', '0.01', '999999999.99'])
    assert.equal(schemas.orderPriceSchema.safeParse(value).success, true, value);
  assert.equal(pricing.MONEY_TEXT_RE.test('1.'), true);
});

test('等级前端校验拒绝负数、超过1、超过两位小数，保留0的不折语义', () => {
  const base = { cardTemplate: 'auto', levelType: 'REGULAR', name: '九折', levelNo: '1', status: 1 };
  for (const value of ['-0.1', '1.01', '0.999']) {
    assert.equal(memberSchemas.memberLevelFormSchema.safeParse({ ...base, serviceDiscount: value }).success, false);
    assert.equal(memberSchemas.memberLevelFormSchema.safeParse({ ...base, goodsDiscount: value }).success, false);
  }
  for (const value of ['0', '1', '0.9', ''])
    assert.equal(memberSchemas.memberLevelFormSchema.safeParse({ ...base, serviceDiscount: value, goodsDiscount: value }).success, true);
});
