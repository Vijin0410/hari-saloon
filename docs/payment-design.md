# 支付集成设计方案

> 基于 `docs/hair-salon-saas-requirements.md`（第 13/14/19 章）与 `docs/hair-salon-implementation-plan.md` P5/P8。
> 最后更新: 2026-11-26（储值批次、退款、手续费净值、对账和财务基础已交付；历史阶段记录保留）

> 当前已具备批次比例核销、原交易构成回冲、退卡/已支付充值撤销、顾客本金与渠道净入账分离及财报/日结/导出联动基础。A0/A1/B/C/D 基础已交付；自动渠道账单、指定行退款、净到账提成、阶梯/补贴、完整报表及 E 月报酬/成本/利润仍待。最新边界见 [实施进度](stored-value-performance-progress.md)，本页历史阶段说明不代表完整范围已上线。

## 1. 设计目标与约束

| 约束 | 说明 |
|------|------|
| ❌ 不做服务商代理注册 | 平台不申请微信支付服务商 / 支付宝 ISV，不为商户进件 |
| ✅ 普通商户直连 API | 商户自行申请微信/支付宝商户号，提供开发参数，系统直接对接 |
| ✅ 持牌聚合支付 | 对接收钱吧/扫呗/富掌柜等，**通过拉取服务商交易流水做对账**（不做全链路下单） |
| ✅ 手动录入兜底 | 无任何渠道参数时，收银员手输金额确认 |

三类商户落到同一套收银流程，区别仅在该租户的支付配置走哪个渠道实现。

## 2. 三种支付模式总览

| 模式 | settle_type | 触发 | 对账依据 | 自动确认 |
|------|-------------|------|----------|---------|
| 普通商户直连 | `self_merchant` | 系统调渠道下单 API，码带订单号 | 渠道异步回调 + 主动查单 | ✅ 全自动 |
| 聚合支付拉单 | `aggregate_pull` | 商户用服务商固定码收款 | 定时拉服务商流水匹配订单 | 🟡 半自动（金额+时间匹配，歧义时收银员确认） |
| 手动录入 | `manual` | 收银员手输 | 无渠道流水 | ❌ 纯手工 |

支付流水的 `source` 字段统一标注确认来源：`realtime_callback` / `query_compensate` / `aggregate_pull` / `manual_input`，P8 财务对账按此区分口径。

---

## 3. 模式一：普通商户直连（self_merchant）

### 3.1 适用与前提

有营业执照的商户，自己在微信支付商户平台 / 支付宝开放平台申请商户号与应用，把开发参数填入租户支付配置。

### 3.2 需要商户提供的参数

| 渠道 | 参数 |
|------|------|
| 微信支付 V3 | `mch_id`、`api_v3_key`、商户证书序列号 `cert_serial_no`、商户私钥 `apiclient_key.pem`、（小程序/公众号场景）`appid` |
| 支付宝 | `appid`、应用私钥、支付宝公钥（或证书模式：应用证书、支付宝根证书、支付宝公钥证书） |

理发店收银台典型为 PC 扫码（微信 Native / 支付宝当面付预下单）或小程序（JSAPI）。

### 3.3 流程

```
订单创建(待支付) -> PayChannel.unifiedOrder() 预下单
  -> 返回 code_url / prepay_id -> 收银台展示二维码或拉起 JSAPI
  -> 顾客支付
  -> 渠道异步回调 /api/v1/pay/notify/{channel} (verifyNotify 验签)
     + 定时任务 query() 兜底丢失回调
  -> 更新订单已支付 -> 写 salon_pay_record(source=realtime_callback / query_compensate)
退款 -> P6 发起 -> PayChannel.refund() -> 退款回调 -> 更新退款单
```

### 3.4 关键点

- **回调统一路由 + 反查租户**：回调 URL 不带 tenant_id，从 `out_trade_no` 编码的租户标识反查，或微信用 `attach`、支付宝用 `passback_params`。
- **幂等**：按 `transaction_id` 幂等；`out_trade_no` 全局唯一索引。
- **查单兜底**：定时任务扫"已下单未支付且超时"订单调 `query()`，防止回调丢失卡死订单。

