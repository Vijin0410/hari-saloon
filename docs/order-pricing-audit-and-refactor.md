# 收银金额口径审查与改造执行单

编写日期：2026-12-02。工作区：`H:\ownProject\hair-salon`。

状态：**2026-12-02 已完成本轮金额口径改造、历史只读查询验证、数据库回归及前端组件视觉验收。现有业务进程未重启，COMMENT 迁移未在业务库执行；实际结果与部署边界见第7节。**

## 1. 结论与本次范围

确实存在逻辑缺陷：`discountAmount` 混合了手工调价差额和会员等级折扣，却被接口、页面称为“会员折扣优惠”。问题不只在页面文案，订单头的计算口径已经混用两种基数。

三笔被反馈订单的应收、实收和支付明细都是 100 元，与测试提交的收银单价一致。没有证据表明它们少收或多记了一次支付；但不能据此宣称会员优惠、退款、提成等所有分支均正确。

本执行单目标：修复金额语义、前后端计算和历史展示，补充回归；保持已有支付、退款、积分兑换和资金归属规则。会员等级优惠的完整业务验收见 `docs/member-discount-simulation-plan.md`，建议随后执行。

本轮不引入完整营销引擎，不重构全站 UI，不重置数据库，不回写已支付订单的成交及资金事实。

## 2. 已确认的证据

### 2.1 三笔订单

2026-12-02 再次以只读事务核查本机开发库，数据如下：

| 订单号 | 顾客 | `item_amount` | `discount_amount` | `payable_amount` | 积分金额 | `received_amount` |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| SO261201140314543 | 散客 | 60.00 | -40.00 | 100.00 | 0.00 | 100.00 |
| SO261201140315030 | 散客 | 60.00 | -40.00 | 100.00 | 0.00 | 100.00 |
| SO261201140315051 | 散客 | 60.00 | -40.00 | 100.00 | 0.00 | 100.00 |

对应行快照：`unit_price=60`、`price=100`、`quantity=1`、`discount_rate=1`、`subtotal=100`。这三笔是 `ProductionSimulation#channelScenarios` 的模拟平台支付场景：选择标准价 60 元的服务，显式以 100 元开单，用于校验支付和手续费。

### 2.2 根因路径

- `OrderServiceImpl#buildItems`：`unitPrice` 取服务会员价/标准价或商品销售价；`price` 取收银提交的实际单价；`subtotal=price×quantity×discountRate`。
- `OrderServiceImpl#buildOrder`：`itemAmount=Σ(unitPrice×quantity)`，`discountAmount=itemAmount-Σsubtotal`。手工调高单价时，因此产生“负会员优惠”；调低单价时，也会把手工减价冒充会员优惠。
- `CashierWorkbench` 的 `totals` 存在同样的计算，需同步修复。
- `OrderDetailDrawer` 显示“原价合计”“会员折扣优惠”，`OrderRecords` 显示“原价”“优惠”，掩盖了基数不同。
- `savePending/updatePending` 当前各构建两次明细，订单头计算和实际保存行不是同一份对象列表；应在局部修复时改成构建一次并复用。

### 2.3 当前统计到底是否已经扣了优惠

以正常直接收款场景为例：

```text
服务标准价100，采用收银单价100，等级9折，使用1000积分抵10元：
行小计/折后应付 = 100 × 0.90 = 90
实收面额 = 90 - 10 = 80
```

`calcPay` 读取保存的 `payableAmount`，只再扣积分；`settle` 把结果保存为 `receivedAmount`。

| 当前指标 | 当前主要来源 | 如何理解 |
| --- | --- | --- |
| 折后应付 `payableAmount` | 行 `subtotal` 之和 | 已扣等级折扣，尚未扣积分 |
| 实收 `receivedAmount` | 折后应付减积分 | 含余额支付；不是全部都是新收现金 |
| 财务 `consumptionAmount` | 成功订单的 `received_amount` | 本例为80，不能再减等级优惠10 |
| 财务 `faceAmount` | `received_amount+point_deduct_amount` | 本例为90；是折后、积分前面额，不是标准标价100 |
| 费前收入 `grossRevenue` | 外部商家费前金额＋核销本金，扣对应退款 | 本例现金支付为80；赠送余额、积分不重复作收入 |
| 费后收入 | 外部净额＋核销本金净值，扣对应退款 | 未知渠道费用保留待确认，不当作零手续费 |
| 默认劳动提成基数 | 订单行 `subtotal` | 本例为90；不再扣积分10，也不还原为100 |
| 消费赠送积分、累计消费增量 | `receivedAmount` 及积分倍率 | 本例倍率1.2时赠96分，累计消费增加80；退款按既有独立规则审查 |

