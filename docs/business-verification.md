# 交易金额与业务验收说明

更新：2026-12-18。当前执行入口和交易契约见本文，历史实施过程见[归档摘要](archive/completed-work-2026.md)。未完成的部署/验收及产品任务见[实施计划](hair-salon-implementation-plan.md)。

## 抖音普通团购券核销

收银中心 → 抖音团购核销。先选门店，聚焦券码框，使用键盘输出模式扫码设备扫描抖音短链并回车，或手输数字券码，查验后选一张券，核对门店和套餐后确认。五分钟内使用一次准备结果，多券重新查验。店长或租户管理员可在发起核销一小时内填写原因撤销。店长首次查验后选择“绑定套餐”，核对商品与规格，逐行选择服务并录入每次预计费前应收。新配置仅影响之后确认的券，变更后须重新查验。收银员选择本店主服务人员及可选助理，确认后生成 DY 散客订单，支付方式 9 为抖音团购，按各行约定金额和既有规则计提。顾客实付只作参考。核销不计现金和已确认收入，普通退款入口禁用，误核销须在核销台账撤销，生成冲回单并按原规则处理提成。已撤销工作量不计入我的业绩，财报按原交易和冲回分列。历史独立核销不追补订单。平台已确认但本地入账失败时点击“补记订单”，不重复请求平台。平台结果不明时保留占用，先核对状态及抖音来客，无对应核销流水禁止直接重试。