---

## 4. 模式二：聚合支付拉单对账（aggregate_pull）

### 4.1 适用与前提

商户已在用收钱吧/扫呗/富掌柜等聚合收款码（或愿意使用），平台对接服务商开放 API **拉取交易流水**做对账，不做下单调起。

> 选择"拉单对账"而非"全链路下单"的原因：对接浅、落地快，商户可继续用现有收款码不用换码。代价是订单匹配存在歧义（见 4.4）。

### 4.2 需要商户提供的参数

| 服务商 | 参数 |
|--------|------|
| 收钱吧 | 开放平台 `client_id` / `client_secret`、商户授权 `authorization_code`（或激活码）、`store_id` |
| 扫呗 / 富掌柜等 | 各自开放平台凭证 + 商户号 / 终端号 / 授权 token |

凭证加密入库（同 6.1）。

### 4.3 流程

```
订单创建(待支付) -> 商户用聚合固定码收款（系统不调起）
  -> 定时任务(每 N 分钟)调 PayAggregator.pullTransactions(from, to)
  -> 拉回流水写入 salon_agg_transaction
  -> 匹配引擎：将待支付订单与未匹配流水按规则匹配
     - 唯一命中 -> 自动确认订单 -> 写 salon_pay_record(source=aggregate_pull)
     - 多候选 / 模糊命中 -> 标记待确认，收银员在收银台选定
     - 无命中 -> 保持待支付，下一轮继续
对账(每日/每班次) -> 拉单流水 vs 系统订单比对 -> 输出漏单/多单差异
```

### 4.4 订单匹配策略与歧义缓解（核心难点）

聚合固定码不带订单号，流水只有金额、时间、支付方式。理发店同金额订单密集（洗剪吹统一价），"金额+时间"会撞单。

**匹配规则（按优先级）**：

1. **金额精确相等** + **时间窗口内**（如订单创建后 30 分钟）+ **同租户同门店** -> 候选集
2. 候选集唯一 -> 自动确认
3. 候选集多个 -> 标记 `pending_confirm`，收银台推送待确认列表，收银员人工指定
4. 候选集为空 -> 等下一轮拉单

**缓解歧义的运营手段**：

- **收银台"先选订单再收款"**：收银员先选中订单进入"收款中"状态（锁定金额 + 时间起点），缩小匹配窗口，降低撞单概率。
- **金额微调/备注引导**：非整数定价减少同金额概率（运营层面，非系统强制）。
- **升级为下单模式（可选）**：若某聚合服务商支持"订单码"（动态码带订单号，如收钱吧订单 API），对该服务商升级为全链路下单，消除歧义。架构上 `aggregate_pull` 与 `aggregate_order` 预留为两种 settle_type。

### 4.5 关键点

- **拉单幂等**：按服务商交易单号去重，同一笔流水只入库一次。
- **流水留痕**：`salon_agg_transaction` 保留原始流水，匹配过程记 `salon_pay_match_record`，可追溯。
- **时区与时间基准**：以服务商返回的支付完成时间为准，注意时区换算。
- **差异处理**：对账输出三类差异：①系统有订单无流水（漏收/未付）②系统无订单有流水（线下收款未开单）③金额不符。

---

## 5. 模式三：手动录入（manual）

### 5.1 适用

无任何渠道参数的商户兜底，或渠道异常时临时降级。

### 5.2 流程

```
订单创建(待支付) -> 收银员选"现金 / 微信(手动) / 支付宝(手动) / 其他"
  -> 手输实收金额 -> 确认订单已支付
  -> 写 salon_pay_record(source=manual_input, channel=manual_*)
```

### 5.3 关键点

- `channel` 标注 `manual_cash` / `manual_wxpay` / `manual_alipay` / `manual_other`，与渠道支付明确区分。
- 财务对账单列"手动录入支付"，无渠道流水可对，靠日结（P8）收银员对账。
- 可选校验：手输金额与应收金额不符时强提示或要求备注原因。