来源：`OrderServiceImpl#calcPay/settle`、`FinanceMapper.xml#ledgerCte/summary`、`CommissionServiceImpl#accrueOrder`。

因此应区分两点：**优惠会合理改变成交和统计结果；当前没有证据表明财报会再次扣等级优惠。** 现有无折扣测试不能证明优惠组合链路已验收。

## 3. 本轮采用的金额契约

采用最小改造：沿用现有行快照，把订单 `itemAmount` 明确为“折前金额（收银单价合计）”，使 `discountAmount` 专指等级折扣。API 字段名先保留，更新中文含义和所有调用处。不要继续把它叫标准“原价”。

| 字段/派生量 | 本轮定义 |
| --- | --- |
| `unitPrice` | 下单时默认基准单价，服务可能已经是会员价；保留现状及历史快照 |
| `price` | 收银确认的等级折扣前单价，允许手工调高或调低 |
| 行折前金额 | `price×quantity`，单价以分为最小有效单位 |
| `subtotal` | 每行 `price×quantity×有效等级折扣率`，逐行 HALF_UP 保留两位 |
| `itemAmount` | 所有行折前金额之和，页面称“折前金额” |
| `discountAmount` | `Σ(price×quantity-subtotal)`，页面称“等级折扣优惠” |
| 手工调价差额 | `Σ((price-unitPrice)×quantity)`，正数加价、负数减价；只用于解释，不再次参与应收扣加 |
| `payableAmount` | `Σsubtotal=itemAmount-discountAmount` |
| `receivedAmount` | `payableAmount-pointDeductAmount`，与非积分支付明细之和相等 |

有效等级折扣率为1时，无论怎样手工改价，等级优惠都为0。散客行正常情况下恒为1。

`unitPrice` 已可能是会员价，不能据此声称拆出了“标准价到会员价”的优惠。本轮只保证基准价、收银价、等级折扣、积分四者可解释；完整标准价/会员价/营销价快照属于后续扩展，不在本任务新增一组数据库字段。

折扣范围必须核查：现有 `rowRate` 将 null、0或负数按1处理，表单又缺少数值范围校验。至少阻止新增负数和大于1的折扣，前后端规则一致；历史0按既有规则视为不折，本轮不把0突然改成免费。若发现无效历史折扣，不用取绝对值或强制截零掩盖，纳入异常清单。

### 3.1 必须通过的手算案例

以下均为一行、数量1；积分固定100分=1元。

| 场景 | 基准单价 | 收银单价 | 等级折扣 | 新折前金额 | 新等级优惠 | 折后应付 | 积分金额 | 实收 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 散客手工加价 | 60 | 100 | 1 | 100 | 0 | 100 | 0 | 100 |
| 散客手工减价 | 100 | 80 | 1 | 80 | 0 | 80 | 0 | 80 |
| 会员普通折扣 | 100 | 100 | 0.9 | 100 | 10 | 90 | 0 | 90 |
| 手工加价叠加等级折扣 | 60 | 100 | 0.9 | 100 | 10 | 90 | 10 | 80 |
| 服务已有会员价 | 90 | 90 | 0.9 | 90 | 9 | 81 | 0 | 81 |

最后一行假定服务标准价100、会员价90；现状支持会员价再叠等级折扣，本轮保留该业务规则。若不允许叠加，需要另行明确业务变更，不能借此次修复静默改变。

## 4. 执行步骤

### A1. 复核与失败用例

