# 项目上下文记忆

## 最近更新（2026-12-21）

- GET /api/v1/month-cost/overview?period=YYYY-MM 按 biz:cost:list 汇总当前可见门店。FinanceService.stores 批量计算收入。工资页与汇总共用 GET /api/v1/finance/stores/options，包含停用但未删除的授权门店。

- POST /api/v1/month-cost/allocations/preview、/add、/{id}/void 复用 biz:cost:manage。分摊请求含 cost 和 stores，每店配置 storeId、weight。按任一店的凭据 ID 整组作废。

- GET /api/v1/month-cost/profiles 按 storeId、staffId 返回薪酬档，POST /profiles/add 和 /profiles/{id}/void 复用工资管理权限。工资登记支持 profileId 和 workHours，月报导出及本人查薪包含核实工时。

- GET `/api/v1/my-work/salaries` 按 period 返回本人可见门店的已发工资。POST `/api/v1/my-work/salaries/{id}/issues/add` 提交本人异议，复用 biz:myWork:list。POST `/api/v1/month-cost/issues/{id}/resolve` 由 biz:cost:manage 答复。

- 门店月报 `/api/v1/month-cost` 下新增 POST /close/submit、/adjustments/add（biz:cost:manage），/close/{id}/approve、/close/{id}/return（biz:cost:review，菜单 293），GET /close/{id}/detail（biz:cost:list）。均按 storeId、period 限制，FinanceService.summary 复用财务汇总。

- GET `/api/v1/commissions/report` 和 `/api/v1/my-work/report` 增加 visits、averageTicket，分别按原计提分摊面额与本人参与项目计算。

- 提成规则 TIERED 使用 tierThreshold、rate、tierRate。POST `/api/v1/commissions/{id}/resolve` 复用 `biz:commission:settle`，补录缺失归属或金额，需填写依据，已有关联反向行时拒绝。

- GET `/api/v1/finance/issues/page` 复用财务日结查看权限和门店日期范围。核查支付、储值、充值批次和原始计提。涉及金额只定位核对项，禁止累加认定损失。

- `/trade/douyin` 收银中心抖音核销。接口前缀 `/api/v1/douyin-vouchers`，GET /page 用 biz:douyin:list，POST /prepare、/{id}/verify、/{id}/check 用 biz:douyin:verify，POST /{id}/cancel 用 biz:douyin:cancel。核销写操作需启用员工与在店绑定，员工小程序可复用扫码查验接口。GET /options、POST /{id}/bind 用 biz:douyin:bind，verify 提交 planId、staffId、assistantId。POSTING/REVERSING 通过 check 补记本地订单。POST /{id}/settle 用 biz:douyin:settle，逐券核对到账。配置和演示见 docs/business-verification.md。

- 本人工作台 `/my-work` 的 trend 返回当期有活动的每日汇总，前端补齐空日，独立于分类及分页。菜单 261、按钮 262、`biz:myWork:list`。GET `/api/v1/my-work/report` 接收 startDate/endDate（含首尾，最多366天）、sourceType（仅筛明细）、pageNum/pageSize（最多100）。`CommissionService.myWork` 强制当前租户、本人、可见门店，管理角色也不例外。工作量来自成交行，提成来自当期台账，口径见 docs/business-verification.md。

## 会员更新与绩效报表（2026-12-07）

- 会员 `PUT /api/v1/members/{id}/update` 使用 `MemberUpdateForm + JsonNullable` 与注册模块，MapStruct合并可编辑字段，事务内锁定原记录；null清空/缺省保持，资产字段不参与写入。前端空值显式null，当前停用等级额外回显保留。新增仍用`MemberForm`。
- 绩效`/report`增加分页和SQL完整范围聚合，分类汇总/日趋势/员工排行；`/export`最多10000条，`/{id}/detail`台账回钻，复用`biz:commission:list`，全部先按租户/门店/本人过滤。前端`CommissionReportPanels`、`CommissionDetailDrawer`、`commissionCsv`可复用；Long数量归一为number、ID保持字符串。
- 本轮152后端/51前端、38场景5260比较、77项四角色HTTP通过，CSV实际下载/页面验证通过；8081已部署，原优惠租户7/8/9月提成合计不变。无DDL/种子或public迁移；本地MinIO自动建桶阻塞，运行进程跳过该检查，文件服务未验收。证据和入口见`docs/business-verification.md`。
- SO/RC新单改用项目已有雪花编号，修复原3位随机尾号在同秒连续开单时撞号；旧单号不回写。真实渠道和旧账处置继续按当前计划。


## 历史优惠测试数据持久化（2026-12-04）

- `run_member_discount_simulation.py --start-date YYYY-MM-01`整体平移优惠场景日期（含活动/提成生效、建档、跨月退款/月结），默认Oct—Dec不变；持久化前强制同源码指纹+同日期范围的隔离验收，不再允许用无折扣baseline代替。模拟支付配置执行后停用，避免持久fixture被当真实渠道使用。
- company测试库新增租户`discount_history_202607_20261204`，名称“会员优惠联动验收·2026-07”，主账号`accept_admin`；2026-07-01—09-01，48订单/44成功或已退、4充值、11退款、86提成、1月结/1日结。输出`target/business-simulation/member-discount/20261204_173858_6806a905fc/`（service模块）；密码仅该目录accounts.local.json，观察说明在observation-guide.md。
- 隔离及持久两次38场景/5314比较0差异；当前8081真实登录/分月财报/订单锚点/提成HTTP核对通过，原3租户46表指纹无变。company结构已有快照列与中文注释，本次无新增SQL/未重启进程；旧其他环境部署边界仍按计划，不代表真实平台支付或浏览器逐页验收。

## 文档收口（2026-12-04）

- 当前索引 `docs/README.md`；当前能力/未完事项仅在 `docs/hair-salon-implementation-plan.md`，测试命令/金额契约在 `docs/business-verification.md`。10份已完成任务/旧审查已压缩合并 `docs/archive/completed-work-2026.md`，原稿本机忽略备份见 `target/document-archive/20261204_165157/`（service模块）。
- 后续完成任务只补年度摘要和必要当前规则，不永久新增多份过程执行单。历史测试数、旧“未实现”描述按日期看；后续实现/当前计划优先。归档不代表已迁移/重启/页面或真实支付验收，也不授权清理原业务数据。

## 测试库增量 SQL 统一入口（2026-12-04）

> 最近更新：2026-12-04。后续新增且需已有测试库执行的 SQL 统一追加到 `sql/update.sql`，每段中文注释标注日期（YYYY-MM-DD）、用途、影响和必要前置条件；不再为每项需求新增 `migrate-*.sql`。

- 本轮待执行的金额字段COMMENT、订单行 `commissionable` 快照已合并到 `sql/update.sql` 的2026-12-04区块（原变更2026-12-02），原两个独立文件已移除；其他历史迁移保留。已交付区块不覆盖，后续修正另加日期区块。
- `schema.sql` 持续保存完整结构；种子变更同步 `data.sql` 并通过 `scripts/sync_init_data.py` 生成、校验 `init_data.sql`。没有种子变更时无需制造无意义文件差异。新库仍按 schema→init_data/data 初始化，已有环境按update.sql的适用日期段升级。
- 本轮只整理入口并验证随机临时schema，不代表public测试库已经执行；未重启现有业务进程。`OrderPricingIntegrationTest` 改为读取统一入口；模拟runner的未部署提示同步新路径。

## 会员优惠与统计联动验收（2026-12-02）

> 最近更新：2026-12-02。38个隔离优惠场景、5260项独立对比通过；当前入口与边界见 `docs/business-verification.md`，历史实测及证据见 `docs/archive/completed-work-2026.md`。

- `scripts/run_member_discount_simulation.py` 默认完整schema/init种子+随机临时schema，真实业务服务、事务和租户过滤，每次唯一输出到`target/business-simulation/member-discount/<runId>/`；`--baseline`独立回归原无折扣模拟器，不覆盖原persistent。`--persist`须当前源码隔离验收通过且业务库已部署所需列，只创建新租户、重复编码拒绝。缺依赖/数据库不跳过，外部支付仅用桩。
- `MemberDiscountSettlementIntegrationTest`真实运行同一组场景，JUnit记1个入口（内含38场景）；`SimulationSupport.createContext(url,user,password)`可在指定随机schema复用全部真实业务实现，不改原seed的无折扣档。
- 已修复不计提成开关失效：`salon_order_item.commissionable`保存新开单/重新定价时的资格快照，0不计提成；历史null保留原行为，不按当前项目配置倒推。部署前执行`sql/update.sql`的订单行提成资格快照区块（2026-12-04由原独立迁移合并；schema.sql已汇总，幂等、COMMENT齐备），本轮未在public执行、未重启业务进程。
- 新定价和新支付奖励只采用启用会员等级；无有效档折扣/积分倍率均兜底1。已保存行价和扫码开始时快照仍保留；活动档不自动升级。现金锚点100→90→积分抵10→实收80/收入80/提成18；储值同面额核销本金64+赠送16，消费收入64。
- `scripts/audit_member_discount_data.py`只读审计public数据及当前源码FinanceMapper汇总SQL。2026-12-02发现YUMEI旧租户6笔储值缺分摊、面额401.14；旧两租户共12笔充值缺批次，不能直接宣称历史财报完整。401.14不是已确认漏记收入。原验收679单支付/储值守恒无差异；渠道费未知导致净收入待确认属正确状态。

## 收银挂单池与散客过期（2026-12-02）

> 最近更新：2026-12-02。前后端须一并更新；业务进程未由本轮重启。复用现有订单表与索引，无 DDL、菜单或种子迁移。