---

## 6. 渠道抽象设计（SPI）

### 6.1 接口

```java
/** 直连渠道（普通商户、聚合下单模式） */
public interface PayChannel {
    PayOrderResult unifiedOrder(PayRequest req, TenantPayConfig cfg);
    PayQueryResult query(String outTradeNo, TenantPayConfig cfg);
    RefundResult refund(RefundRequest req, TenantPayConfig cfg);
    boolean verifyNotify(Map<String, String> params, TenantPayConfig cfg);
    String parseOutTradeNo(Map<String, String> params);
}
// 实现：WxpaySelfChannel / AlipaySelfChannel（/ 聚合下单渠道）

/** 聚合拉单渠道 */
public interface PayAggregator {
    /** 按时间窗口拉取服务商交易流水 */
    List<AggTransaction> pullTransactions(LocalDateTime from, LocalDateTime to, TenantPayConfig cfg);
}
// 实现：ShouqianbaAggregator / SaibeAggregator / FuZhangGuiAggregator

/** 手动渠道 */
public interface ManualPay {
    void confirm(OrderPaymentManualForm form, Long orderId);
}
```

### 6.2 路由

```java
// 根据 settle_type 选策略
switch (cfg.getSettleType()) {
    case SELF_MERCHANT   -> payChannel.unifiedOrder(...);     // 直连下单
    case AGGREGATE_PULL  -> scheduler.pullAndMatch(tenantId); // 定时拉单匹配
    case MANUAL          -> manualPay.confirm(...);           // 手动
}
```

新增渠道（如再加一家聚合支付）只加 `PayAggregator` 实现，不改业务代码。

---

## 7. 数据模型

### 7.1 租户支付配置 `salon_tenant_pay_config`

| 字段 | 说明 |
|------|------|
| `tenant_id` | 租户 |
| `channel` | `wxpay` / `alipay` / `shouqianba` / `saibe` / `fuzhangui` / `manual` |
| `settle_type` | `self_merchant` / `aggregate_pull` / `manual` |
| `enabled` | 是否启用 |
| `sub_mch_id` 等 | 直连：`appid`/`mch_id`/`api_v3_key`(加密)/`cert_serial_no`；聚合：商户号/门店号/授权 token(加密) |
| `cert_object_key` | 证书文件存 MinIO 私有桶的 object_key（直连模式） |
| `pull_interval_sec` | 拉单间隔（聚合模式，如 120） |
| `status` | `pending` / `active` / `invalid` |

一个租户可配多条（如同时开通直连微信 + 聚合拉单 + 手动兜底，收银员选用）。

### 7.2 支付流水 `salon_pay_record`

| 字段 | 说明 |
|------|------|
| `tenant_id` | 租户 |
| `order_id` | 关联订单 |
| `refund_id` | 关联退款（退款时） |
| `channel` | 支付渠道 |
| `settle_type` | 结算模式 |
| `out_trade_no` | 系统单号（直连模式有，聚合/手动可空） |
| `transaction_id` | 渠道交易单号 |
| `amount` | 订单金额（商家应收，元；渠道下单金额，**入账与回调校验锚点**） |
| `payer_amount` | 用户实付金额（微信 `payer_total` / 支付宝 `buyer_pay_amount`；平台补贴优惠时小于订单金额，**仅留痕解释不参与入账**） |
| `fee_amount` | 渠道手续费（直连回调无此字段由对账单回填；服务商回调可带） |
| `merchant_amount` | 商家实收金额（=订单金额-商家侧优惠-手续费；老板到手口径，报表取此值；**禁止按下单金额×费率自行计算**） |
| `settle_date` | 结算到账日期（服务商 D+1 等；直连对账回填） |
| `fee_source` | 手续费来源（`callback`=回调实时获取 / `bill`=对账单回填；回填只补 NULL 不碰人工调整） |
| `status` | `pending` / `paid` / `refunded` / `failed` |
| `source` | `realtime_callback` / `query_compensate` / `aggregate_pull` / `manual_input` |
| `paid_at` | 支付完成时间 |
| `raw_payload` | 原始报文（留痕，JSON） |