1. 阅读根 `AGENTS.md`，先看 `git status`。现有模拟器和评估文档可能尚未跟踪，属于已有工作，不能清除或覆盖。
2. 用搜索定位上述函数及全部金额字段调用，不依赖本文行号。用配置解析器读取本机数据库配置，核查用只读事务，不输出密码或本地账号文件。
3. 在随机临时 schema 新增 `OrderPricingIntegrationTest`，先复现散客加价出现负会员优惠、减价冒充会员优惠；测试必须调用真实保存、查询、支付服务，不只测试一个复制的公式。

### A2. 后端与元数据

1. 在现有 `OrderServiceImpl` 内局部统一行、头计算，不引入新的价格策略框架。
2. `savePending/updatePending` 一次构建明细，再用同一列表推导头及落库；保留原事务、租户/门店校验和扫码中禁改单逻辑。
3. `itemAmount` 改按 `price×quantity` 求和，`discountAmount` 仅求等级折扣差额。不通过 `max(0,旧优惠)` 修补，因为那仍保留了不一致的金额等式。
4. `price` 的金额精度与取整规则统一：前后端均拒绝超过两位小数的请求，服务端补充对应校验；避免单价和头、行分别取整导致差分。行折扣计算仍逐行HALF_UP保留两位。
5. 同步 `SalonOrder`、相关 VO 的 Javadoc、`@Schema` 和 `schema.sql` 中字段 COMMENT；存量库提供幂等 COMMENT 迁移脚本。纯 COMMENT 迁移不改资金数据，本轮不自动在当前业务库执行。
6. 不改 `receivedAmount`、退款额度、积分兑换比例或提成劳动基数来迎合页面显示。

### A3. 前端

遵守 `.claude/skills/react-solo-architect/SKILL.md`，复用当前组件和布局。

- `CashierWorkbench`：汇总按收银价计算折前额和等级优惠；保持行小计与服务端一致。
- `OrderRecords/OrderDetailDrawer`：统一“折前金额”“等级折扣优惠”“折后应付”“积分抵扣”“实收”的含义；有必要时在明细显示基准价、收银价及带符号的手工调价说明。
- 手工调价说明由两种已有单价快照推导，不重复加减应付；散客不得标成享受等级优惠。
- `orderTypes.ts`、表单校验及测试同步；不用当前服务价格或当前会员等级重新计算历史已支付订单。
- 可抽出一个小的前端金额纯函数供当前页面与 Node 测试复用，不新引入依赖。

### A4. 历史三笔订单如何展示

**不能只修新单后宣称反馈问题已解决。** 本轮采用历史读模型修复，避免回写已支付金额和已结算记录：

1. 在 `SalonOrderMapper.xml` 的分页/详情共同查询片段，按 `tenant_id+order_id` 聚合未删除行的 `price×quantity` 和 `subtotal`；对查询范围评估性能，禁止逐订单再查一次数据库。
2. 只有行快照完整且有效、行小计合计等于订单已保存 `payable_amount` 时，才从行快照派生返回的 `itemAmount/discountAmount`；分页和详情同口径。保留数据库原字段作为原始证据。
3. 行缺失、非法折扣、行头金额不符时不擅自修正成交事实。返回明确的“历史金额待核对”标志（可新增 VO 布尔字段及前端类型，无需新增表字段），相关位置不要把不可确认的数值称为真实会员优惠。
4. 三笔样本应返回折前金额100、等级优惠0、应付100、实收100；原 `unitPrice=60/price=100` 仍可追溯。数据库原头、支付、退款、批次、提成及日结快照不应变化。
5. 直查数据库旧字段的外部报表若存在，需要显式说明其仍为旧语义；本任务保证应用查询一致，不暗中全库迁移。

若后续确需物理修复旧头，只能另做含租户白名单、快照校验、前后备份、事务及回滚条件的迁移；不能凭今天的服务价格重建历史。

### A5. 测试与验收

必测：上述五个手算案例、多行多件及分币、商品/服务不同折扣、不参与折扣、修改挂单、重复支付、支付金额不匹配拒绝、历史头异常但行完整、历史行不完整、分页与详情一致、租户隔离。

