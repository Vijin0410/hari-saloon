# 储值、支付对账、财报与绩效实施进度

更新日期：2026-11-26。本文记录代码事实及验证结果；完整目标和验收条款仍以专项方案为准。功能具备代码和数据库回归，不代表已经完成真实商户支付、退款、账单和银行流水联调。

## 本轮实现

| 阶段 | 已实现 | 尚待收口或后续扩展 |
| --- | --- | --- |
| A0 活动 | 固定/比例赠送及上限、草稿/发布/停用、不可变版本与充值快照；显式冻结/解冻、失效、门店/项目限制、单笔/周期限额、折扣和积分叠加配置；充值销售员工独立记录 | 会员等级/会员分组范围、分类级限制、活动复制版本界面及完整规则模拟验收 |
| A1 资金基础 | 支付成功、费用确认、对账状态分离；未知费用/净额为NULL；PostgreSQL Inbox与确认任务、重试补偿；已收款事实不因本地确认失败或二维码超时关闭；账单导入批次/明细/差异审计 | 平台账单自动下载、资金账单/银行凭证解析器、失败任务人工重放入口；业务开发库重置尚未执行 |
| B 资产与退款 | 充值建立权益批次；普通批次FIFO、批内比例扣款、临期独立赠送、冻结/到期；逐行保存本金/赠送/积分/外部金额；消费退款恢复原批次构成、累计分币；退款先落单后事务外HTTP、分渠道成功事实独立提交、失败/未知保留原单占额并补偿；退卡/充值撤销独立单号与状态机、原路/线下凭证确认、回调/查单、处理中占用权益 | 按指定商品/服务行选择退款、审批流/时间窗；退卡成功后再申请原消费退款的替代资金处理须单独设计 |
| C 财务 | 面额、费前收入、已确认净收入、待确认金额、外部资金分列；渠道已成功退款先按渠道成功日记资金，整单确认时冲回消费收入且不重复记资金；退卡仅影响资金；本金/赠送/冻结/可用余额流水核对；逐行排行、趋势、工作台、CSV同口径；日结口径版本2、原快照与当前重述并存 | 后到调整独立关账工作流、完整平台余额/提现桥接、历史时点剩余批次净值覆盖率 |
| D 绩效 | 服务/商品按订单行劳动基数，充值按本金独立计提；百分比/固定金额规则、优先级/冲突检查、发布快照、主助分币、退款/人员更正反向台账、确认与月结、明细CSV | 净到账计提方案及差额审核、阶梯、保底/补贴、完整趋势/排行/回钻、待规则/待人员的补录闭环；这些目标未标为完成 |
| E 工资成本利润 | 保留设计 | 员工月报酬、经营成本归集、利润报表、审核关账尚未实施；卡项核销继续暂缓 |

人工增加本金没有外部资金凭证时保留净值待确认；赠送和积分的经营净值为0。充值渠道费用归充值资金，余额消费仅归属原批次净值，不重复收取渠道费用。后到费用不自动降低劳动基数提成。

## 数据库应用顺序

2026-11-27 已将以下迁移的结构和系统种子汇总到 boot 资源目录。全新生产环境只执行 `schema.sql → init_data.sql`，开发空库执行 `schema.sql → data.sql`，无需补跑历史迁移。默认不会自动运行（`sql.init.mode=never`）。

以下顺序仅保留供尚未升级的已有环境参考：

1. `sql/migrate-p8-p9-finance.sql`（财务快照及经营财务父菜单）。
2. `sql/migrate-activity-versioning.sql`。
3. `sql/migrate-balance-batches.sql`。
4. `sql/migrate-p7-commission.sql`。
5. `sql/migrate-stored-value-recon.sql`。

脚本采用PostgreSQL方言；新表/字段有COMMENT，索引、字段和权限种子可重复应用。执行后重新登录刷新JWT权限。服务、前端和上述SQL需要一起部署；新模型不读取旧汇总余额作为可消费批次。已有开发业务数据须先按开发重置方案处理，不能带旧交易直接切换。生产迁移与灰度另行设计。

## 验证记录

真实本机PostgreSQL使用每次随机生成的临时schema，结束时清理，不修改业务schema。充值/消费/退款资产、规则计提等通过真实Service执行；财务测试单独造事实数据验证聚合，支付渠道使用桩，不宣称真实商户资金测试。

- 服务端完整回归115项全部通过：失败0、错误0、跳过0。运行命令：`mvn -q -pl hair-salon-service -am test`。
- 真实PostgreSQL回归84项：`BalanceBatchIntegrationTest` 6项、`CommissionIntegrationTest` 14项、`FinanceIntegrationTest` 15项、`OrderRefundFundingIntegrationTest` 6项、`PayInboxIntegrationTest` 7项、`RechargeActivityIntegrationTest` 7项、`RechargeRefundIntegrationTest` 9项、`ReconciliationIntegrationTest` 7项、`RefundPointsIntegrationTest` 13项；其余31项为人员、支付查单及租户隔离单元回归。
- 已验证渠道部分成功/失败、超时未知、成功不可回退、原号重试、进程中断后补偿、跨日资金与收入不重复、零提成及主助分币、人员反复更正和结算快照不可变性。
- 后端 `mvn -q -pl hair-salon-service -am clean compile`、全模块 `mvn -q package -DskipTests`、前端 `npm run build` 和 `npm run lint` 均通过。前端构建保留现有图标包体积提示，不影响构建结果。`git diff --check` 通过。
- 设置 `SALON_TEST_DB_URL`、`SALON_TEST_DB_USER`、`SALON_TEST_DB_PASSWORD` 后运行集成测试；未设置时数据库用例会跳过，不能视作通过。凭证仅放进程环境，不写仓库。

## 新增复用点与入口

- `MemberBalanceBatchService`：充值批次、逐行核销、原构成退款、人工调整、冻结/失效、净值确认及退卡权益撤回。
- `MoneyAllocation`：最大余数分币及不逆向的累计退款增量分配。
- `PayInboxService/PayInboxExecutor`：验签后的持久化确认与失败退避重试。
- `PaymentReconciliationService`：费用凭证确认、账单幂等导入和差异审计；财务页有支付对账面板。
- `RechargeRefundService`：`/api/v1/recharges/{id}/reversal-preview|reverse|refunds`；退款单详情、查询、原单重试和线下凭证确认位于 `/api/v1/recharges/refunds/{id}/...`。
- `CommissionService`：规则、应计、反向调整、确认、月结；页面 `/finance/commissions`，接口 `/api/v1/commissions`。规则未命中/归属缺失进入待处理，不填造金额；净到账模式当前明确拒绝发布。

以上边界保留在开发计划中，不能通过修改文档将尚未实现功能当作完成。