### 7.3 聚合拉单流水 `salon_agg_transaction`

| 字段 | 说明 |
|------|------|
| `tenant_id` | 租户 |
| `agg_channel` | 聚合服务商 |
| `agg_transaction_no` | 服务商交易单号（去重键） |
| `pay_method` | 微信/支付宝/云闪付 |
| `amount` | 金额 |
| `paid_at` | 支付完成时间 |
| `match_status` | `unmatched` / `matched` / `pending_confirm` / `ignored` |
| `matched_pay_record_id` | 匹配上的支付流水 |
| `raw_payload` | 原始流水（留痕） |

### 7.4 匹配记录 `salon_pay_match_record`

| 字段 | 说明 |
|------|------|
| `tenant_id` | 租户 |
| `order_id` | 待支付订单 |
| `agg_transaction_id` | 候选流水 |
| `score` | 匹配置信度 |
| `status` | `auto_confirmed` / `pending_confirm` / `rejected` |
| `confirmed_by` | 人工确认人（pending_confirm 时） |

---

## 8. 关键技术点

| 事项 | 方案 |
|------|------|
| **密钥加密存储** | `api_v3_key`/`private_key`/聚合授权 token 用 AES/SM4 加密入库；证书文件走 MinIO 私有桶存 `object_key`。当前仓未接加密组件，渠道支付落地前先引入。 |
| **回调路由** | 统一 `POST /api/v1/pay/notify/{channel}`，公开免鉴权（加入 `jwt.ignore-urls`），靠 `out_trade_no`/`attach`/`passback_params` 反查租户与订单。 |
| **幂等防重** | 支付下单 `@PreventDuplicateResubmit` + `out_trade_no` 唯一索引；回调按 `transaction_id` 幂等；拉单按 `agg_transaction_no` 去重。 |
| **查单兜底** | 定时任务扫"已下单未支付且超时"订单调 `query()`，防回调丢失。 |
| **拉单定时任务** | Spring 托管线程池（禁 `new Thread`），按租户配置间隔并行拉单；拉单 + 匹配在同一事务内更新流水与订单状态。 |
| **可追溯** | 订单/支付/退款/拉单流水/匹配记录全部留痕（需求 24.4），`raw_payload` 存原始报文。 |
| **租户隔离** | 所有支付相关表继承 `BaseTenantEntity`，回调反查、拉单、对账强制带租户条件。 |
| **权限** | 支付配置管理 `biz:pay:config:*`；手动录入 `biz:pay:manual`；对账查看 `biz:pay:reconcile:view`（财务敏感，单独授权，见需求 23.5）。 |

---

## 9. 落地阶段与任务规划（2026-08-28 整合版，等待执行）

**已落地**：一期 manual 手动确认（P5 收银一期）-> 加密组件 + 租户支付配置（salon_tenant_pay_config + SM4 + 在线验参）-> 微信 Native 直连（充值）-> 支付宝当面付直连（充值）-> 流水手续费/实收字段（sql/migrate-pay-fee-fields.sql，含 biz_form 快照列；仅预留不代表净额已采集）-> 订单收银台扫码（阶段 4，2026-08-28）-> **P6 订单退款（阶段 5，2026-08-28）**。

以下待办按依赖与优先级排序，顺序可按业务需要调整：

### 阶段 4：订单收银台扫码（✅ 2026-08-28 落地）