金额语义修复对同一笔输入的 `subtotal/payable/received/积分/支付分配/财务/提成` 应不产生变化；改变的只有折前额、纯等级优惠和解释字段。用修改前保存的值做非回归对比，不能把新接口读数反作预期。

运行前检查 `java -version`、`mvn -version`，项目要求 Java17。已有数据库测试依赖 `SALON_TEST_DB_URL/USER/PASSWORD`，缺失时可能被 Assume 跳过，**BUILD SUCCESS 不等于数据库回归通过**。可在根目录使用下列 PowerShell 命令，将当前本机 profile 配置仅传给测试子进程：

```powershell
@'
from pathlib import Path
from urllib.parse import urlsplit
import os, subprocess, yaml
r = Path('hair-salon-boot/src/main/resources')
p = yaml.safe_load((r/'application.yml').read_text(encoding='utf-8'))['spring']['profiles']['active']
c = yaml.safe_load((r/f'application-{p}.yml').read_text(encoding='utf-8'))['spring']['datasource']
assert urlsplit(c['url'].removeprefix('jdbc:')).hostname in {'localhost','127.0.0.1','::1'}
env = os.environ.copy()
env.update(SALON_TEST_DB_URL=c['url'], SALON_TEST_DB_USER=str(c['username']), SALON_TEST_DB_PASSWORD=str(c['password']))
raise SystemExit(subprocess.run(['mvn.cmd','-q','-pl','hair-salon-service','-am','test'], env=env).returncode)
'@ | python -
```

先确认新增及相关集成测试只在随机临时 schema 写入，不能连接 public 做 TRUNCATE。核对 surefire XML 的实际执行数、失败、错误、跳过；记录新增用例确实执行。

```powershell
Push-Location frontend
node --test tests/orderSettlement.test.mjs
# 若新增 orderPricing.test.mjs，同样以 node --test 显式执行
npm run build
npm run lint
Pop-Location
python scripts/sync_init_data.py --check
git diff --check
```

视觉验收至少查看散客加价、会员折扣叠积分、历史三笔订单；验证当前前后端运行版本确实包含修复，不以旧进程页面当作新代码结果。

## 5. 完成定义与交付物

- [x] 根因、变更文件、前后金额契约和历史处理均有说明。
- [x] 三笔原反馈订单在新读模型及当前源码组件中不再显示负会员优惠，并保留原始支付事实（现有业务进程部署见7.6）。
- [x] 散客减价也不再被当成会员优惠；正常会员折扣未被消除。
- [x] 新订单头、行和支付守恒；分页/详情/收银台术语与数字一致。
- [x] 数据库回归真实执行，前端测试/build/lint通过；未执行项明确记录。
- [x] 未重置当前数据、未改变原日结/提成结算，未输出或提交凭证。
- [x] 在本文件末尾追加实际执行记录，含命令、用例数、差异及未决项；不把“计划验收”写成“已通过”。复用点同步 `.cursor/project_context.md`。

## 6. 可复制到新窗口的执行指令

```text
请在 H:\ownProject\hair-salon 执行 docs/order-pricing-audit-and-refactor.md。
这是实施任务：先复核证据，按本文金额契约完成最小代码改造及真实测试，不要只再输出一份建议。
遵守 AGENTS.md；保留当前未跟踪的业务模拟器及其他已有改动。
默认只在随机临时 schema 写测试数据，当前业务库只读，不改三笔历史订单的资金事实或已结快照。
完成新旧订单展示、前后端校验、元数据和回归，并把实际结果追加到本文。
本轮先完成金额口径；会员优惠的完整场景在另一份执行单中，勿覆盖原 persistent 输出。
```

## 7. 实际执行记录

### 7.1 本次实现（2026-12-02）