- 收银台改用 `GET /api/v1/orders/pending/page`（`biz:order:list`）：`storeId` 必填；未传 `memberId` 只返回本门店有效散客挂单，选中会员后返回其现有数据权限范围内的跨门店挂单。会员挂单长期保留，列表标明原开单门店；跨店取单保留当前收银门店、清空原店人员并要求重新选择本店人员。仅取单不写库，保存/发起结算时通过既有 `updatePending` 把订单归属转到当前门店，收入与提成按新门店核算，会员档案所属门店不变；后端仍校验原店及目标店权限，扫码进行中和已结订单禁止转移。
- 保存挂单后只清空本次消费明细及编辑订单ID，保留当前会员与收银门店；通过 `pendingRevision` 回到该会员/本店散客挂单第一页重新查询，不通过清空会员或重载页面刷新列表。
- 散客挂单从 `create_time` 起固定 3 小时，到点即不在挂单查询/订单记录的待结算范围内；修改不续期，过期后禁止修改、手动结算、再次出码。`OrderPageVO.guestPendingExpireTime` 仅对散客挂单返回，`orderPending.ts` 统一前端判定与最近到期时刻；列表用最近到期的单次定时器隐藏到期项并重查总数，页面重新可见/聚焦时补校验，不再每秒刷新时钟。每 30 秒同步仅用于其他收银端变更；切店/切会员即切换范围，旧请求不覆盖新范围。
- `OrderPendingExpireService` / `OrderPendingExpireJob` 默认每30分钟（每小时00/30分）逐启用租户分批取消归档过期散客挂单（`status=4`，不是物理删除，保留明细及支付事实），沿用数据库方案，不引入Redis草稿；cron 可配 `wj.salon.order-pending-expire-cron`，默认 `0 */30 * * * ?`。独立批次事务、数据库行锁与 `SKIP LOCKED` 保证多实例幂等，排序分页置于子查询，兼容当前租户 SQL 解析器。3小时到期有效性由查询/写入即时校验保证，不等待归档任务。
- 仍有 `pending` 或 `paid` 扫码流水的单据不自动取消，交既有回调/查单确认；列表仍按过期时间隐藏。支付成功确认允许完成原交易；查单关闭失败流水后，下轮清理归档。不得对超时订单直接执行 Redis TTL/物理删除而丢失支付事实。
- `updatePending` 保留原订单号和开单时间；全量收银表单的 `memberId: null` 显式清空会员归属（不改实体全局更新策略，避免结算局部更新误清空会员）。移除会员后即按原开单时间执行散客过期规则。
- 回归覆盖放在 `OrderPricingIntegrationTest`：本店散客/选中会员跨店、租户和门店权限、到期拦截、改单不续期与会员清空、精确边界和分页、批次归档/支付保护/幂等、结算锁竞争；跨店结算验证新门店营业额及提成、本店人员要求、会员档案归属不变、目标店权限和扫码/已结订单禁止转移。
- 验证：挂单池初版后端全量 144 项通过（14 个测试类、失败/错误/跳过均 0）；本次跨店取单调整后订单数据库集成 24 项通过（含新增 2 项），前端 production build、lint 与 31 项测试通过。数据库回归使用独立随机 schema，未改写验收租户业务数据。
- 保留会员及到期调度调整验证：前端 production build、lint、35 项测试通过（新增 4 项到期前1毫秒/到期边界、会员长期保留、最近到期调度、后台恢复补校验测试）；后端 `OrderPricingIntegrationTest#expir*` 4 项过期专项回归通过。最终按用户要求保留数据库及定时任务方案，归档默认每30分钟执行；有效性仍由查询条件与写入校验即时判定，与归档周期无关。

## 收银金额口径与历史读模型（2026-12-02）

> 最近更新：2026-12-02。本轮代码和回归已完成，现有业务进程未重启；金额契约见 `docs/business-verification.md`，历史证据见 `docs/archive/completed-work-2026.md`。

- `OrderServiceImpl` 保存/修改挂单仅构建一次明细：`itemAmount=Σ(price×quantity)` 为“折前金额”，`discountAmount=itemAmount-Σsubtotal` 仅为“等级折扣优惠”；`unitPrice` 是下单默认基准价，可能已是会员价，手工调价不再混入等级优惠。
- 分页/详情共用 `SalonOrderMapper.xml` 只读聚合，按租户+订单核验行快照及行头金额；有效时派生新折前额/等级优惠，异常时 `pricingAuditPending=true`，前端显示待核对。历史数据库头、支付、批次、退款及已结快照不回写。
- 前端 `features/order/model/orderPricing.ts` 统一整数分与逐行HALF_UP；单价zod及后端限制两位小数；等级服务/商品折扣限制0到1，历史0保持不折，非法配置阻止新开单结算。会员价叠等级折扣、积分、退款及劳动提成规则不变。
- 字段说明汇总 `schema.sql`；存量COMMENT已于2026-12-04并入 `sql/update.sql` 的收银金额字段说明区块，未在业务库自动执行。新应用展示须后端/前端同时更新。
- 回归：全量服务端135项（真实数据库104项）通过；最终补充后计价集成15项复验通过；前端29项、build/lint、种子同步及差异检查通过。原实现与新实现的结算/财报/积分/提成资金指纹一致；三笔原反馈订单新读模型均返回100/0/100/100。

## 部署初始化与租户角色模板（2026-11-27）

> 最近更新：2026-11-27。生产新库只执行 boot 资源目录的 `schema.sql → init_data.sql`；开发空库执行 `schema.sql → data.sql`。已汇总充值活动版本、储值批次、绩效、支付对账及补偿任务的全部结构与菜单。

- 默认租户1仅为系统管理租户，生产种子包含ROOT、管理员、完整菜单、11类通用字典及会员等级/标签开通模板；没有示例营业门店和固定开发租户。系统管理员初始密码按部署约定以 BCrypt 存储；其他新用户默认 `default_password`，首次改密时间均为NULL。
- `PresetRoleMenus.resolve` 是租户开通三类角色授权模板：租户管理员管理本租户用户/角色/部门和全部业务；店长管理日常运营、退款、经营查看及对账，支付配置/积分开关/提成规则/月结留给租户管理员；员工接待、收银及本人绩效查看。按权限编码选择按钮并递归补齐父目录，不再固定菜单ID。
- 新增DDL/ALTER/索引/注释必须汇总 `schema.sql`；系统菜单/字典种子汇总 `data.sql`；开发数据在development标记内。运行 `python scripts/sync_init_data.py` 生成角色授权SQL和 `init_data.sql`，提交前用 `--check` 校验。
- `BootstrapDataIntegrationTest` 使用真实PostgreSQL临时schema验证空库、幂等、不重置密码、开发租户归属、角色模板和实际租户/用户开通。新租户默认复制等级/标签，可选门店和字典；服务商品/分类/活动按业务维护。

## 储值批次、退款、净收入与绩效后续设计（2026-11-26）

> 最近更新：2026-11-26（历史交付时点）。A0/A1/B/C/D基础已落地，当次115项通过；后续能力和未完项以 `docs/hair-salon-implementation-plan.md` 为准，历史审查/验证在 `docs/archive/completed-work-2026.md`。旧开发重置建议不是后续任务任意清理当前库的授权。

- 新增 `docs/stored-value-performance-optimization.md`，同步原需求、实施计划、支付设计及P8/P9说明。普通充送改按充值批次比例核销，临期赠送优先；全退恢复原分配，部分退按原构成累计比例；退卡/已支付充值作废独立处理，积分沿用原流水回冲。
- 顾客本金面额与商家净入账价值分开：充1000送200、实际费6、净入账994，消费600扣本金500/赠送100，经营净值497。渠道费不得直接缩减顾客本金；复用支付 `feeAmount/merchantAmount/settleDate/feeSource`，实际净额缺失保留NULL/待确认，账单回填需审计。
- 支付成功与费用确认解耦：支付状态 `PAID`、对账状态 `PENDING` 独立存储；回调不带手续费时先入账顾客权益，`feeStatus=PENDING`；T+1/T+N查单/交易/资金/结算账单按渠道商户号+交易号幂等补费，未知不填0。充值费用在充值支付时发生，余额消费只做批次净值归属；订单直接渠道费用归属订单。后到费用默认只调整净值/财报，不自动降低员工劳动计提；退款先按顾客权益处理，手续费返还以渠道结果为准。
- 最终到账采用平台对账层：平台交易净额、平台结算到账、银行到账三层分别记录；周/月仅汇总已匹配结算批次，未对账/差异不平均回扣订单或会员批次。平台余额留存、提现、退款和其他资金变动通过结算批次桥接。
- 异步技术选型：当前不引入 RabbitMQ/Kafka；回调Inbox、支付任务、账单批次和差异记录落 PostgreSQL，`@Scheduled` 查单/账单补偿，条件更新/唯一键/退避重试保证幂等。未来任务积压或多消费者再评估RabbitMQ，高吞吐事件流才评估Kafka。
- 财报/日结/工作台/趋势/排行/CSV须与储值同次切换：权益总额、本金/赠送/积分面额、费前收入、费后消费净收入、资金流分列；充值不重复算消费收入。开发旧日结随重置清除；新模型已结快照保留，后到调整和重述另存，不做旧JSON兼容读取。
- P7推荐按独立订单行劳动基数计提，默认取会员价/营销折扣后、积分及本金/赠送支付前的行金额；充值销售默认按顾客实付本金或活动约定基数计奖。平台费不自动降低提成；显式选择净到账方案才进入资金待确认及差额审核。主助分摊、活动补贴、规则版本、退款/人员更正和结算台账见专项方案第7节，具体比例由商家配置。
- 后续月报酬关联提成结算，配置房租/水电/耗材/商品成本等归属月费用，计算月度经营净利润；工资与提成、采购与销售成本、净收入中的支付费用均防重复扣。缺项标暂估，审核关账和跨期调整可追溯。
- 实施顺序A0活动字段/版本/发布/快照，A1开发库重置/批次/资金/对账基础/确定性造数，B扣款/退款/退卡，C财报日结（与B同次切换），D绩效基础已交付；E月报酬/成本/利润、净到账提成、阶梯/补贴、完整报表、自动渠道账单和指定行退款为后续范围。新活动可显式选次月解冻，旧数据不迁移；卡项核销继续暂缓。种子场景通过真实业务Service/API执行并核对余额、退款、财报和绩效，勿把直接插入预期结果当成业务验收。

## 全局租户切换（2026-11-19）

- ROOT 顶栏统一选择租户，业务页不再重复显示租户筛选；未选租户显示提示，HTTP 业务请求缺少 X-Tenant-Id 时拒绝。租户管理、全局菜单、登录资料与改密使用登录租户范围，普通用户固定本租户。
- SalonTenantInterceptor 统一授权及校验租户存在、启用、未到期；框架仅提供通用 TenantContext，TenantLine、自动填充和字典翻译使用操作租户，登录身份不变。TenantContextRunner 已改为嵌套作用域。
- 财务 Mapper 绕过 TenantLine，Service 强制以操作租户覆盖客户端参数；字典管理与无租户列关联表补充归属校验。用户/部门全局 ID 缓存通过内部专用 Mapper 批量重建。
- 选择仅当前标签页、跨页面保持；切换确认后重置页面和收银草稿、取消旧请求、刷新积分能力；刷新页面或退出后重新选择。无需迁移，部署须同步框架、后端和前端。详细边界见 docs/global-tenant-switching.md。

> 最近更新：2026-11-19（管理员全局租户切换）

## 收银挂单与会员结算（2026-11-18）