- 接口：POST /orders/{id}/prepay（表单快照存流水 biz_form 列）+ /{id}/prepay-cancel + /{id}/pay-status（perm 均 biz:order:pay，零新菜单）。组合支付支持：扫码行金额出码，余额/积分/现金部分确认时一并结算。
- 确认链路：OrderPayConfirmExecutor（订单占坑 0->1 + OrderService.settle 反序列化快照重放，与手动结算同口径）；PayConfirmDispatcher 按 bizType 分发充值/订单（回调/查单补偿统一入口）。
- 金额口径修正（一并落地）：ChannelQueryResult 拆 totalFen（校验锚点）/payerTotalFen（记录）；微信回调/查单校验从 payer_total 改 total（修立减金误拒隐患）；payer_amount 回调/查单落库。
- 出码前校验：calcPay（与结算同口径）+ 库存预检；重复出码关旧流水；out_trade_no = 订单号-P序号；挂单修改与扫码挂起互斥；取消挂单同步关流水。前端 OrderPayDialog 扫码视图（QrCode + 3 秒轮询 + 取消回表单）。

### 阶段 5：P6 退款（✅ 2026-08-28 落地）

> 历史阶段说明：以下列表保留2026-08-28的一期设计，不能作为当前资金/积分分配行为的依据。2026-11-26已具备批次原构成回冲、充值退款和提成反向台账基础；积分累计比例、纯积分0元全退、奖励回收/待追回、有效期/30天宽限及租户开关沿用 [退款积分方案](refund-points-and-feature-toggle.md)。指定行退款、审批与真实多渠道部分成功联调仍待；旧“余额先本后赠”仅保留为历史记录。卡项核销继续暂缓。