- `OrderServiceImpl`：挂单保存/修改只构建一次明细，并同时用于订单头推导和明细落库；折前额改取 `Σ(price×quantity)`，等级优惠取折前额减行小计。原有门店校验保持在读取计价数据前，扫码中禁改单、事务、租户隔离及结算占坑逻辑保留。
- `OrderSaveForm`：单价增加两位小数及最多9位整数限制，Service 另拦截超过两位小数和负单价，避免直调 Service 绕开 HTTP 校验后被数据库静默取整。
- `MemberLevelForm`、`memberSchemas.ts`：服务/商品折扣均限制在0到1且最多两位小数；历史0仍表示不折。实际开单遇到负数或大于1的等级配置时后端拒绝；前端提示配置待核对并禁用结算，不静默截零或取绝对值。
- `SalonOrderMapper.xml`：分页和详情共用 PostgreSQL `LATERAL` 聚合，按租户+订单匹配有效明细。校验基准价/收银价非负、数量、折扣范围、逐行折扣后金额、散客折扣及行头合计；仅快照可确认时派生新折前额/等级优惠，否则保留原头数值并返回 `pricingAuditPending=true`。
- `OrderPageVO` 和前端类型增加 `pricingAuditPending`；列表和详情在异常时显示“待核对”，不把原始负数或混合优惠称作真实等级优惠。
- `CashierWorkbench`：使用 `orderPricing.ts` 统一折前额、逐行取整及等级优惠。整数分和整数折扣百分位运算避免浮点半分误差；`0.25×0.58` 正确按 HALF_UP 得到0.15。收银单价增加 zod 校验及就近错误提示。
- `OrderRecords`、`OrderDetailDrawer`：统一“折前金额 / 等级折扣优惠 / 折后应付”；详情展示快照基准价、收银价及带符号的手工调价合计，明确已含在收银价中，不重复加减应付。
- 同步 `SalonOrder`、`SalonOrderItem`、`OrderPageVO`、`OrderItemVO` 注释和 `schema.sql`；新增纯 COMMENT 脚本 `sql/migrate-order-pricing-meaning.sql`。脚本在临时 schema 重复执行验证幂等，未在当前业务库执行。

不变口径：行 `subtotal`、折后应付、实收、积分兑换、资金分配、退款额度及劳动提成基数均沿用既有规则；服务会员价叠等级折扣仍保留。`unitPrice` 只是当时默认基准价，不冒充完整标准价快照。

### 7.2 三笔历史订单与性能

通过配置解析器读取当前本机 profile，仅连接 localhost 开启只读事务。直接使用本次 Mapper 的共同查询片段，三笔结果均为：

| 订单号 | 返回折前额 | 返回等级优惠 | 已存应付 | 已存实收 | 待核对 |
| --- | ---: | ---: | ---: | ---: | --- |
| SO261201140314543 | 100.00 | 0.00 | 100.00 | 100.00 | false |
| SO261201140315030 | 100.00 | 0.00 | 100.00 | 100.00 | false |
| SO261201140315051 | 100.00 | 0.00 | 100.00 | 100.00 | false |

原数据库头 `item_amount=60 / discount_amount=-40` 保留；行 `unit_price=60 / price=100`、支付100元均保留。未按当前服务价格或当前会员等级重建历史。

- 当前业务库非法等级折扣数=0、非法历史行折扣数=0、新读模型标记待核对订单数=0。
- 对订单、行、支付明细、支付流水、退款单、退款分摊、余额分配、充值批次、提成台账、提成结算、日结共11张业务表做只读前后行数及内容指纹比较，全部一致。
- 实际分页SQL在本机685单样本 `EXPLAIN (ANALYZE, BUFFERS)`：规划0.599ms、执行4.869ms；明细使用现有 `idx_salon_order_item_order(tenant_id, order_id) WHERE deleted=0`。这是本机样本结果，不作为大规模生产性能保证；应用没有新增逐订单数据库请求。
- 外部工具若直查旧头字段，仍会看到原旧语义；本次保证新应用读模型一致，没有执行历史资金数据迁移。

### 7.3 失败复现与不变性比较

在随机临时 schema 中，将两个关键文件临时恢复为 `HEAD` 的原订单 Service 和原 Mapper，运行新增计价测试，然后用 `finally` 恢复本次实现。