- 收银台挂单列表复用 `POST /api/v1/orders/{id}/cancel`，按 `biz:order:cancel` 展示取消按钮并二次确认；取消当前取出的挂单同步清空购物车。取单保留当前收银门店，跨店需重新选择本店人员，保存/发起结算时更新订单门店归属；会员资料读取失败时提示错误。新开单支付失败/扫码取消后保留订单ID供继续结算，避免重试重复建单。
- `features/order/model/orderSettlement.ts` 统一积分上限与支付分配：租户开启积分且会员无待追回积分时，默认用完可用积分（至本单应收上限），至少100分起抵，100分=1元；会员余额仅优先展示和默认预填，收银员可自由切换现金/微信/支付宝等方式或移除余额行。修改积分沿用已选支付方式和手工分摊，不重新强制使用余额；纯积分订单允许空支付行，并保留支付偏好供恢复应收时使用。
- 结算表单采用 `react-hook-form` + `createOrderPaySchema`，校验积分门槛、余额、支付合计与现金投入；后端 `OrderServiceImpl#calcPay` 同步限制至少100积分起抵。

- 收银明细人员：`GET /api/v1/orders/staff-options?storeId=` 返回同租户启用且有门店范围的人员及角色默认身份。新增明细直接带入当前登录用户作为服务人员（未指定身份或角色冲突也使用此默认），明确 ASSISTANT 身份时带入助理栏；已有明细人员保持原分配。结算前主服务人员必填、助理选填且不能同人，直接支付与扫码出码前后端均校验。结算操作行“统一服务人员”打开 `OrderStaffBatchDialog`，仅确认后回填全部明细，取消不修改；日常不逐行显示必填红字，尝试结算后仅汇总提示并标记无效字段。
- 已结算订单通过 `POST /api/v1/orders/{id}/staff-correction`（`biz:order:staff-edit`）更正人员，完整提交明细及原人员以防并发覆盖，必填原因，行锁保护并写入 `salon_order_staff_change`；`GET /{id}/staff-changes`（`biz:order:view`）在详情显示前后分配、操作人及原因。默认管理员/店长可更正；挂单仍从收银台修改。迁移：`sql/migrate-order-staff.sql`，已有环境需执行并重新登录刷新权限。
- 订单记录“我的开单”传 `onlyMine=true`，后端从当前登录身份生成 `creatorId` 过滤 `create_by`，不接受客户端指定开单人；仍受租户与可见门店范围限制。
- 订单记录“我的服务记录”传 `onlyMyService=true`，后端从当前登录身份生成 `serviceStaffId`，通过有效明细的 `staff_id` 筛选订单（不含仅作为助理的明细），同一订单多条匹配仍只返回一条。前端与“我的开单”切换，重复点击当前筛选恢复全部；仍保留关键词、状态、租户与门店权限过滤，不新增数据库字段。

- 人员审核历史：`docs/archive/completed-work-2026.md`。更正受控回显原分配，保留未变更的原离店/停用人员，新分配须有效门店人员；更正仅改明细人员并审计前后ID。后续已实现P7规则快照、主助分摊、退款/更正反向台账及月结，不再按旧审核称“尚无提成”。

> 最后更新：2026-11-18（原人员回显修复、人员归属审核与后续提成汇总边界）

## P8/P9 财务、日结与经营报表（2026-11-13）

- 新增 `GET /api/v1/finance/report`（汇总、支付方式、每日趋势、门店/服务/商品/会员排行）、`GET /ledger/page`、`GET /ledger/export`、`GET /settlements/page`、`POST /settlements/add`、`GET /settlements/{id}/detail`；权限 `biz:finance:list/export/settle`、`biz:report:list`，ROOT 全权限。
- `FinanceService` 服务端重算可见门店白名单；租户管理员看本租户，其他用户仅按门店绑定关系过滤，不能因门店创建人扩大范围；客户端权限辅助字段被覆盖。日期按 Asia/Shanghai 自然日，最多366天，不允许未来日期；年度查询通过 trendPeriod=MONTH 返回每月趋势。
- 消费按支付成功时间、充值按到账时间、退款按成功时间；充值本金是预收款，赠送单列，会员余额/积分不计外部收款。本金期初/期末按会员归属门店的全部本金流水累计，历史资产须有对应流水。
- `salon_daily_settlement` 保存不可变快照，门店+营业日唯一；详情比较当前完整报表并标记日结后变更。`FinanceWorkspace` 复用财务/报表查询、CSV 导出和失败重试；工作台使用今日/月度真实指标。项目排行为退款前金额，不能直接作为员工最终提成基数。
- 迁移 `sql/migrate-p8-p9-finance.sql` 可重复执行，本机 PostgreSQL 已执行，其他环境须显式迁移。菜单默认授权 ROOT、TENANT_ADMIN、STORE_MANAGER，新租户开通同步授权；重新登录刷新 JWT 权限。详细口径见 `docs/p8-p9-finance-reporting.md`。
- P7 是下一核心阶段；2026-11-25补充其前置为储值批次/退款及财报口径联动，见本文顶部新方案。覆盖充值、商品、后续卡项销售及实际服务明细提成，租户/门店管理员按范围配置比例，ROOT 全权限；规则版本、逐项基数、主助分摊、退款回冲、结算审计及完整明细/汇总/排行/导出/回钻须具备。卡项核销继续暂缓。


## 退款积分与租户积分开关（2026-11-12）

- `GET /api/v1/member-settings/capabilities`（登录）；`GET /detail`（`biz:memberSettings:list`）；`PUT /update`（`biz:memberSettings:edit`）。业务配置→会员设置；管理员可改、店长只读。开关直接读租户表，审计表记录前后值。
- `GET /api/v1/orders/{id}/refund-preview?amount=`（`biz:order:refund`）预览资金及积分；`RefundPointService`统一预览/确认。订单行锁与状态占坑保护；同订单仅一笔处理中退款。
- 原抵扣和原奖励按累计成功资金比例分摊，末笔补差；纯积分订单0元全单退回。退回保留原有效期，已过期原批次增加30天宽限；奖励过期免扣、已用形成`pointDebt`，新奖励抵扣，欠账期间禁止积分抵扣。
- 流水9=退款退回、10=退款奖励回收、11=奖励抵扣待追回；VO包含`debtChangePoints`/`sourceLogId`；退款VO区分应回收/实扣/过期免扣/新增待追回。
- 支付开始保存`pointsEnabledSnapshot`/`pointRateSnapshot`及扫码流水JSON快照，异步确认沿用出码规则。积分关闭隐藏日常组件、停止新消费赠送/抵扣/人工调整，历史退款与过期继续。
- 存量迁移：`sql/migrate-refund-points-toggle.sql`（幂等，已有租户开、新租户关）；本地数据库已执行，其他环境需显式迁移。历史成功退款不追补旧奖励。
- 自动回归：`RefundPointsIntegrationTest`，设置`SALON_TEST_DB_URL`（JDBC URL）、`SALON_TEST_DB_USER`、`SALON_TEST_DB_PASSWORD`后执行`mvn -pl hair-salon-service -am test`；只在临时schema写数据并清理，渠道使用桩。

## 本轮前端可复用能力

- `shared/ui/SalonArtwork`：原创镜面/发丝 SVG，`animated` 可切换静态；遵循 reduced-motion，用于登录与工作台品牌区。
- `shared/hooks/useDialog`：Drawer/Modal 共用滚动锁定、焦点进入/恢复、Tab 边界、Esc 栈顶关闭和叠层顺序；面板统一 portal 到 body。
- `shared/ui/RequestError`：请求失败与真实空数据分开；权限失败展示说明与重新加载。旧ROOT服务/商品分页权限问题仍需在当前授权/操作租户下复测，不能按旧审查直接认定现存。
- 工作台现使用 `features/dashboard/ui/SalonDashboard`，仅展示已有接口的真实档案、订单和库存数据。收银在手机固定结算摘要、平板双栏、桌面三栏。
- 最新范围：退款积分回冲与积分开关已获授权并完成；卡项核销继续暂缓。

## 字典响应与展示（2026-11-12 核查）

- 字典修复包含后端与本地wj-framework，根因、响应契约和当次证据已压缩到 `docs/archive/completed-work-2026.md`。
- 统一契约：VO 字段 `@Dict(dictCode=...)` + Controller `@QueryDict`，响应保留 value 并增 `字段名_text`；用户/部门名翻译使用 `_name`。下拉仍走 `{value,label}`，请求仍提交 value。
- `DictAspect` 递归必须读取原始 VO，不能从序列化后的 List<Map> 获取待翻译对象，否则嵌套支付/退款/部门树丢失注解。
- 前端 `shared/lib/dict.ts#getDictText` 统一读取 `_text`，空值及框架未匹配的 `-` 显示「暂无」。收银、充值、工作台、积分/余额流水、支付配置与通用状态已对齐。
- 字典类型分组查询返回 `List<DictTypePageVO>`（MapStruct 转换）并翻译状态，避免 Form 作为展示出参。
- 现有系统字典共 11 类；充值状态、退款状态、赠送来源、菜单类型、数据范围仍为业务枚举，输入侧可选值继续受业务规则约束。

## 模块与包

- 单体多模块：`hair-salon-boot` / `system` / `auth` / `service`
- 根包 `com.wangjin.salon`；框架 `com.wangjin.*`（wj-framework）
- 统一响应：`com.wangjin.common.result.Result` / `PageResult`
- DB：PostgreSQL `hair_salon`；Redis；JWT 无状态

## 多租户 / 组织 / 门店模型

- **租户** `sys_tenant`：连锁品牌边界；开通事务：TENANT_ADMIN/STORE_MANAGER/STORE_STAFF + 管理员用户（绑 TENANT_ADMIN，不挂部门）+ 可选联合创建初始门店并绑定管理员；ROOT=系统管理员仅默认租户。部门与门店已解耦，开通不再建总部部门
- **部门** `sys_dept`：租户内可选组织树，由租户管理员自行维护；用户 `dept_id` 可空（亦可仅绑门店），非空时为 system 数据权限锚点
- **角色 data_scope**：ALL=1 / DEPT_AND_SUB=2 / DEPT=3 / SELF=4 / CUSTOM=5
- **门店** `salon_store`：业务门店档案，独立于 `sys_dept`；门店数据权限走 `salon_store_user`
- **会员** `salon_member`：`tenant_id` + `store_id`；列表/写操作按授权门店范围过滤
- **文件** `sys_file`：MinIO 元数据落库；业务表存 `object_key` 软关联；`is_public` 分公开/私有；权限走 `dept_id`+`create_by` 的 `@DataPermission`
- **菜单** `sys_menu` 全局共享（`wj.mybatis.ignore-tables` 含 `sys_menu`）
- **无公开注册**；登录 `POST /auth/login` 带可选 `tenantCode`（空/`default` → 租户 1）
- 初始密码：`wj.salon.default-password`；强制改密看 `last_password_change_time`（NULL=首次/重置后，始终生效；超 `password-expire-days` 为过期，默认 0=不启用）

## 后端接口清单

### 认证
- `POST /auth/login` - 登录（tenantCode/username/password）【公开】
- `GET /auth/me` - 当前用户（含 pwdResetRequired、avatar=objectKey）`isAuthenticated()`
- `POST /auth/change-password` - 改自己的密码 `isAuthenticated()`