- **数据模型**：新表 `salon_refund_order`（退款单头：退款总额/积分退回/余额退回/原因/状态 0处理中 1成功 2失败）+ `salon_refund_payment`（分摊明细，含渠道侧字段：退款手续费 fee_amount（P8 回填）/手续费是否返还 fee_returned（实际返还以对应渠道确认数据为准，未知不能当0）/渠道退款单号/退款处理状态）。**当前退款单是整体生效/失败的事务边界；多渠道部分成功的恢复策略按2026-11-25专项方案改造**。
- **渠道 SPI**：`PayChannel.refund()`（支付宝 `alipay.trade.refund` 同步 / 微信 V3 `refunds`，out_refund_no=退款单号幂等）+ `queryRefundStatus()`（微信查单兜底 default 方法，同步渠道不覆写）；微信退款回调 `POST /pay/notify/wxpay-refund/{tenantId}`（复用 ignore-urls notify/** 通配，零 yml 改动）；`RefundQueryCompensateService` 并入 PayQueryCompensateJob（同 cron 扫 processing 渠道退款行）。
- **分摊策略（服务端贪心，先系统内后外部）**：余额 -> 现金 -> 银行卡 -> 其他 -> 微信 -> 支付宝；外部渠道行绑定原支付流水（paid pay_record）原路退回，手动记账无流水的微信/支付宝行按线下退款记系统内；容量=原支付行金额-该方式累计已退（处理中+成功均占用，防超退）。
- **积分退回（现行）**：已升级为累计成功比例退原抵扣积分并回收原奖励，纯积分订单0元全退，保留有效期/30天宽限及待追回。旧的一期“部分退款不退积分”不再适用；逐行退款接入后按原行分配兼容，不重复计算。
- **余额退回先本后赠**（与扣款先赠后本对称）：先退本金（可提现的自己的钱），超本金额度部分退赠送；桶级流水 changeType=4 退款退回、bizType=REFUND。
- **订单状态 2/3 落地**：累计退款（成功退款单汇总）达 received 置 3 已退款，否则 2 部分退款；渠道支付流水全额退光置 refunded + refund_id（精确分摊看 salon_refund_payment.pay_record_id）。
- **确认链路**：`OrderRefundConfirmExecutor`（独立 bean 事务，退款单 0->1 占坑幂等）：积分/余额退回 + 订单状态流转 + 流水 refunded 同事务；渠道退款失败置 2（系统内未生效，可重新发起）。
- **接口**：POST /orders/{id}/refund + GET /{id}/refunds（perm biz:order:refund，新按钮 id 200 挂 166，店长授权店员不给）；订单分页/详情透出 refundedAmount + 退款记录。存量库跑 `sql/migrate-p6-refund.sql`。
- **一期未做、后续范围**：服务/商品按行退款、充值订单退款及退卡、退款审批、P7提成扣回。当前已有同订单行锁及处理中占用防并发超退，不能继续以“靠对账兜底”描述当前实现；新增批次和多渠道恢复仍需独立验收。

### 阶段 6：服务商聚合通道（收钱吧 / 富掌柜，客户低费率诉求）

- `PayChannel` SPI 加实现：**系统出码、回调入账**（通道模式），回调自带 `fee` / `merchant_amount` 直接落库（`fee_source=callback`）。
- 与 §4「聚合拉单」（商家自有码、系统事后匹配）是两种接法：按客户费率诉求先走通道模式，拉单模式待客户有自有码习惯再启用。
- 拍板项：首家选收钱吧还是富掌柜（见 §10）。

### 当前异步技术选型（2026-11-25）

- 当前不新增 RabbitMQ/Kafka。支付回调、查单、账单下载和手续费回填先采用 PostgreSQL 持久化 Inbox/任务/对账批次 + `@Scheduled` 补偿；支付事实、原始回调、账单明细和匹配结果落库，不能只放内存队列或 Redis。
- 回调先验签幂等落 Inbox，业务确认使用条件更新占坑；费用未知使用 `PENDING`，后续 T+1/T+N 账单按渠道商户号+交易号幂等回填。失败任务退避重试，超过次数进入人工差异队列。
- 多实例使用数据库 claim、行锁或 `FOR UPDATE SKIP LOCKED` 等方式避免重复处理；消息重复、渠道重试、查单和账单回填都必须可安全重放。RabbitMQ/Kafka不能替代数据库唯一约束、Inbox/Outbox和平台账单对账。
- 未来若支付任务持续积压、需要独立确认/账单 worker 或多个模块消费同一事件，再引入 RabbitMQ；只有高吞吐、长保留、多消费者事件流和数据仓库场景才考虑 Kafka。引入时仍以本地业务表和对账批次为财务真源。

### 阶段 7：P8 对账（三层漏斗闭环，依赖前序流水积累）

数据层设计（详见对话拍板，2026-08-28）：

- **三道校验不变式**：① 单笔恒等式（`merchant_amount` ≈ `amount` - 商家侧优惠 - `fee_amount`）；② 单据匹配（账单按 `out_trade_no`/`transaction_id` 唯一命中、金额一致）；③ 日级合计（账单汇总行 vs 我方流水合计，防系统性错误）。
- **账单获取**：每日定时任务申请下载（支付宝 `alipay.data.dataservice.bill.downloadurl.query` 出 zip；微信 V3 `/v3/bill/tradebill` + 资金账单出 gzip CSV）→ 下载解压 → 原始文件 MinIO 留档（**biz=pay-bill**：`tenant-path=true` objectKey 已含租户前缀 + `sys_file` 行级 tenant_id 隔离 + 归属校验三重保障，biz 不带租户 ID）。
- **BillParser SPI**：微信/支付宝各自解析（列名不同、**支付宝 CSV 为 GBK 编码、微信 UTF-8**，汇总行做日级合计校验），归一统一 BillRecord，核对引擎一份代码。
- **回填幂等防覆盖**：`bill` 只填 NULL 字段、不碰人工调整值（`fee_source` 区分层次）。
- **新表**：对账批次表（日期×渠道：账单拉取状态 / 两侧总笔数总金额 / 差异数 / 批次状态——**服务商故障标记的载体**，拉取失败自动重试、连续 3 天失败升级告警）+ 差异表（处理人 / 原因 / 调整前后值）。
- `salon_pay_record` 加 `recon_status`（`unreconciled` / `reconciled` / `exception` / `adjusted`）；**未对账 24h 内是正常态不告警**，超 48h 告警、超 7 天强制进老板报表「待处理」。
- **手动补录三原则**：只补缺不改渠道值（原值与 `raw_payload` 永久保留）/ 独立权限 `biz:recon:*`（财务或 ROOT，店长不给）/ 原因必填+操作留痕。
- 前端差异处理工作台（一个列表页，复用现有组件）；刻意不做：实时手续费预估、差异自动修正、外部 IM 告警（单店日单量人工处理足够）。

### 阶段 8：C 端 JSAPI（远期）

- uni-app 一套代码 → 微信小程序 + H5；挂单 `status=0` 即待支付态，复用同一回调记账链路。
- 前提：小程序 appid 与商户号绑定 + 会员绑 openid。

### 纪律项（非代码，对账体系成立的前提）

- **渠道侧（支付宝/微信商家后台）不配商家券**：优惠统一走系统内（储值赠送/积分/优惠券），渠道侧每多一种优惠，对账恒等式多一个变量、差异队列多一类噪音。

---

### 阶段 7补充：储值净值与实际费用联动（2026-11-25设计，2026-11-26基础已交付）

- 顾客充值本金保持合同面额。顾客充1000送200、充值渠道费6、商家净入账994时，批次同时记录1000/200/994，消费600核销本金500、赠送100及净值497；6元在充值支付/平台账单确认时发生，消费只做批次净值归属。
- 回调、查单、账单均经渠道适配器归一：订单总额、顾客实付、商家费前所得、平台/商家优惠、实际费、净结算额分开；同名“实收”不保证已扣手续费。未知字段保持NULL/待确认，不默认0或用费率猜实际值。
- `SalonPayRecord` 现有手续费/净额字段复用并补确认状态、证据和修订审计。现有“只补NULL”仅适用于没有冲突的补全；已确认数据与账单不符必须留差异和审核更正，不能无痕覆盖或永久拒绝修正。
- 退款实际支出、手续费返还、新增退款费各自留痕；不得统一假设手续费退/不退，不从顾客正常本金退款中擅自扣费。
- 回填联动剩余批次、原消费/退款的净值分配、财报和日结调整；默认劳动计提基数不因平台费用改变，仅显式选择净到账提成的方案进入待确认及差额审核，不自动降低已结算工资。不影响已成功的顾客权益到账，不覆盖原快照。
- 原充值费用在充值支付成功并由渠道确认时发生；本金消费只按已确认批次净值做管理归属，余额支付不重新收渠道费。后续利润以费后净收入为起点时不得再扣同一笔费用。完整规则与验收见 [专项方案第4–6、8节](stored-value-performance-optimization.md)。
- 支付回调没有手续费时，先保存支付成功和顾客权益，`fee_status=PENDING`；T+1/T+N查单或交易/资金/结算账单按渠道商户号+交易号幂等补齐 `fee_amount/merchant_amount/settle_date`。未知手续费不能填0，长期缺失只能通过权限、凭证和原因进行人工确认。
- 已日结/已结算的记录不被静默重写；费用晚到生成净值及财报跨期调整，员工默认劳动计提不变；净到账薪酬方案按成交时政策处理待确认与审核差额。退款先按顾客权益生效，手续费是否返还以渠道退款结果决定，未返部分记商家费用损失。

---

## 10. 待确认问题

- [x] 直连渠道一期先做微信还是支付宝？→ 已落地：微信商户号暂无法获取，**支付宝当面付先行**（充值场景，沙箱已联调）；JSAPI 依赖小程序端进度（阶段 8）。
- [ ] 聚合支付首家对接选收钱吧 / 扫呗 / 富掌柜？（取决于目标商户现有用码习惯与费率谈判）
- [ ] 聚合拉单匹配"金额+时间"窗口设多少？撞单时强制人工确认还是允许置信度自动确认？
- [ ] 手动录入金额与应收不符时，强提示还是允许提交（需备注）？
- [ ] 退款对聚合拉单模式：聚合固定码无系统下单，退款是否仅做系统内账务退回（不调渠道）？需与商户退款流程对齐。
