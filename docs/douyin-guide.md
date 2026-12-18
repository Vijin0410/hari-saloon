# 抖音来客接入与验收

## 授权和配置

1. 在抖音开放平台的应用详情中进入解决方案，申请生活服务团购核销、门店管理和团购对账能力。使用前先在抖音来客的店铺管理中完成第三方应用授权，再到控制台核对已授权账户。商户已上架团购商品不代表系统已获得权限。
2. 通过来客确认商户根账户和每间门店对应的 POI。一个租户在当前实现中对应一个根账户，不要把门店名称当作唯一标识。
3. 通过部署环境注入下表配置。正式环境使用独立加密密钥，关闭 SQL 参数及响应体日志，勿将令牌、券码、会员手机号写入配置仓库或工单。

| 环境变量 | 用途 |
|---|---|
| `SALON_DOUYIN_POI_<租户ID>_<门店ID>` | 抖音数字门店 ID，DEMO 只可用于隔离的模拟租户 |
| `SALON_DOUYIN_ACCESS_TOKEN_<租户ID>` | 应用 client_token，由外部凭据服务提供，过期时更新并重启，系统尚不自动续期 |
| `SALON_DOUYIN_ACCOUNT_<租户ID>` | 来客根账户 ID，用于账单查询和连接检测 |
| `SALON_DOUYIN_SYNC_STORE` | 自动任务目标，格式为租户数字 ID/门店数字 ID，单实例指定一店 |
| `WJ_SALON_DOUYIN_SYNC_ENABLED` | 仅在指定调度实例设为 true。默认关闭，上海时间每天 02 至 06 时每十分钟处理昨日一页，重复页按账单标识更新 |

## 最小联通验证

- 官方[门店查询](https://developer.open-douyin.com/docs/resource/zh-CN/local-life/develop/OpenAPI/general-capabilities/life.capacity.shop/store-management/shop.query)提供在线调试。后台在“收银中心 → 抖音团购核销 → 检测连接”用同一接口，校验 POI 和根账户，不操作券。成功只说明本次门店查询通过。当前未确认有覆盖全部权限的统一测试接口或可通用的模拟券沙盒。
- 选择已授权店铺，用待使用的普通券进行[验券准备](https://developer.open-douyin.com/docs/resource/zh-CN/local-life/develop/OpenAPI/general-capabilities/life.capacity.fulfilment/certificate.prepare)，核对可用券、商品与 SKU 后退出。仅在授权的真实履约场景下确认核销，严禁用顾客实券做试扣。
- 用有历史核销的日期点击“同步并比对”。[账单查询](https://developer.open-douyin.com/docs/resource/zh-CN/local-life/develop/OpenAPI/general-capabilities/life.capacity.billing/merchantquery)使用 life.capacity.billing 主动查询，无需预先部署回调。平台按根账户和核销日分页，每页至多 50 条，本系统只保存当前 POI 的明细。首次核销后约一小时、未授权或无记录时可能为空，空结果无法证明业务权限齐全。
- 官方预计分账和银行到账是两个阶段。仅按券 ID、平台订单和支付金额比对，发现多条分账、金额不符或缺单需查原账单，核对金额单位和优惠构成。账单支付字段按分转换，真实商户上线前须以样单确认该字段和实付的可比性。最后一页之前的缺单结果只是暂时状态。自动任务不跨天补前日积压，更多门店或未完页使用页面续取。
- 银行到账按逐券凭据人工确认，严禁把预计分账直接转为现金。更正需原版本和原因，系统保留前后值和操作人。原日结快照不改，回看日结差异。无自动银行流水匹配，不发起提现或转账。
- 令牌错误查有效期，权限错误分别查门店、核销和对账授权。超时未确定结果先查来客记录，不重复扣券。具体核销、撤销及补单规则见[交易验收](business-verification.md)。

储值商品须先与商家及平台确认售卖和履约范围，再按[储值团购规则](business-verification.md)核实会员。平台不提供本系统的会员归属，禁止假设所有团购都可以当储值充值。