### 系统
- `GET|POST|PUT|DELETE /api/v1/users` - 用户；`deptId` 可选 + 越权校验；`storeIds` 多选绑定门店；`system:user:*`
- `PATCH /api/v1/users/{id}/password` - 管理员重置（仍须改密）
- `PATCH /api/v1/users/me/password` - 自己改密
- `GET|POST|PUT|DELETE /api/v1/roles|menus` - 按钮级 `@PreAuthorize`；菜单列表 `GET /api/v1/menus` 支持 `keywords`/`path`/`perm` 模糊查询；菜单路由 `GET /api/v1/menus/routes` 按当前 JWT 权限过滤非按钮菜单并按 `meta.rank` 排序，返回 `perm/type`
- `GET|POST|PUT|DELETE /api/v1/dept` - `system:dept:*`；options 仅登录
- `GET|POST|PUT|DELETE|PATCH /api/v1/tenants` - 开通编排；`system:tenant:*`
- `POST /api/v1/files/upload|upload/batch`（落库返 `SysFileVO`，入参 biz/bizId/isPublic）/ `DELETE /{id}/delete` · `/delete/batch?ids=`（联动 MinIO，限本人/ALL）/ `GET /{id}/url`（私有桶统一预签名：公开不校验归属，私有校验归属）/ `GET /url?objectKey=`（统一预签名，展示用）/ `GET /page`（`@DataPermission`） - `isAuthenticated()`；业务表存 `object_key` 软关联

