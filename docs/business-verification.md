# 交易金额与业务验收说明

更新：2026-12-04。当前执行入口和交易契约见本文，历史实施过程见[归档摘要](archive/completed-work-2026.md)。未完成的部署/验收及产品任务见[实施计划](hair-salon-implementation-plan.md)。

## 收银金额契约

| 字段/金额 | 含义 |
|---|---|
| `unitPrice` | 下单默认基准价，服务可能已经是会员价 |
| `price × quantity` | 行折前额，采用收银确认价，包含手工调价 |
| `subtotal` | 每行折前额乘有效等级折扣，逐行HALF_UP保留2位 |
| `itemAmount` | 行折前额之和 |
| `discountAmount` | 折前额减折后应付，仅表示等级优惠 |
| `payableAmount` | 所有行 `subtotal` 之和，已扣等级优惠、未扣积分 |
| `pointDeductAmount` | 使用积分/100；至少100分，受余额/欠账/租户开关及折后应付限制 |
| `receivedAmount` | 折后应付减积分；等于非积分支付行合计，包含余额核销面额 |

手工调价说明为 `Σ((price-unitPrice)×quantity)`，不能再重复加减应付。会员价90再叠等级九折的现行结果是81，不在统计端再次扣优惠。历史0折扣按1处理；非法负数/大于1拒绝。停用/删除等级不参与新定价，新奖励倍率无有效档兜底1；已保存行价和已开始扫码的快照不重定价。

历史订单列表/详情仅在行快照完整、合法且行头相符时派生折前额/纯等级优惠；否则 `pricingAuditPending=true`，显示待核对。不改数据库旧头、资金或已结快照。历史外部SQL直查旧头仍可能读到旧语义。

## 两个独立手算锚点

固定服务100、服务九折、1000积分抵10、奖励倍率1.20、劳动提成20%、主助8:2，支付前1000积分：

| 指标 | 现金支付 | 储值支付（先现金充100送25） |
|---|---:|---:|
| 折前 / 等级优惠 / 应付 | 100 / 10 / 90 | 100 / 10 / 90 |
| 积分 / 实收面额 | 10 / 80 | 10 / 80 |
| 消费外部流入 | 80 | 0 |
| 本金 / 赠送核销 | 0 / 0 | 64 / 16 |
| 费前 / 已确认净消费收入 | 80 / 80 | 64 / 64 |
| 支付后积分 / 累计消费增量 | 96 / 80 | 96 / 80 |
| 行劳动额 / 提成池 | 90 / 18 | 90 / 18 |
| 主业绩/提成；助业绩/提成 | 72/14.40；18/3.60 | 72/14.40；18/3.60 |

储值例总外部流入含充值100；消费收入只计核销本金64。现金全退80返1000抵扣积分并追回96奖励；分退30/50分别返375/625、追36/60，提成回冲6.75/11.25。累计消费目前不随退款下降。赠分已用/过期时按原流水处理实扣、免扣和欠账，不能强求实扣96。

## 可执行入口与隔离

在仓库根执行，Java17、Maven、Python及本机profile数据库可用；凭证只传子进程，不写入报告：

```powershell
# 构建、随机schema、完整schema→init_data、真实业务链、独立对账、证据、清理
python scripts/run_member_discount_simulation.py
# 原无折扣基准，仍使用本次独立schema/输出目录
python scripts/run_member_discount_simulation.py --baseline
# 当前public历史完整性与当前源码财务SQL的只读核查
python scripts/audit_member_discount_data.py
```

- 复用真实Service、Mapper、事务、租户过滤；缓存、文件与外部渠道使用桩，禁止真实扣费。业务日期按Asia/Shanghai固定，不改系统时钟。
- 原 `ProductionSimulation` 无折扣seed和原 `target/business-simulation/persistent/` 保留；每次唯一输出，不用原 `--finalize`。优惠场景独立会员/专用ACTIVITY档，避免升级、积分、欠账相互影响。
- `--persist --tenant-code <唯一编码>` 仅在同源码隔离验收通过且现有schema已升级时允许，重复编码拒绝；凭证仅在忽略目录。此参数不会自动部署SQL或重启服务。
- 默认结果位于 `hair-salon-service/target/business-simulation/member-discount/<runId>/`，包含输入、预期订单、JSON/CSV对比、差异、覆盖、日志和汇总。非空差异退出非0；看覆盖与实际执行数，不能只看空差异或BUILD SUCCESS。
- 货币期望使用十进制字符串/BigDecimal，独立于生产计价、资金分配、财报与提成算法。逐单/逐行检查折前、优惠、折后、积分、实收，并核对资产/退款/提成及财报；null与0不同。

## 当前自动化覆盖

`MemberDiscountSettlementIntegrationTest`复用同一模拟器，JUnit算1个入口，入口内包含38场景、5260项比较（2026-12-02实际结果）。D01—D14覆盖散客、折扣资格、服务/商品不同折扣、会员价、手工改价、两行/两件舍入差异、挂单快照、非法/历史折扣及上述锚点。

B01—B24覆盖积分关闭/不足/低于100/超限/欠账/纯积分，现金全退/分退/储值退，活动限制与合格批次，固定/不计提成，停用/删除等级，扫码快照/重复确认，自动升级，奖励已用/过期，关闭积分后退历史单，门店/租户隔离、日结/跨月、银卡金卡、人员更正、计提资格快照及月结后退款。每次覆盖清单以本次输出为准，不等于每种营销、跨店、排行组合都已穷举。

后端回归需把本机profile连接仅注入 `SALON_TEST_DB_URL/USER/PASSWORD` 后运行：

```powershell
mvn -q -pl hair-salon-service -am test
Push-Location frontend
node --test tests/orderSettlement.test.mjs tests/orderPricing.test.mjs tests/orderPending.test.mjs tests/memberDiscount.test.mjs
npm run build
npm run lint
Pop-Location
python scripts/sync_init_data.py --check
git diff --check
```

检查Surefire XML中的执行数、失败/错误/跳过；未配置DB导致跳过不算数据库验收。`OrderPricingIntegrationTest`在当前完整schema上读取 `sql/update.sql` 两次验证统一入口；测试只写随机schema。

## 历史证据与当前限制

2026-12-02优惠38场景/5260对比、后端147项、前端49项均通过；本轮SQL入口整理2026-12-04另跑初始化7项+计价24项共31项，失败/错误/跳过0。历史证据目录、失败复现和原无折扣基准见[2026摘要](archive/completed-work-2026.md)。

2026-12-02只读审计发现YUMEI旧租户6笔储值消费缺分摊，涉及401.14元面额；两个旧租户共12笔成功充值缺批次。这是本金/赠送和收入追溯缺口，401.14不是已确认漏记收入，未按现规则补造旧账。原验收租户679笔支付/储值守恒、90笔充值批次检查无差异。渠道费未知引起净收入null/待确认是正确状态。

`sql/update.sql`的2026-12-04区块（原12-02变更）尚未在本轮应用到public，也未重启业务进程。部署新提成快照代码前须先执行相应区块，再同版部署前后端。HTTP/JWT、当前在线页面与真实商户支付验收仍须独立完成；源码测试不能证明运行中页面已修复。
