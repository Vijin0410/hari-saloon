# 项目文档索引

整理日期：2026-12-04。这里只维护当前规则、使用说明和未完事项；完成任务的过程文档合并为历史摘要。

| 文档 | 用途 |
|---|---|
| [项目说明](../README.md) | 启动、配置、部署；新库初始化及 `sql/update.sql` 增量升级 |
| [实施状态与待办](hair-salon-implementation-plan.md) | 当前已实现范围、未部署/未验收项、后续任务的唯一进度入口 |
| [业务需求](hair-salon-saas-requirements.md) | 产品目标和验收要求；需求存在不代表已实现 |
| [交易与验收说明](business-verification.md) | 收银金额、优惠联动、模拟入口、检查命令和证据位置 |
| [储值与绩效规则](stored-value-performance-optimization.md) | 批次、收入、退款、劳动提成规则及工资成本利润设计边界 |
| [支付设计](payment-design.md) | 已有支付/退款确认链路、渠道SPI和未接入渠道边界 |
| [财务与日结](p8-p9-finance-reporting.md) | 报表字段、日期/门店归属、排行、快照、权限及限制 |
| [退款积分与积分开关](refund-points-and-feature-toggle.md) | 累计退款比例、奖励追回/欠账、有效期和租户开关 |
| [默认会员等级](member-level-defaults.md) | 常规/活动等级、默认折扣、倍率和卡面 |
| [全局租户切换](global-tenant-switching.md) | ROOT操作租户、请求头、隔离与页面状态重置 |
| [UI设计指引](hair-salon-ui-evolution-guide.md) | 可复用页面模式和交互约束，不维护历史页面问题清单 |
| [2026年完成工作摘要](archive/completed-work-2026.md) | 历史结论、当次验证证据、原文档去向；不作为新任务执行单 |

## 文档维护约定

- 同一事实保留一个主要来源：稳定工程规范在 `AGENTS.md/CLAUDE.md`，动态接口/复用点在 `.cursor/project_context.md`，完整DDL/种子在SQL文件，不再在任务文档复制大段代码和SQL。
- 完成任务后，把日期、结论、关键变更、验证/证据及遗留项追加到 `archive/` 的年度摘要；删除重复过程、执行草案和“复制到新窗口”指令，更新所有引用。
- 尚未完成的部分先转入实施计划，不能因归档消失，也不能把代码通过误写成已部署、HTTP/页面已验收或真实支付已联调。
- 历史测试数和只读数据结论必须带日期；当前回归看本次实际输出，历史报告不作为永久通过凭证。
- 历史原文可从Git追溯；本次整理前完整快照另在本机忽略目录 `hair-salon-service/target/document-archive/20261204_165157/` 保存，不打包进代码交付。