- 本地演示只给模拟租户湖滨店进程注入环境变量 `SALON_DOUYIN_POI_2133803868671565825_2133803872492576770=DEMO`，重启服务后用 `manager_a` 登录，输入 `880001` 或 `880002`。未绑定门店不发请求，不会自动降级演示。演示券撤销后可再次查验。
- 真实单店先申请[团购核销](https://developer.open-douyin.com/docs/resource/zh-CN/dop/ability/life-service-ability/life.capacity/verify.introduce)，在抖音来客完成应用授权和门店映射。进程环境设置 `SALON_DOUYIN_POI_<租户ID>_<门店ID>` 为数字 POI，`SALON_DOUYIN_ACCESS_TOKEN_<租户ID>` 为应用 client_token，使用独立配置的支付加密密钥。当前需外部供应和更新令牌，禁将真实令牌、密钥写入仓库。
- 支持普通单次服务与确认允许储值的单次商品，不得把代金券、次卡或充值券绑定为服务。平台商品标识不保证包含可识别的储值业务类型，须由店长审核。接入流程参考[验券准备](https://developer.open-douyin.com/docs/resource/zh-CN/local-life/develop/OpenAPI/general-capabilities/life.capacity.fulfilment/certificate.prepare)、[验券](https://developer.open-douyin.com/docs/resource/zh-CN/local-life/develop/OpenAPI/general-capabilities/life.capacity.fulfilment/certificate.verify)、[查券](https://developer.open-douyin.com/docs/resource/zh-CN/local-life/develop/OpenAPI/general-capabilities/life.capacity.fulfilment/certificate.get)、[撤销](https://developer.open-douyin.com/docs/resource/zh-CN/local-life/develop/OpenAPI/general-capabilities/life.capacity.fulfilment/certificate.cancel)。真实商户使用前须在测试应用核验字段及授权范围。未知核销不自动归因，撤销只根据匹配的核销流水确认。

### 储值团购

模拟店 880003 为 399 元本金加 101 元赠送。店长选择绑定充值券，配置本金和赠送。核销需同时拥有充值权限，按本店手机号查询会员，与顾客核对姓名、号码及赠送后选择销售人员。禁止自行按券码推断会员。确认成功后生成 DYC 充值单，建立本金和赠送批次，不叠加其他活动，按本金计提销售佣金。到账更正按批次重算已消耗本金净值，充值不直接确认消费收入。已充值权益暂不支持直接撤销、普通退卡或平台退款自动回收，须人工核实并保持平台与本地一致，真实上线前须完成异常退款处理及商品资质确认。

### 抖音到账核对

核销台账由店长或管理员点击“核对到账”。逐券核实平台订单号、核销流水、账单明细唯一编号和银行入账日期，再录入费前分账、手续费及实际到账。仅支持可逐券勾稽、费前分账减手续费等于到账的场景。无凭证、整批无法拆清、其他扣款或存在争议时保持待结算。确认后不可撤销，发现录入差错时从原记录更正并写明原因，保留版本。普通员工无对账权限，台账只显示到账状态。

消费订单与支付方式汇总保留预计费前应收，服务及提成按套餐分项快照处理。按核销日回填费前收入、手续费及净收入，已日结的日期需复核快照差异。按到账日单列“抖音到账”，不进入普通收银外部净收款，不要将同一笔另记现金或导入其他支付渠道。该动作只核对已有分账，不向平台发起分账或转账。

### 员工小程序复用约定

员工端扫码后把原文放在 POST /api/v1/douyin-vouchers/prepare 的 code 字段，同时提交 storeId。只展示返回的可用券，店员明确确认后才调用 /{id}/verify。每次操作由服务端根据员工登录身份、菜单权限和有效在店绑定校验。管理员如需核销或撤销也必须绑定门店。禁止在小程序保存平台令牌、代替服务端解析短链或记录扫码原文。

未来顾客端须使用独立登录签发和校验链路、限定令牌受众及顾客路由白名单，禁止把会员标识映射到员工登录上下文或签发后台权限。即使会员与员工数字 ID 相同，顾客凭证访问任一员工接口也须拒绝。上线前验证顾客、离店员工、无授权、跨租户和跨店场景。当前只有后台员工登录。

## 本人工作台验收

本地门店入口 `/login` 选择“我的业绩·模拟美发店”（`work_demo_20261218`），使用 `stylist_a1`，本次凭证只在本机 `hair-salon-service/target/personal/accounts.local.json`。进入“我的业绩”选择 2026-12-18。预置角色通过 `biz:myWork:list` 获取菜单，自定义角色需分配菜单及查看按钮。本人历史仅含当前可见门店。

- 工作量按已支付订单行当前人员和数量统计，含助理及不计提成服务。退款不删除已完成工作。商品销售按成交件数和退款前小计，充值按本金统计。
- 净提成按业务日累计个人已定价金额，包含待确认、退款与归属更正。已结算单列。按明细类型筛选不改变顶部全期汇总。更正可能改变原单工作量，原计提和更正行分别留痕。
- 初始样例（未加入团购）含 5 次服务、2 件商品、1 笔充值。服务提成 16 + 32 + 6.40 + 12 − 6 = 60.40 元，商品和充值各 10 元，合计 80.40 元。全店消费 878 元、退款 30 元、充值本金 500 元，消费收入 848 元，净现金流 1348 元。
- 加入团购验收数据后，880001 已核销到账，880002 的洗剪吹已撤销，可重验。加入储值券之前发型师当日服务 6 次、净提成 88.40 元。新增 880003 后另计 7.98 元充值提成。湖滨店 12 月截至 18 日净收入 1137.50 元，含抖音 49.50 元，外部净收款 1588 元。
- `scripts/audit_member_discount_data.py` 只读运行。可传 `--start-date YYYY-MM-DD --end-date YYYY-MM-DD`，默认覆盖最早交易至上海当天。区间内的订单数、实收、面额与财务 SQL 对比结果见 `orderSummaryDifferences`。订单、储值及 `performance` 完整性检查始终覆盖全库，主助分配核对原始业绩额，不推断历史工资。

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
# 历史月份：所有活动、规则、支付和跨月退款日期一起平移
python scripts/run_member_discount_simulation.py --start-date 2026-07-01
# 上述同版本/日期隔离验收通过后持久化到新租户（重复编码拒绝）
python scripts/run_member_discount_simulation.py --persist --tenant-code discount_history_202607_20261204 --start-date 2026-07-01
# 当前public历史完整性与当前源码财务SQL的只读核查
python scripts/audit_member_discount_data.py
```

- 复用真实Service、Mapper、事务、租户过滤；缓存、文件与外部渠道使用桩，禁止真实扣费。业务日期按Asia/Shanghai固定，不改系统时钟。
- 原 `ProductionSimulation` 无折扣seed和原 `target/business-simulation/persistent/` 保留；每次唯一输出，不用原 `--finalize`。优惠场景独立会员/专用ACTIVITY档，避免升级、积分、欠账相互影响。
- `--persist --tenant-code <唯一编码>` 仅在同源码隔离验收通过且现有schema已升级时允许，重复编码拒绝；凭证仅在忽略目录。此参数不会自动部署SQL或重启服务。
- `--start-date`须为历史月份首日，两个月后的首日是跨期退款结束日且不能晚于今天；持久化前的隔离验收还须匹配同一日期范围。未传参数仍用原2026-10-01—12-01。活动/提成生效、建档、支付/退款和月结一起使用相应业务时间，不只回写订单日期。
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

2026-12-02验收及12-04文档整理时未向public应用SQL/重启；本次12-04持久化前复查，company测试库已有提成快照字段及对应注释，无需新增结构SQL。本次仍未重启服务，但已用新账号在当前8081后端验证登录、财报、锚点订单详情及提成读取；未做浏览器逐页点击或真实平台支付验收。

## 2026-12-04已持久化的历史优惠数据

- 租户：`discount_history_202607_20261204`，显示名“会员优惠联动验收·2026-07”；管理员`accept_admin`。前端`http://127.0.0.1:5173/`，选择该租户，经营报表/财务日期2026-07-01—09-01，主要交易在湖滨店。
- 2店、10账号、70会员、48订单（44成功/已退款、4待支付）、4充值、11退款、86提成、1月结/1日结。跨期退款在9月1日，原验收租户保持不变。
- 持久化批次`20261204_173858_6806a905fc`：38场景、5314比较、0差异；前置隔离批次`20261204_173741_8763588303`同结果。不同月份的补零趋势天数会改变比较项数。
- 完整范围消费原实收3552.19、资金退款720.00、消费净额2832.19；费前消费收入2814.80、已确认净收入2734.80、待确认80.00（扫码桩未确认费用）。不能把消费净额当净收入。
- 输出在`hair-salon-service/target/business-simulation/member-discount/20261204_173858_6806a905fc/`；查看`observation-guide.md`获取月份与订单定位，`accounts.local.json`保存本机密码，禁止提交凭证。`http-verification.json`及分月/订单/提成JSON保存当前HTTP核对。
- 原3租户46张带租户字段表的前后内容指纹无变化，原persistent文件指纹一致。默认日期JUnit入口另行复验通过；历史验证见年度摘要。

## 2026-12-07会员更新、四角色与绩效验收

`python scripts/accept_release_workflows.py` 构建最终jar，在本机8082启动完整Spring/JWT/鉴权链，创建随机`http126_*` schema并初始化生产种子，选择一个空闲且非当前应用的Redis库。通过真实登录及业务HTTP执行77项检查；只用现金、专用数据，未连接真实支付渠道。默认结束清理应用/schema/专用缓存；`--skip-build`复用刚构建的jar，`--keep`保留供浏览器验收，之后执行`--cleanup`。不要同时执行多份该入口。凭证只保存在忽略的`target/task126-acceptance/state.local.json`。

本轮后端152项、前端51项、38优惠场景/5260比较均通过；本地证据分别在service的`target/task126-full-tests.log`、`target/task126-frontend-tests.log`、`target/business-simulation/member-discount/junit_6a9f2efb-2944-4e21-8a4b-7d2d70c439d4/`及`target/task126-acceptance/http-checks.json`。页面验证会员清空后重开、停用等级回显/保留，绩效排行筛选、台账详情和原订单回钻、员工权限/空态、暗色/390px布局；实际下载CSV保存在`target/task126-acceptance/performance-export.csv`，退款负数及未知值保留正确。

8081已于本轮切换到新jar（运行信息与启动日志在`target/task126-deployment/`），5173仍为现有Vite服务。启动时本地MinIO自动建桶检查阻塞，当前进程使用`WJ_MINIO_CREATE_BUCKET_IF_MISSING=false`，文件上传/存储服务不在本轮验收范围。没有DDL、菜单或种子变更，未向public执行迁移/补账；原优惠租户7/8/9月提成面额、应计金额、待处理数和已结金额逐月与部署前相同，64/18/4条记录的分页/导出/详情读取通过。

发现并修复原“秒级时间+3位随机数”订单号撞号，订单/充值单改用既有雪花编号（SO/RC前缀），仅影响新单号，旧单号保留。原全量回归失败证据保留，修复后本轮全量通过。真实微信/支付宝及旧账处置仍在当前计划，不以本轮现金及隔离数据验收替代。