### 业务
- `GET|POST|PUT|DELETE /api/v1/stores` / `GET /api/v1/stores/options` - 门店；`biz:store:*`；列表/下拉按 `salon_store_user` 门店范围过滤（options 也允许会员相关权限 + `system:user:list` 调用，供用户表单选门店）
- `GET|POST|PUT|DELETE /api/v1/members` - 会员；`biz:member:*`；分页按 `store_id` 门店范围过滤 + `@QueryDict`
- `GET|POST|PUT|DELETE /api/v1/service-categories` / `GET /options` - 服务项目分类；`biz:serviceCategory:*`（租户级，无门店隔离）
- `GET|POST|PUT|DELETE /api/v1/services` / `GET /options` - 服务项目；`biz:serviceItem:*`（标准价/会员价/时长/discountable/commissionable）
- `GET|POST|PUT|DELETE /api/v1/goods-categories` / `GET /options` - 商品分类；`biz:goodsCategory:*`
- `GET|POST|PUT|DELETE /api/v1/goods` / `GET /options` - 商品；`biz:goods:*`（条码/销售价/成本价/stock_quantity 供 P5 扣减）
- `GET|POST|PUT|DELETE /api/v1/recharge-activities` / `GET /options` - 充值活动；`biz:rechargeActivity:*`（充X送Y档位，生效窗口过滤）
- `GET /api/v1/recharges/page|preview|{id}/pay-status` / `GET /{id}/detail` / `POST /add|wxpay/prepay|alipay/prepay|{id}/cancel` - 会员充值；`biz:recharge:list/view/add`（preview 按金额实时算赠送；add=手动确认收款即时入账；wxpay|alipay/prepay=直连扫码预下单返二维码内容，回调/查单自动入账；pay-status=扫码轮询；**cancel=取消待支付单**：条件更新 status 0->2 + 流水置 failed，perm 同 add）
- `POST /api/v1/pay/notify/wxpay/{tenantId}` - 微信支付回调【公开免鉴权 ignore-urls，NotificationParser 平台证书验签；应答按微信规范非 Result：200 SUCCESS / 4xx/5xx FAIL 触发重试】
- `POST /api/v1/pay/notify/wxpay-refund/{tenantId}` - 微信退款结果回调【公开免鉴权（notify/** 通配已覆盖零 yml 改动）；NotificationParser 验签解密 RefundNotification，refund_status=SUCCESS 走退款确认链路（幂等）、ABNORMAL/CLOSED 置退款单失败；应答协议与支付回调一致】
- `POST /api/v1/pay/notify/alipay/{tenantId}` - 支付宝支付回调【公开免鉴权；form 表单参数，支付宝公钥 rsaCheckV1 RSA2 验签；应答纯文本 success/failure（failure 触发 4m/10m/1h/6h… 重试）。**租户标识走路径段——支付宝/微信均不允许 notify_url 带查询串，?tenantId= 会触发 ACQ.INVALID_PARAMETER**】
- `GET /api/v1/orders/page|{id}/detail` / `POST /add|{id}/pay|{id}/refund|{id}/cancel` / `PUT /{id}/update` / `GET /{id}/refunds` - 收银订单；`biz:order:list/view/add/pay/cancel/refund`（挂单=status 0；结算=add/update+pay 两步；金额服务端算不信前端；**refund=P6 退款**：整单/部分金额，服务端贪心分摊先系统内后外部（余额->现金->银行卡->其他->微信->支付宝），微信/支付宝原路退回（绑 paid pay_record），余额退回先本后赠、积分按累计成功资金比例退回并回收原奖励，纯积分订单支持0元全单退积分；退款单整体生效/失败（0处理中 1成功 2失败）；refunds=退款记录含分摊明细；分页/详情透出 refundedAmount）
- `GET /api/v1/pay-configs/page|{id}/detail` / `POST /add|{id}/verify` / `PUT /{id}/update` / `DELETE /delete?ids=` / `GET /options` - 租户支付配置；`biz:pay:config:list/view/add/edit/delete/verify`（options=启用且 active 渠道，isAuthenticated；敏感字段 SM4 加密入库、detail 只回掩码；verify=保存即自检：微信直连调 V3 只读接口、manual 直通、其余本地校验保持 pending）
- `GET /api/v1/users/options` - 员工下拉（isAuthenticated，开单选服务人员）

## 可复用的后端方法/组件

- **@Dict / @QueryDict / DictAspect**（wj-framework common-web）- 响应字典补 `_text`，支持嵌套列表/对象及继承字段；通用字典与租户覆盖合并，ROOT 只查通用。
- **SysTenantService#saveTenant** - 事务开通租户
- **TenantContextRunner** - 临时切换租户写库/登录查人
- **SysUserService#getUserAuthInfo(username, tenantId)** - 登录鉴权
- **SysUserService#changeOwnPassword** - 写 `last_password_change_time=now`
- **SysUserService#isPasswordResetRequired** - NULL 或超期 → 须改密
- **SalonProperties** - 默认密码 + passwordExpireDays
- **@DataPermission** - Mapper 行级；**SecurityUtils** - 当前用户/租户/ROOT/数据范围
- **SalonStorePermissionService** - salon 业务门店范围：ROOT/ALL 全量；其他用户按 `salon_store_user.store_id` + 本人创建兜底过滤
- **SalonStorePort**（SPI，system 定义 / service 实现 `SalonStorePortImpl`）- 跨模块门店端口：`provisionInitialStore`（开通联合建店）、`syncUserStores`（用户绑多门店，全量覆盖）、`listUserStoreIds`（回显）；解 system↔service 循环依赖
- **RoleCodes**（Enum）- ROOT/TENANT_ADMIN/STORE_MANAGER/STORE_STAFF 预置角色编码 + `isPreset(code)`；编辑预置角色禁改 code、禁新建/改名 ROOT；同租户 code 唯一（DB `uk_sys_role_code_tenant` + TenantLine）
- **MemberLevelService#checkAndUpgrade(memberId)** - 等级升级检查：max(累计充值,累计消费) vs 启用等级 upgradeThreshold，只升不降；P4 充值 / P5 支付完成事务内调用
- **RechargeOrderService** - P4 充值核心：`preview(memberId,amount)` 赠送预览（活动门槛最高档优先，无活动走等级 rechargeGiftRate 兜底向下取整到分）；`create()` 建单 + 本金/赠送分流水（活动赠送冻结至次月，独立 bean `RechargeGiftUnfreezeExecutor` 保证占坑与流水同事务）+ 累计充值 + 升级检查；`unfreezeDueAll()` 跨租户解冻编排（`RechargeGiftUnfreezeJob` 每天 03:10，`wj.salon.recharge-unfreeze-*` 配置）
- **OrderService** - P5 收银核心：`savePending/updatePending` 挂单（明细快照 + 会员等级折扣按行 discountable 判定）；`pay()` 结算（条件更新占坑防并发 -> 积分抵扣 100分=1元 -> 余额支付先赠送后本金 -> 支付明细 -> 找零 -> 商品库存条件扣减防超卖 -> 送积分 实收×pointRate -> 累计消费 -> 升级检查）；`cancel()` 仅挂单可取消；金额全部服务端算，不信前端
- **Sm4Cipher**（service 模块 `util`）- 渠道密钥 SM4 加解密（Hutool CBC+随机IV，Base64(IV||密文)）；密钥 `wj.salon.pay.sm4-key`（32位hex，惰性校验不阻断启动）；**勿用 ECB**
- **WxpayV3Verifier**（service 模块 `pay`）- 微信 V3 只读验参（GET /v3/certificates，手写 SHA256withRSA 签名，不引 SDK）；二期 wechatpay-java 接入后可替换
- **WxpayConfigHolder**（service 模块 `pay`）- 每租户 RSAAutoCertificateConfig 缓存（构建时拉平台证书供回调验签，按配置 updateTime 自动失效重建）；**须在租户上下文内调用**；取 active 渠道配置统一走 `TenantPayConfigService#requireActiveConfig(channel)`
- **PayChannel SPI + WxpayChannelService + AlipayChannelService**（service 模块 `pay`）- 直连渠道抽象：`nativePrepay`（扫码下单返二维码内容，微信 code_url/支付宝 qr_code）/`queryByOutTradeNo`（查单归一 ChannelQueryResult：SUCCESS/NOTPAY/CLOSED 通用状态）；新渠道加实现即可
- **AlipayClientHolder**（service 模块 `pay`）- 每租户 DefaultAlipayClient 缓存（公钥模式 RSA2，网关 `wj.salon.pay.alipay-gateway-url` 正式/沙箱全局切换）；`normalizeKey` 剥 PEM 头尾归一密钥格式（Holder/回调验参/在线验参共用口径）
- **RechargePayConfirmExecutor**（service 模块 `pay`，原 WxpayRechargeConfirmExecutor 改名渠道无关）- 扫码充值确认（回调与查单共用，独立 bean 保证事务）：金额校验（实付 vs 下单，分）-> 充值单条件更新 0->1 占坑防并发 -> `settleRecharge` 入账 -> record pending->paid；占坑失败=幂等跳过
- **AlipayParamVerifier**（service 模块 `pay`）- 支付宝在线验参：trade.query 查哑单号（VERIFY+时间戳），返回 ACQ.TRADE_NOT_EXIST 即 网关+AppID+应用私钥+支付宝公钥 全通；签名类错误->invalid、网络异常->保持 pending
- **RechargeOrderService#settleRecharge(order)** - 充值入账公共链路（本金/赠送流水+冻结+累计充值+升级检查），手动确认与渠道回调确认共用
- **PayQueryCompensateService / PayQueryCompensateJob**（原 WxpayQueryCompensate* 改名泛化）- 查单兜底：注入 `List<PayChannel>` 逐渠道扫 pending 流水（下单满5分钟）查渠道，SUCCESS 走确认链路、CLOSED/超时2小时置 failed；开关 `wj.salon.pay.query-*`
- **TenantPayConfigService** - 租户支付配置：敏感字段加密入库 + detail 掩码（apiV3KeyTail/hasXxx）+ 编辑留空保持原值（NOT_NULL 策略）+ 验参输入变更自动回 pending + verify 状态流转（pass->active / 拒绝->invalid / 网络异常->保持 pending）
- **MinioService**（wj common-minio）- upload/delete/getPublicUrl/getPresignedUrl
- **SysFileService** - `uploadAndSave`（传 MinIO + 落 sys_file，落库失败补删避免孤儿）/ `delete`（逻辑删 + 删 MinIO，限本人/ALL）/ `getAccessibleUrl`（私有桶统一预签名：公开不校验归属 / 私有校验归属）；sys_file 走 `@DataPermission`
- **MemberAssetService#expireMemberPoints(memberId, now)** - 单会员过期积分清零（事务内条件置零批次+写 changeType=8 流水+原子扣 points，幂等）；`MemberPointService#expireDuePoints()` - 跨租户编排入口（逐租户 TenantContextRunner）；`MemberPointExpireJob` - 定时任务（@Scheduled，默认每天 02:00）

## 权限与菜单（种子）

- 模型：目录/菜单 type=1/2 `perm=NULL`（只存 path/component）；按钮 type=4 挂 perm
- 按钮 perm（每资源）：`:list` 查看列表 / `:view` 查看详情 / `:add` / `:edit` / `:delete` / `:status` 改状态 / `:password` 重置密码 / `:assign` 角色分配菜单
- 公用接口 `isAuthenticated()`（不挂 perm）：各 `options` 下拉、`/me`、`/me/password`、`/menus/routes`
- 按钮 id：用户 21-27、角色 31-37、菜单 41-45、部门 51-55、字典 61-65、租户 71-76、门店 91-95、会员 101-105（另 106-110 会员资产：余额/积分调整与流水、打标签）、会员等级 111-115、会员标签 121-125、服务分类 131-135、服务项目 141-145、商品分类 151-155、商品 161-165、订单 181-185（biz:order:list/view/add/pay/cancel，挂收银开单 166）、充值记录 186-188（biz:recharge:list/view/add，挂 168）、充值活动 189-193（biz:rechargeActivity:*，挂 169）
- 目录/菜单结构（2026-08-17 重组，迁移脚本 `sql/migrate-menu-restructure.sql`，幂等可重跑）：按「强业务/弱配置」分层--会员信息 17(/member-info, rank10)>会员管理 10；服务商品管理 18(/service-goods, rank20)>服务项目 14/商品管理 16；门店管理 8(/store, rank30)>门店列表 9；业务配置 19(/biz-config, rank40)>会员等级 11/会员标签 12/服务分类 13/商品分类 15（低频主数据配置）；系统管理 1(rank100) 不变。perm 全部未变
- 前端侧栏：叶子按 perm 映射本地路由（`MainLayout.tsx frontendPathByPermission`），目录 icon 须用 `iconByMetaName` 已有名（peoples/shop/office-building 等），新目录名如需新图标须同步前端映射
- 预置角色菜单：ROOT 全量；店长（data_scope=1）用户全+部门(查/增/改)+门店(查/增/改)+会员/等级/标签全按钮+资产调整+服务商品全按钮+收银全按钮+充值记录/充值活动全按钮；店员会员(查/增/改)+打标签+流水查看+服务商品(查)+收银(list/view/add/pay 无 cancel)+充值记录(list/view 无 add，充值涉资金由店长操作)。菜单目录：收银中心 20(/trade)>收银开单 166(biz/cashier)；会员信息 17>充值记录 168；业务配置 19>充值活动 169
- 默认 `sql.init.mode=never`：重置跑 `sql/truncate-all.sql` 再 `data.sql`

## 关键配置

- `wj.security.jwt.ignore-urls` - 仅 `/auth/login` 等公开（已去掉 register）
- `wj.mybatis.tenant-enabled` / `data-permission-enabled` / `ignore-tables`（含 sys_menu）
- `wj.salon.default-password` / `wj.salon.password-expire-days`（默认 0 关闭过期；设 90 等即启用）
- `wj.salon.pay.sm4-key` - 支付渠道密钥 SM4 加密密钥（32位hex；生产必须覆盖；变更致存量密文不可解，需换钥重灌）
- `wj.salon.pay.notify-base-url` - 支付回调基地址（公网 HTTPS；本地开发内网穿透；下单拼接 `{base}/api/v1/pay/notify/{channel}?tenantId={id}`，空则扫码下单报错）
- `wj.salon.pay.alipay-gateway-url` - 支付宝网关（默认正式 `https://openapi.alipay.com/gateway.do`；沙箱联调切 `https://openapi-sandbox.dl.alipaydev.com/gateway.do`，配套沙箱控制台 APPID/密钥 + 「支付宝沙箱钱包」App 扫码）
- `wj.salon.pay.query-enabled` / `query-cron` - 查单兜底任务（渠道无关，默认启用，每 2 分钟；扫 pending 流水防回调丢失）
- `wj.salon.point-expire-enabled`（默认 true 启用积分过期清零）/ `wj.salon.point-expire-cron`（默认 `0 0 2 * * ?` 每天 02:00）；定时任务跨租户须 `TenantContextRunner` 逐租户切换
- **积分功能总开关（已实现）**：按租户启停，关闭后隐藏日常积分界面并禁止新消费积分与人工调整，保留历史售后；存量开启、新租户关闭。累计比例、30天宽限与待追回规则见 `docs/refund-points-and-feature-toggle.md`。
- `wj.minio.*` - common-minio；`public-read=false`（私有桶，全预签名 + `getAccessibleUrl` 归属校验；存量桶须 `mc anonymous set none`）；`default-expiry-seconds=86400`（与 JWT `expire-seconds` 对齐）；`endpoint-enabled=false`（用 SysFileController）；本地 Docker `../wj-framework/docs/minio-deploy.md`
- 文件字段约定：业务表（如 `sys_user.avatar`）存 `object_key`；`UserPageVO` 返回时转预签名 URL；表单回显给 object_key，预览调 `GET /files/url?objectKey=`

## 最近更新

- 2026-11-18: 会员等级新增 cardTemplate（auto/lilac/silver/gold/plum/black-gold）与 levelType（REGULAR/ACTIVITY），新增/编辑可选择系统内置卡面，保留自选图片；新增黑金「尊享会员」卡面。常规等级和活动等级分区展示，会员下拉按类型分组，活动会员须手动指定且不参加自动升级。默认普通/银卡/金卡/钻石/尊享服务折扣为 10/9.8/9.5/9.3/9 折，商品为 10/10/9.9/9.8/9.7 折，积分倍率 1/1/1.1/1.2/1.3，等级充值赠送默认均为 0；新客体验为服务 9.8 折、商品原价、积分 1 倍。新租户复制等级时保留内置卡面和分类，不复制其他租户的自选文件。存量迁移 sql/migrate-member-level-defaults.sql，保留等级 ID、会员归属和自选贴图；权益及活动使用边界见 docs/member-level-defaults.md。

- 2026-11-18: 会员等级列表、编辑预览与会员详情统一复用 MemberLevelCard（银行卡比例 SVG 渐变细线纹理，按等级匹配配色）。等级新增 cardImage（salon_member_level.card_image，存文件 objectKey；全量表单显式 null 恢复内置卡面），自选贴图复用 fileApi.upload 的 member-card 目录，isPublic=1 作为同租户共享品牌素材（实际仍为私有桶、租户过滤查询与预签名展示）。详情接口增加 memberLevel VO，直接返回当前所属等级（含停用等级），空/已删等级仍可打开档案。存量库先执行 sql/migrate-member-level-card.sql；原接口路径与权限不变。

- 2026-11-12：退款积分与租户积分开关实施完成。新增会员设置、预览、批次回收、待追回、扫码快照、迁移与13项PostgreSQL集成回归；本地数据库已升级。前端构建/lint和后端打包通过。
- 2026-11-12：全系统 11 类字典核查与修复。收银支付/退款明细改读 `payMethod_text`，wj-framework DictAspect 从原始 VO 递归，补齐充值/会员详情、通用状态及支付配置翻译入口；工作台状态改读 `status_text`；字典类型分组查询改返回 VO。新增 `shared/lib/dict.ts#getDictText` 与 `docs/archive/completed-work-2026.md`。
- 2026-11-12：UI首轮完成和旧缺口审查已归 `docs/archive/completed-work-2026.md`；退款积分/开关随后同日已实施（见当前积分契约），旧“未实现”描述不再适用。卡项核销明确暂缓；当前待办只看实施计划。
- 2026-08-28: **P6 订单退款落地**（payment-design §9 阶段5）。新表 `salon_refund_order`（退款单头：退款总额/积分退回/余额退回/原因/状态 0处理中 1成功 2失败）+ `salon_refund_payment`（分摊明细，含渠道侧字段 fee_amount/fee_returned/渠道退款单号/退款处理状态；外部渠道行绑 pay_record_id）；存量库跑 `sql/migrate-p6-refund.sql`（幂等：两表 + point_change_type 字典加 9=退款退回 id69 含租户副本 + 按钮 200 biz:order:refund 挂 166 店长授权店员不给 + 注释刷新），跑后重启刷 Redis 字典缓存。**退款单是整体生效/失败的事务边界**：`OrderRefundServiceImpl.apply`（校验可退=received-已退-处理中 -> 贪心分摊先系统内后外部：余额->现金->银行卡->其他->微信->支付宝 -> 落单+分摊行 -> 渠道行调退款 API 事务内失败整体回滚 -> 无异步渠道行同步 confirm）；微信 PROCESSING 由回调 `POST /pay/notify/wxpay-refund/{tenantId}`（`WxpayRefundNotifyService`，复用 notify/** ignore 通配）或查单兜底 `RefundQueryCompensateService`（并入 PayQueryCompensateJob 同 cron）驱动 `OrderRefundConfirmExecutor.confirm`（独立 bean 事务：退款单 0->1 占坑幂等 + 积分退回 changeType=9 写新批次 + 余额退回**先本后赠**（与扣款先赠后本对称，桶流水 changeType=4 bizType=REFUND）+ 订单状态流转（累计退款达 received 置 3 否则 2）+ pay_record 全额退光置 refunded）；渠道失败 `fail()` 置 2 系统内不生效可重新发起。积分退回条件=资金全额退光时一并退（部分退款不动）。**PayChannel SPI 扩 refund/queryRefundStatus**（支付宝 alipay.trade.refund 同步 fund_change=Y|N 均成功、微信 V3 RefundService create/queryByOutRefundNo 状态归一 SUCCESS/PROCESSING/FAILED）；`PayProperties.buildNotifyUrl(channel, tenantId)` 公共化（充值/订单/退款三处消重）。前端：OrderRefundDialog（金额默认全额+全部退款快捷+原因必填+处理中提示）、OrderRecords 行退款按钮+状态筛选 2/3、OrderDetailDrawer 退款按钮+已退款金额格+退款记录卡（分摊明细渠道状态）、MemberPage 积分类型映射加 9。刻意不做：按行退款/充值退款/审批流/提成扣回（见 payment-design §9 阶段5 尾部）。
- 2026-08-28: **订单收银台扫码落地**（payment-design §9 阶段4；充值同链路泛化到订单）。接口：POST /orders/{id}/prepay（组合支付含微信2/支付宝3行时出码，渠道按 payMethod 推导，表单快照 JSON 存流水新列 biz_form）+ POST /{id}/prepay-cancel（关流水订单保持挂单）+ GET /{id}/pay-status（轮询），perm 均 biz:order:pay 零新菜单；存量库重跑 sql/migrate-pay-fee-fields.sql（幂等加 biz_form 列）。**两阶段确认**：出码=calcPay 全量校验（与结算同口径）+库存预检+关旧流水+out_trade_no=订单号-P序号；确认=OrderPayConfirmExecutor（订单占坑 0->1 + 反序列化 biz_form 重放 OrderService.settle，与手动结算同链路）。**PayConfirmDispatcher**（pay 包）按 bizType 分发充值/订单 executor，微信/支付宝回调（NotifyService）与查单补偿（PayQueryCompensateService）统一入口，新业务类型加分支。**金额口径修正**：ChannelQueryResult 拆 totalFen（校验锚点：微信 total/支付宝 total_amount）+payerTotalFen（记录：微信 payer_total/支付宝 buyer_pay_amount）；微信回调/查单校验从 payer_total 改 total（修立减金误拒隐患）；payer_amount 回调/查单落库（fenToYuan）。互斥：挂单 updatePending 遇 pending 扫码流水拒绝；取消挂单/取消扫码同步关流水。前端：OrderPayDialog 加扫码视图（payConfigApi.options 动态判断渠道、QrCode+3秒轮询+取消回表单不关弹窗、多扫码行报错、下拉标注（扫码））；CashierWorkbench 拆 onPrepay（落单+出码）/onPaid（轮询成功清理）回调。OrderServiceImpl 的 settle 从 pay() 抽出（含 calcPay 纯校验 PayContext record），行为等价；hutool JSONUtil.toBean(bizForm, OrderPayForm.class) 嵌套 List 泛型可用。
- 2026-08-28: **支付流水手续费/实收字段落地**（`salon_pay_record` 加 5 列，schema.sql + `sql/migrate-pay-fee-fields.sql` 存量库幂等迁移）。口径拍板：`amount`=订单金额（商家应收，入账与回调校验锚点）；`payer_amount`=用户实付（微信 payer_total/支付宝 buyer_pay_amount，平台补贴优惠时小于订单金额，**仅留痕解释不参与入账**——平台券用户少付但商家足额收）；`fee_amount`/`merchant_amount`/`settle_date` 统一可空——**直连（支付宝/微信）回调不带手续费**（支付宝 receipt_amount 扣的是优惠不是手续费，手续费结算时才扣），服务商（收钱吧/富掌柜）回调带 fee/merchant_amount 直接落库，直连由 P8 拉对账单回填（`fee_source` 区分 callback/bill）；报表老板到手口径取 `merchant_amount`，**禁止按下单金额×费率自行算手续费**（活动费率/减免算不准）。优惠策略：渠道侧（支付宝/微信商家后台）不配商家券，优惠统一走系统内（储值/积分/P21 优惠券），防对账缺口。遗留：`ChannelQueryResult.payerTotalFen` 注释暴露微信(payer_total)/支付宝(total_amount)校验口径不统一，顾客用微信立减金时 payer_total<total 会**误拒入账**——修正与 payer_amount 回调填充（动 5 类）合并到订单收银台扫码时一次改完。
- 2026-08-28: **支付宝当面付直连落地**（充值场景，微信商户号暂无法获取转攻支付宝，沙箱可联调）。引官方 SDK `alipay-sdk-java 4.40.202.ALL`（公钥模式 RSA2，零表结构变更——复用 `salon_tenant_pay_config` 的 appId/mchId(PID)/privateKey(应用私钥)/platformPublicKey(支付宝公钥) 与 `salon_pay_record` 流水）。渠道层：`AlipayClientHolder`（每租户 DefaultAlipayClient 缓存，`normalizeKey` 兼容裸 Base64/PEM 两种粘贴格式）+ `AlipayChannelService`（precreate 出 qr_code / trade.query，trade_status 归一 SUCCESS/NOTPAY/CLOSED；金额口径=total_amount）。**渠道无关化重构**（微信链路同步受益）：`WxpayRechargeConfirmExecutor`→`RechargePayConfirmExecutor`；`WxpayQueryCompensateService/Job`→`PayQueryCompensateService/Job`（注入 List<PayChannel> 逐渠道扫流水，配置项改 `wj.salon.pay.query-*`）；`prepayWxpay`→`prepayScan(channel)`（Controller `POST /recharges/wxpay|alipay/prepay`）；`RechargeWxpayPrepayVO`→`RechargePrepayVO`（前端 rechargeTypes/rechargeApi 同步，`scanPrepay(channel,payload)`）；`WxpayChannelService` 查单状态同步归一；active 配置获取抽 `TenantPayConfigService#requireActiveConfig(channel)`。回调：`PayNotifyController` 加 `POST /pay/notify/alipay`（form 参数→**剔除 tenantId 后** `AlipaySignature.rsaCheckV1` RSA2 验签→TRADE_SUCCESS/TRADE_FINISHED 走确认链路；应答纯文本 success/failure）。在线验参：`AlipayParamVerifier`（trade.query 哑单号 VERIFY+ts，ACQ.TRADE_NOT_EXIST=四元组全通），TenantPayConfig verify 支付宝分支接入（原「保持 pending」占位替换）。**沙箱联调**：yml `wj.salon.pay.alipay-gateway-url` 切 `https://openapi-sandbox.dl.alipaydev.com/gateway.do`；沙箱控制台（open.alipay.com/develop/sandbox）拿 APPID/PID，用「支付宝开放平台密钥工具」生成 RSA2 密钥对（应用公钥填沙箱→得支付宝公钥），扫码用「支付宝沙箱钱包」App（买家账号沙箱控制台领）。前端：RechargeDialog 扫码选项泛化（active alipay 渠道时加「支付宝扫码（自动到账）」payMethod=3），出码视图按渠道区分文案。下一步：订单收银台扫码（微信+支付宝，复用 PayChannel+record）、C 端 JSAPI。
- 2026-08-26: 微信 Native 直连落地（充值场景，payment-design.md §9 阶段3 第一步）。引官方 SDK `wechatpay-java 0.2.17`（core 传递依赖）。新表 `salon_pay_record`（支付流水：下单即 pending、回调/查单确认 paid；`uk(tenant_id,out_trade_no)`、biz_type 1充值/2订单预留、raw_payload 留痕）+ `salon_recharge_order` 加 status 列（0待支付 1已支付，默认1兼容存量；migrate=`sql/migrate-wxpay-native.sql`）。渠道层：`PayChannel` SPI（nativePrepay/queryByOutTradeNo）+ `WxpayChannelService`（Native 下单 code_url、金额元转分、查单归一）；`WxpayConfigHolder` 每租户 RSAAutoCertificateConfig 缓存（构建拉平台证书供回调验签，updateTime 失效重建）。充值两态化：`prepayWxpay`（POST /recharges/wxpay/prepay：建单 status=0 不入账 + record pending + 微信下单，事务内外部调用失败整体回滚）+ `WxpayRechargeConfirmExecutor`（回调/查单共用确认：金额校验 -> 充值单条件更新 0->1 占坑 -> settleRecharge 入账（与手动确认共用，从 create 抽取）-> record paid；幂等）+ `GET /recharges/{id}/pay-status` 轮询。回调：`PayNotifyController` POST /api/v1/pay/notify/wxpay?tenantId=（**免鉴权 ignore-urls，应答按微信规范非 Result**；tenantId 由下单时 notify_url 带参，验签兜底防伪造）-> `WxpayNotifyService`（TenantContextRunner 切租户 -> NotificationParser 验签解密 -> 确认链路）。查单兜底：`WxpayQueryCompensateJob`（每2分钟，`wj.salon.pay.wxpay-query-*`）扫 pending 流水（下单满5分钟）查渠道：SUCCESS 确认、CLOSED/超时2小时置 failed。微信直连必填补 **appId**（Native 下单必需，前后端校验同步）。前端：`qrcode` 依赖 + `shared/ui/QrCode`（本地生成不外发）；RechargeDialog 有 active wxpay 渠道（pay-configs/options）时加「微信扫码（自动到账）」选项 -> prepay -> 二维码视图 + 3 秒轮询 -> 成功自动刷新。遗留：待支付充值单（顾客未付超时）状态列展示 P8 对账统一处理；**PayNotifyController 中 wechatpay RequestParam 与 Spring @RequestParam 同名冲突用全限定名**。下一步：订单收银台微信扫码（复用 PayChannel+record，pay() 支付明细接渠道确认）、支付宝当面付。
- 2026-08-25: 支付渠道配置第一步落地（payment-design.md §9 阶段2「加密组件前置」+ §7.1 表）。新表 `salon_tenant_pay_config`（一租户一渠道一条，`(tenant_id, channel)` 唯一；敏感字段 SM4 加密；营业执照/证书走 MinIO object_key 软关联；schema.sql + `sql/migrate-pay-config.sql` 存量库幂等迁移）。加密组件：`Sm4Cipher`（Hutool SM4 CBC+随机IV，密文=Base64(IV||密文)，密钥 `wj.salon.pay.sm4-key` 惰性校验）+ `PayCryptoProperties`，零新增依赖（hutool-all 5.8.27 + bcprov 1.78.1 已在依赖树）。验参自检：`WxpayV3Verifier`（JDK HttpClient 手写 V3 签名调 GET /v3/certificates，200=三元组匹配；不引 SDK，二期 wechatpay-java 可替换）；verify 状态流转 pass->active / 渠道拒绝->invalid / 网络异常->保持 pending / manual 直通 active / 支付宝与聚合暂本地校验保持 pending（SDK 接入后补在线验参）。后端 TenantPayConfig 全套（detail 掩码不回显明文 apiV3KeyTail/hasXxx；编辑敏感字段留空=保持原值；验参输入变更自动回 pending；渠道禁改须删除重建）。字典 pay_channel(131-136)/pay_settle_type(141-143)/pay_config_status(151-153)（type id 9/10/11，含租户 2084880957290426370 副本 id+1000）；菜单 170 挂业务配置 19 + 按钮 194-199（biz:pay:config:*，店长授权、店员不授权）。前端 features/pay-config（types+动态 schema 按渠道必填）、payConfigApi、PayConfigPage（渠道联动字段显隐/敏感字段留空保持+尾4位提示/证照上传 fileApi biz=pay-config/保存后自动 verify 弹结果+重新验证/列表行验证按钮）、router `/biz/pay-config` + MainLayout 映射（icon credit-card）。存量库跑 migrate 后需重启应用刷新 Redis 字典缓存。
- 2026-08-24: P4 会员充值 + P5 收银开单一期落地。新表 `salon_recharge_activity`/`salon_recharge_order`/`salon_order`/`salon_order_item`/`salon_order_payment`（schema.sql + `sql/migrate-p4-p5-recharge-order.sql` 存量库幂等迁移）；`salon_member` 补 total_recharge_amount/total_consume_amount。字典 pay_method/order_status（含租户 2084880957290426370 副本 id+1000）。后端：RechargeActivity/RechargeOrder/Order 三 Controller（路径规范 id 居中）、`MemberLevelService.checkAndUpgrade`（升级口径 max(累计充值,累计消费) 只升不降）、`RechargeGiftUnfreezeJob`（活动赠送冻结至次月每天 03:10 解冻，单笔事务独立 Executor bean 防自调用失效）、`OrderServiceImpl.pay`（条件更新占坑防并发重复结算；余额支付先赠送后本金；积分抵扣 100分=1元；商品库存条件扣减防超卖；消费送积分+累计消费+升级检查）；SysUserController 加 /options 员工下拉；ServiceItem/Goods OptionVO 补 discountable、OrderItemVO 补 staffId/assistantId 供取单回填。前端：rechargeApi/orderApi、RechargeActivityPage、RechargeRecordPage、CashierPage（收银台三栏：会员搜索/挂单取单 + 明细改价改量选服务人员 + 选品；订单记录 tab）、MemberPage 充值弹窗（RechargeDialog 活动档位+赠送实时预览 preview 接口）、users/options；router+MainLayout perm 映射（biz:order:list->/biz/cashier 等，icon shopping-cart/receipt/wallet/ticket）。支付一期 manual 手动确认（payment-design.md §9），渠道直连二期引 wechatpay-java + alipay-sdk-java 官方 SDK 按 PayChannel SPI 接入。P5 剩余：卡项核销（依赖 P3）、小票打印（依赖 P10）。
- 2026-08-17: 菜单结构重组二次调整（`sql/migrate-menu-restructure.sql` 已合并，幂等可重跑）：按「强业务/弱配置」拆出**业务配置**目录 19(/biz-config, rank40, icon=tree)>会员等级11/会员标签12/服务分类13/商品分类15（低频主数据配置，从 17/18 迁出）；会员信息 17 只剩会员管理 10；服务商品管理 18 剩服务项目 14+商品管理 16（redirect 改指 /service-goods/service）。perm 全部不变（前后端零改动）；店长/店员与其他租户角色按持有子菜单自动补挂目录（店员因持有分类查看权限现也可见 19）。data.sql/project_context 同步。
- 2026-08-07: P2 服务项目与商品主数据落地。4 表 `salon_service_category`/`salon_service`/`salon_goods_category`/`salon_goods`（租户级 `BaseTenantEntity`，无门店隔离）。服务项目 entity `SalonServiceItem`（@TableName("salon_service")，避开 `ServiceService` 叠词，service/controller 命名 `ServiceItem`）；商品 `SalonGoods`->`GoodsService`。各全套 CRUD（page/{id}/form/add/{id}/update/delete/options）复用 MemberLevel 模板 + `@PreAuthorize` + MapStruct。字段：服务（standardPrice/memberPrice/duration/discountable/commissionable）、商品（barcode/salePrice/costPrice/stockQuantity 供 P5 扣减，完整进销存见 P17）。菜单 13-16 + 按钮 131-165（biz:serviceCategory:*/biz:serviceItem:*/biz:goodsCategory:*/biz:goods:*），店长全权限、店员仅 list/view。schema.sql + data.sql（租户1 默认分类6+4+示例服务3+商品2，租户2 默认分类）+ `sql/migrate-p2-service-goods.sql`（存量库）。前端 features/service+goods types、serviceApi/goodsApi、4 Page（复用 MemberLevelPage）、router 4 路由、MainLayout perm/icon 映射（folder-tree/scissors/shopping-bag）。服务人员绑定/商品销售规则属 P5 未做。计划文档 P1✅/P2🔄，四功能（等级升级/消费送积分/充值赠送档位/充值冻结）归入 P4/P5 明细 + §5.1 加升级口径决策。
- 2026-08-06: 积分过期时间改为按天。Java 层 `expireTime` 由 `LocalDateTime` 改为 `LocalDate`（`SalonMemberPointLog`/`MemberPointLogVO`/`MemberPointAdjustForm`/`MemberAssetService.changePoints` 参数）；**DB 列 `expire_time` 保持 `timestamp` 不变**（`LocalDate` 映射 timestamp 列：按天存当天 00:00:00、读取取日期部分，未来需要时分秒时无需改列）；过期判定改 `expireDate < today`（**选当天则在当天24:00后过期**，定时任务次日扫到即清零）；前端积分过期选择改 `type="date"`（去掉 `datetime-local`），提交无需转换。规范（CLAUDE/AGENTS §8 + react-solo-architect 第15条）：时间字段**优先按天** `type="date"`，**禁用 `type="datetime-local"`**（空值占位 `--:--` 丑），确需时分秒用 `type="date"`+`type="time"` 组合。
- 2026-08-06: 会员积分过期清零定时任务。`SalonMemberPointLog` 批次模型（remainingPoints/expireTime/sourceLogId）已就绪、changeType=8=过期清零已预留，补齐到期执行逻辑：`MemberPointExpireJob`（`@Scheduled`，`wj.salon.point-expire-enabled` 默认开 / `point-expire-cron` 默认 `0 0 2 * * ?` 每天 02:00；启动类加 `@EnableScheduling`）-> `MemberPointService.expireDuePoints()`（查启用租户逐个 `TenantContextRunner.run` 切上下文——**定时任务无登录态，`WjTenantLineHandler` 会把非忽略表回落到默认租户1，故必须逐租户切换**）-> `MemberAssetService.expireMemberPoints(memberId, now)`（单会员事务：扫 `expireTime<=now` 且 `remainingPoints>0` 的获得类批次，条件置零 `SET remaining_points=0 WHERE id=? AND remaining_points=?` 幂等防并发/重复执行，逐批写 changeType=8 流水 `sourceLogId` 指向源批次、`remark="积分到期清零"`，`member.points` 用 `setSql("points = points - ?")` 原子扣减；不引分布式锁，靠条件置零+原子扣减天然幂等）。前端积分流水 changeType 数字改中文映射（8=过期清零 可见）。
- 2026-08-17: 开通租户按字典类型同步。`TenantForm` 新增 `syncDictTypes`（类型编码列表，空则不同步字典）；`SysDictService.copyFromDefaultTenant(targetTenantId, typeCodes)` 从默认租户复制类型+字典项（目标已有该类型字典项则整体跳过，幂等；雪花 id；复制后 refreshDictCache），在 `bootstrapTenant`（TenantContextRunner 内）调用。新接口 `GET /api/v1/dict/types/options`（isAuthenticated，返回通用租户1启用类型 Option<code,name>，天然去重）。前端 TenantPage 开通表单：同步模块去掉无效的 dict 项（保留 memberLevel/memberTag），新增「同步字典」类型勾选区 + 全选/全不选按钮（打开弹窗拉取类型并默认全选）。
- 2026-08-17: 字典回到「通用(默认租户1)+租户覆盖」模式（对齐 wj-framework f3b3931 DictAspect：翻译合并通用键 `system:core:dict:{typeCode}` 与租户键 `system:core:dict:{typeCode}:{tenantId}`，同 value 租户覆盖通用，ROOT 只看通用）。本仓适配：`SystemCacheServiceImpl.refreshDictCache` 按 (typeCode,tenantId) 分键写入（租户1=通用无后缀）；`SysDictServiceImpl.listDictOptions` 通用+本租户合并（ROOT 只通用，缓存 miss 回退 DB 两段查询）；字典/字典类型分页与 `listByGroupCode` 非 ROOT 锁定本租户（原为清空 tenantId，防副本混排）。种子：`data.sql` 与 `sql/migrate-dict-tenant-overlay.sql` 为租户 2084880957290426370 补字典副本（INSERT..SELECT 自租户1，id+1000，NOT EXISTS 幂等）；**约定后续每次字典种子 SQL 必须同步加该租户副本**。迁移后重启应用（DevDataInitializer.refreshAll 重建缓存）。字典维护仍仅 ROOT；契约型字典 value 不得偏离通用。
- 2026-08-06: 多租户通用数据同步。补齐租户 2084880957290426370 的 P1 通用数据（会员等级 1005-1008 / 标签 2007-2012 / 4类字典 dict_type 103-106 / dict 105-129）到 data.sql + migrate；约定后续通用数据 SQL 同步两租户（1 + 2084880957290426370）。开通租户同步机制：TenantForm.syncModules（dict/memberLevel/memberTag，空默认全部），bootstrapTenant 按勾选从默认租户复制（字典 dictService.copyFromTenant；等级/标签走新 SPI SalonMemberPort--system 定义/service 实现，TenantContextRunner 切源租户读+当前租户写，幂等）；前端 TenantPage 表单加“同步通用数据”多选。
- 2026-08-06: Controller 路径规则调整——`{id}` 居中（`/{id}/form`、`/{id}/detail`、`/{id}/update`、`/{id}/status`、`/{id}/password`、单删 `/{id}/delete`），新增统一 `POST /add`（不再裸 `POST` 根），删除批量 `/delete?ids=`；多级资源子动作同样 id 居中（`/types/{id}/form`、`/types/add`、`/types/{id}/update`）。后端 9 个 Controller + 前端 `systemApi.ts` 全量同步；`CLAUDE.md`/`AGENTS.md` 规范更新。原“动作前置 `/form/{id}`”规则废止
- 2026-08-05: 管理员跨租户/门店筛选。ROOT 登录在门店/会员/用户/角色/部门/字典列表显示「租户筛选」（会员/用户另加「门店筛选」，门店下拉跟随所选租户）；租户管理员在会员/用户列表显示「门店筛选」（本租户全量）；店长/店员不显示筛选条件。后端：各列表 query 加 `tenantId`（会员/用户加 `storeId`），**非 ROOT 一律清空 tenantId**（TenantLine 自动限本租户，防越权），ROOT 传时显式 `tenant_id` 过滤（XML `SalonStoreMapper`/`SalonMemberMapper`/`SysUserMapper` + Wrapper `SysRole`/`SysDept`/`SysDict`/`SysDictType`，会员 XML 加 `store_id`）；门店 options `GET /api/v1/stores/options` 加可选 `tenantId`（ROOT 按租户过滤、非 ROOT 忽略，`SalonStoreService.listStoreOptions(Long)`）；租户 options `GET /api/v1/tenants/options`（value=id，`isAuthenticated()`，已存在）供 ROOT 筛选。前端：抽 `useTenantStoreFilter({withStore})` hook（`showTenant=isRoot`、`showStore=withStore&&(isRoot||isTenantAdmin)`，门店下拉 ROOT 跟随租户/TENANT_ADMIN 本租户/其它按授权范围；`changeTenant` 联动重置门店），6 页筛选区按角色显示；`systemTypes`/`dictTypes` 各 query 加 `tenantId`/`storeId`，`tenantApi.options()`、`storeApi.options(tenantId?)`。
- 2026-08-05: 权限模型重构 + 门店数据权限落地。(1) 菜单 type=1/2 不挂 perm（perm=NULL，只存 path/component）；按钮 type=4 挂 `:list/:view/:add/:edit/:delete/:status/:password/:assign`；`listRoutes` 运行时从子按钮 `:list` 推导 perm（`SysMenuMapper.xml` 子查询 `b.perm LIKE '%:list'`），前端 `MainLayout`/`PermissionRoute` 无感。(2) 业务接口每个一个 perm 不重复：form/detail 用 `:view`、改状态 `:status`、重置密码 `:password`（不再复用 `:edit`）；公用 options/me/routes 改 `isAuthenticated()`。(3) 门店数据权限：sys_user 列表加门店过滤（`UserPageQuery.storeScopeAll/permittedStoreIds` + `SysUserMapper.xml` JOIN `salon_store_user`，ROOT/租户管理员全量、店长/店员按 `salon_store_user` 限本门店）；`SalonStorePermissionService` 放行条件 `isAllDataScope()` 改 `isRoot()||isTenantAdmin()`（解耦：店长 data_scope=ALL 不再触发门店全量）。(4) 店长 `data_scope` 2->1（ALL），店员 SELF 不变；`STORE_MANAGER_MENU_IDS/STORE_STAFF_MENU_IDS` 同步新按钮 id。(5) SQL 重生成：`data.sql` 菜单种子重写（按钮 id 21-105 重排）、`schema.sql` 加 sys_menu type/perm 注释、新增 `sql/truncate-all.sql`。前端：用户/角色/租户"启用禁用"按钮 perm 从 `:edit` 拆为 `:status`。
- 2026-08-04: 模型字段说明规范 + update 三态契约落地。(1) Entity 每字段 `/** */` Javadoc；Form/Query/VO 每字段 `@Schema(description=...)`（简体中文）；写入 `CLAUDE.md`/`AGENTS.md` §1「模型字段说明」+ §2.1「字段更新契约」。(2) update 三态（传值更新/传 null 清空/不传保持）：后端可清空字段标 `@TableField(updateStrategy = FieldStrategy.ALWAYS)`（`IGNORED` 已废弃，勿用），`updateById` 时 null 即写 NULL；`password`/`lastPasswordChangeTime` 等保持默认 `NOT_NULL`，service 置 null 跳过。前端 toPayload 可选字段清空传 `null`（非 `undefined`），Payload 类型加 `| null`。ALWAYS 字段清单：`SysUser`(phone/email/avatar/deptId)、`SysDept`(leaderId)、`SysRole`(deptIds)、`SysDict`(remark)、`SysDictType`(remark/groupCode)、`SysTenant`(contact/phone/remark/expireTime)、`SysMenu`(component/redirect/perm/apiPath/remark)、`SalonMember`(phone/birthday/remark/source)、`SalonStore`(phone/address/province/city/district/longitude/latitude/businessHours/restDays/remark/openTime/closeTime)。注：当前 update 为全量表单 PUT，"不传保持"不触发；新增纯 PATCH 部分更新接口前须先引入 `JsonNullable`（POJO 无法区分 absent/null）
- 2026-07-31: dept/store 解耦后续——租户开通不再建总部部门（可选联合创建初始门店并绑定管理员，`TenantForm.store`）；部门改为租户内可选功能（`UserForm.deptId` 可空，`assertDeptAndRolesAssignable` 仅在指定部门时校验）；用户新增/编辑增加 `storeIds` 多选绑定门店（新增 `SalonStorePort` SPI 跨模块同步 `salon_store_user`；门店 options 放行 `system:user:list`）；`RoleCodes` 升级为 Enum + `isPreset()`，角色编辑禁改预置编码、禁新建/改名 ROOT（同租户 code 唯一 = DB 索引 + TenantLine）。前端：租户表单加可选门店块、用户表单门店多选+部门可选、角色 code 预置禁用、新增 DeptPage 部门管理页（路由+菜单映射+deptApi CRUD）
- 2026-07-30: 门店与部门解耦：`salon_store` 去掉 `dept_id`，新增 `salon_store_user` 维护门店-用户数据范围；`salon_member.dept_id` 改为 `store_id`；门店/会员列表和写操作按授权门店过滤；前端门店表单增加授权用户，会员表单改门店下拉