- 原实现13项测试：3通过、9断言失败、1异常；散客加价/减价、会员优惠基数、旧头展示及异常标志用例均暴露问题。异常来自旧模型没有待核对标志，不能视作新实现通过。
- 原实现下“手工加价+九折+1000积分”的结算/财报/劳动提成测试已通过，并将真实服务产出的资金指纹保存到临时文件；修复后及最终复验两次结果均与该指纹完全一致。
- 该笔指纹：行小计90、现金80、积分10、实收80、累计消费增量80、积分由2000变1096（扣1000、赠96）、劳动基数90、提成18；财报消费80、面额90、费前/费后收入80。变化仅在折前额与等级优惠的解释，不改变资金事实。
- 测试仅在 `order_pricing_test_<随机UUID>` 等临时 schema 造数，结束后清理；未运行持久模拟器、未清空 public 业务数据。

### 7.4 实际运行命令与结果

环境：Java 17.0.14、Maven 3.6.3；数据库连接变量仅通过子进程环境传入，未输出或提交凭证。

| 命令 / 检查 | 实际结果 |
| --- | --- |
| `mvn.cmd -q -pl hair-salon-service -am -DskipTests test-compile` | 通过 |
| 按A5方式注入 `SALON_TEST_DB_*` 后运行 `mvn.cmd -q -pl hair-salon-service -am test` | 全量135项，失败0、错误0、跳过0；其中104项为数据库集成测试 |
| 收尾补充门店校验顺序、扫码中禁改单后，运行 `mvn.cmd -q -pl hair-salon-service -am -Dtest=OrderPricingIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test` | 最终计价集成15项，失败0、错误0、跳过0；资金指纹与原实现仍一致 |
| `node --test tests/orderSettlement.test.mjs tests/orderPricing.test.mjs`（frontend目录） | 29项通过，失败/跳过0（既有20项+新增9项） |
| `npm.cmd run build`（frontend目录） | TypeScript和Vite构建通过；保留既有大chunk提示 |
| `npm.cmd run lint`（frontend目录） | 通过 |
| `python scripts/sync_init_data.py --check` | 通过，种子及角色模板一致 |
| `git diff --check` | 通过 |

新增 `OrderPricingIntegrationTest` 的15项覆盖：五个手算场景、多行多件/分币/不同折扣与不折行、挂单更新、扫码中禁改单、先校验门店权限、重复支付及金额不匹配、旧头异常但快照完整、缺行/非法折扣/行金额不符/行头不符、分页详情一致、租户隔离、历史0折扣、精度与范围校验。相关余额、退款、积分、支付补偿、财务和提成的存量集成回归亦真实执行。

### 7.5 视觉验收

使用现有Vite加载本次源码组件，搭建临时只读预览入口；历史列表/详情数据来自7.2的新Mapper只读结果，会员支付采用固定手算场景，所有业务写操作显式禁用。

- 散客：选择基准价60服务，收银价改100，显示折前100、等级优惠0、折后应付100，布局无重叠。
- 会员：折后应付90、默认1000积分抵10，真实 `OrderPayDialog` 显示待支付80及现金分摊80。
- 三笔历史订单：列表各显示折前100/等级优惠0/实收100；逐笔打开真实详情组件，均显示基准60、收银100、手工调价合计+40、应付100、微信支付100。
- 检查了桌面1440px下的汇总和详情，结束后恢复视口、关闭临时页并删除预览文件，未增加生产预览入口。

此处是当前源码组件与真实只读结果的视觉验证，**不冒充已重启现有后端进程的在线端到端验收**。

### 7.6 部署及剩余边界

- 本轮改造及上述回归已完成；没有重置数据库、改写已支付订单头、已结日结/提成快照或执行Git提交。原有未跟踪业务模拟器、会员优惠专项计划等文件保留。
- 本次未重启现有业务进程。应用需同时使用本次后端和前端版本；仅更新前端而继续连接旧后端，不能保证历史优惠展示正确。
- `sql/migrate-order-pricing-meaning.sql` 只更新字段说明，不影响新读模型计算；按环境部署流程显式执行，不自动在业务库运行。
- 完整会员优惠组合验收仍按 `docs/member-discount-simulation-plan.md` 单独安排；本次未扩展营销引擎、物理修复旧头、重跑持久模拟或变更会员价叠等级折扣的业务规则。
