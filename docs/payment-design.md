# 支付与退款接入设计

更新：2026-12-04。当前实现的技术参考；未接入能力明确标注。历史见[归档](archive/completed-work-2026.md)，待办见[实施计划](hair-salon-implementation-plan.md)。

## 1. 目标与约束

渠道、顾客权益、商家净值和费用对账分开；支付成功不因本地确认暂时失败抹掉。单体多模块，PG持久任务/补偿，资金操作有来源、幂等和租户边界。

## 2. 支付模式

| 模式 | 当前范围 |
|---|---|
| self_merchant | 微信Native、支付宝当面付充值/消费扫码、确认及退款已实现；真实商户仍需联调 |
| manual | 业务手工确认收款；手工线上收款不证明渠道费用为0 |
| aggregate_pull | 字段/字典预留，自动拉单匹配及完整聚合接入未交付 |

## 3. 普通商户直连

### 3.1 配置

租户通过/api/v1/pay-configs配置渠道，须启用且验参active。微信AppID/商户号/APIv3密钥/证书序列/私钥、支付宝AppID/私钥/公钥等按渠道校验。敏感字段SM4加密，证书走私有MinIO与租户归属校验，响应掩码，不提交密钥。

### 3.2 出码

保存待支付业务单/流水后调用渠道取得二维码，出码失败回滚本次。订单biz_form保存组合支付和积分开关/倍率快照；二维码金额仅扫码行金额。系统交易号区分订单和支付尝试，扫码中禁止修改挂单。

### 3.3 回调确认

/api/v1/pay/notify/wxpay/{tenantId}、alipay/{tenantId}、wxpay-refund/{tenantId}为公开验签边界，不能只凭请求租户或订单号入账。验签并反查原租户流水，持久化Inbox/确认任务；按渠道订单总额校验，payer_amount仅解释顾客实付/平台补贴。

PayConfirmDispatcher分发充值/订单确认，条件更新占坑+事务使资产/库存/支付/赠分/提成只生效一次。重复通知/查单不重复扣款，失败可重试而不抹掉平台成功事实。

### 3.4 查单兜底

PayQueryCompensateService和调度跟进支付，RefundQueryCompensateService跟进退款。原幂等键查单/重试，二维码取消/超时不直接否定已付事实，本地未确认进入待处理。

## 4. 聚合渠道

服务商系统下单+回调与自有码自动拉单+匹配是不同接法，需实际协议与首家选型。不能只凭金额/时间归单，歧义、费用、退款和租户范围须审核。旧聚合拉单/匹配表提案不代表已建能力。

## 5. 手工收款

支付合计与应付守恒，现金投入不足拒绝、找零单列。余额/积分为内部权益，不伪装外部收款；手工线上收款缺费用凭证仍待确认，后续核对保留审计。

## 6. 渠道SPI

当前PayChannel位于service模块pay包，接口以源码为准：

```java
String channel();
String nativePrepay(PayPrepayCommand command, SalonTenantPayConfig config);
ChannelQueryResult queryByOutTradeNo(String outTradeNo, SalonTenantPayConfig config);
ChannelRefundResult refund(RefundCommand command, SalonTenantPayConfig config);
ChannelRefundResult queryRefundStatus(String outRefundNo, SalonTenantPayConfig config);
```

微信异步退款由回调/查单确认，同步渠道超时仍是未知，沿原退款号重试，不能换号重复退。

## 7. 数据与金额

### 7.1 租户支付配置

salon_tenant_pay_config按租户/渠道唯一，channel/settle_type/enabled/status控制路由与可用，状态pending/active/invalid。SM4密钥为部署配置，密钥空值保持遵循敏感表单契约。

### 7.2 支付流水

salon_pay_record关联业务类型/ID、系统号、渠道号，保存状态、支付时间、来源及原始事实。

| 字段 | 用途 |
|---|---|
| amount | 下单金额与确认校验锚点 |
| payer_amount | 顾客实付，可因平台补贴小于订单金额，不代替商家所得 |
| merchant_gross_amount | 商家费前金额，按渠道确认语义 |
| fee_amount/merchant_amount | 实际费用/商家净额，未知null，不能按费率估造 |
| fee_status/recon_status | 独立于支付终态的费用/对账状态 |
| biz_form | 组合支付及积分开关/倍率快照 |

退款行关联原支付及渠道退款号/状态、费用返还和首次成功时间；完整DDL/注释见schema，不在文档复制。

## 8. 对账与异步

PG Inbox、任务、导入账单批次/明细/差异是真源，claim/行锁/幂等键支持补偿。内存/缓存不替代持久事实，目前不引RabbitMQ/Kafka。

费用凭证、幂等账单导入、差异审计已有基础；平台交易净额、结算到账、银行到账分别匹配，未知单列、不平均摊费、不覆盖原始数据。自动下载解析、人工失败任务重放和完整资金桥接仍待。

## 9. 现有业务确认能力

### 阶段4：订单扫码

订单保存/更新、/{id}/prepay、取消出码/状态查询复用订单权限。出码前校验应付/积分/人员/库存，确认重放快照；手动和扫码走同一结算链，前端二维码/轮询由支付弹窗负责。

### 阶段5：退款

salon_refund_order/payment保存整单和逐渠道状态。金额级申请先占额度，渠道HTTP在事务外，已成功渠道事实独立提交，未知/失败原号补偿；本地只生效一次，恢复原批次/积分并联动收入、提成与状态，不沿用旧先本后赠。

积分见[契约](refund-points-and-feature-toggle.md)，储值/退卡/充值撤销与提成见[规则](stored-value-performance-optimization.md)。指定行、审批/时间窗等未完成，不能标完整交付。

## 10. 部署与验收

新库schema→init_data/data，已有测试库新增量按sql/update.sql日期块，不重灌种子升级。配置、权限、回调公网地址、证书和密钥按实际环境核实；回调须验签，配置权限biz:pay:config:*，业务/对账权限依Controller。

模拟支付全用桩，自动化不证明当前进程、商户退款/账单或公网回调已联调。入口见[验收说明](business-verification.md)。自动账单、聚合及小程序进度只在实施计划维护。