- 2026-07-30: 菜单编辑支持移动到顶级菜单（`parent_id=0`），保存时禁止选择自身/子孙作为父级，并级联刷新子孙 `tree_path`；菜单上级下拉改树形缩进展示；用户新增/编辑表单的所属部门改为部门名称下拉，提交仍用 `deptId`
- 2026-07-30: 统一 Controller 路径 ID 规则：禁止 `PUT|DELETE /{id}` 这类单独 ID 路径；动作/视图前置为 `/form/{id}`、`/detail/{id}`、`/update/{id}`、`/delete/{id}`、`/status/{id}`、`/password/{id}`；同步后端 Controller 与前端 API 封装，并写入 `AGENTS.md` / `CLAUDE.md`
- 2026-07-30: 菜单路由 `GET /api/v1/menus/routes` 改为按当前用户 JWT 权限过滤，ROOT 全量，普通用户仅返回有权限菜单及其可见父级；菜单/路由树统一按 `meta.rank` 升序、id 兜底排序；前端侧栏改读取路由树并用权限码映射到现有页面路由，菜单管理列表新增 Rank 列
- 2026-07-30: 角色模型重构—ROOT=系统管理员（仅默认租户，跨租户：`WjTenantLineHandler.ignoreTable` 对 `SecurityUtils.isRoot()` 放行，查看所有租户数据）；新增 `TENANT_ADMIN`=租户管理员（每租户开通时创建，`data_scope=ALL`，菜单=除 `system:tenant:*` 外全部，管理员用户绑它）；`RoleCodes`/`data.sql`/`bootstrapTenant` 同步；菜单权限分配弹窗 `MenuPermissionDialog` 改可折叠树 + 名称/路径/权限三查询条件；主键确认=雪花（`BaseEntity @TableId(ASSIGN_ID)` + 全局 `id-type=assign_id`，int8 列，无需改）
- 2026-07-30: 菜单管理前端改可展开/折叠树表（`collapsedIds`，默认全展开，有子节点显示箭头）；修复根菜单上级下拉空白（`parentId=0` 归一为"顶级菜单"，id 统一 `String`）；菜单查询加 `path`/`perm`（后端 `MenuQuery`+`listMenus` like，前端三字段查询区+回车查询）；新增前端 `IconPicker` 共享组件（lucide 图标网格+搜索，动态 `import` 独立 chunk）替代菜单图标文本输入；顶栏右上角头像（后端 `UserInfoVO` 加 `avatar`=objectKey，前端 `me()` 转 `fileApi.urlByKey` 预签名 URL，`MainLayout` 显示 img/首字母）；接口调用2次=React `StrictMode` 开发模式双触发 effect，生产构建无
- 2026-07-29: 预签名有效期 `default-expiry-seconds=86400` 与 JWT `expire-seconds` 对齐；注释/文档统一为"私有桶统一预签名"（SysFileController `/url/{id}`、SysFileService javadoc、project_context 接口/复用清单）；前端用户表单头像改为文件选择（`fileApi.upload` biz=avatar 存 objectKey、预览走 `fileApi.urlByKey` 预签名，提交仍为 object_key）
- 2026-07-29: 私有桶（`public-read=false`，全预签名 + `getAccessibleUrl`/`getAccessibleUrlByKey` 归属校验；存量桶须 `mc anonymous set none`）；`avatar` 落 `object_key`，`UserPageVO` 返回预签名 URL
- 2026-07-29: 文件落库 `sys_file` + 权限归属（列表 `@DataPermission` / 私有访问 `assertAccessible` / 删除 `assertManageable` 限本人+ALL）；CLAUDE.md/AGENTS.md 增"建表/字段必写 COMMENT"规范
- 2026-07-29: 接入 common-minio + `SysFileController`（`/api/v1/files/**`）；依赖 MinIO Docker 本地
- 2026-07-29: 强制改密改为 `last_password_change_time`（NULL 始终强制；过期天数默认 0 不启用）
- 2026-07-29: 租户事务开通；登录 tenantCode；deptId 必填+越权；默认密码可配；salon_store/salon_member + 前端租户/门店/会员页
- 2026-07-28: user/role/menu 按钮种子 + 三 Controller `@PreAuthorize`；perms 走 JWT authorities

- /trade/roster 员工排班。GET /api/v1/agenda/month 需 biz:roster:list，POST /api/v1/agenda/roster/add 需 biz:agenda:shift，按员工日期和 previous 原记录 ID 列表校验后整批替换。/trade/agenda 预约接待。/api/v1/agenda/day 按门店日期及服务返回可约时间；biz:agenda:list、shift、book 分权，班次和预约按员工行加锁。当天选服务后 reception 返回可立即接待员工。POST /api/v1/agenda/walk-in/add 复用 biz:agenda:book，提交 storeId、staffId、serviceId，服务器按上海时间登记现场散客。

- 抖音 /probe、/sync 和更正沿用 biz:douyin:settle。更正需 version 与 reason，接入配置见 docs/douyin-guide.md。

- 抖音 /{id}/credit 绑定本金赠送，要求 bind 和 biz:recharge:add；储值 verify 提交 memberId，生成 DYC 充值单。

- /finance/month-cost 工资与成本；/api/v1/month-cost/report、/add、/{id}/paid、/{id}/void。biz:cost:list、biz:cost:manage 默认由 TENANT_ADMIN 的 biz 通配授权。
