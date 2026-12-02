import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';
import { URL } from 'node:url';
import ts from 'typescript';

const source = readFileSync(new URL('../src/features/order/model/orderPending.ts', import.meta.url), 'utf8');
const { outputText } = ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
});
const result = { exports: {} };
new Function('exports', outputText)(result.exports);
const { isPendingExpired, nextPendingExpiry } = result.exports;
const timestamp = (hour, minute = 0, second = 0) => new Date(2026, 11, 2, hour, minute, second).getTime();
const guest = (time) => ({ guestPendingExpireTime: `2026-12-02 ${time}` });

test('散客挂单在到期前一毫秒仍有效，到期瞬间失效', () => {
  const order = guest('13:15:00');
  assert.equal(isPendingExpired(order, timestamp(13, 15) - 1), false);
  assert.equal(isPendingExpired(order, timestamp(13, 15)), true);
  assert.equal(isPendingExpired(order, timestamp(13, 15) + 1), true);
});

test('会员挂单没有散客期限，不因停留时间而失效', () => {
  assert.equal(isPendingExpired({}, timestamp(23, 59)), false);
  assert.equal(nextPendingExpiry([{}, {}], timestamp(10)), null);
});

test('下一次唤醒取最早未到期项，跳过会员及已经过期的记录', () => {
  const orders = [{}, guest('14:00:00'), guest('12:00:00'), guest('13:15:00')];
  assert.equal(nextPendingExpiry(orders, timestamp(13)), timestamp(13, 15));
  assert.equal(nextPendingExpiry(orders, timestamp(13, 15)), timestamp(14));
  assert.equal(nextPendingExpiry(orders, timestamp(14)), null);
  assert.equal(nextPendingExpiry([], timestamp(13)), null);
});

test('页面从后台恢复后按当前时间一次性移除所有超时挂单', () => {
  const orders = [guest('13:00:00'), {}, guest('13:30:00'), guest('15:00:00')];
  assert.deepEqual(orders.filter((order) => !isPendingExpired(order, timestamp(14))), [{}, guest('15:00:00')]);
  assert.equal(nextPendingExpiry(orders, timestamp(14)), timestamp(15));
});
