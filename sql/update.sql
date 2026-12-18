-- PostgreSQL：已有测试库/存量环境的增量升级汇总，2026-12-04 起统一维护本文件。
-- 后续变更按追加顺序执行；每个区块注明日期（YYYY-MM-DD）、用途、影响及必要前置条件。
-- 已交付区块保留原文，后续修正另加带日期区块；DDL/种子尽量幂等，不重灌初始化数据。
-- 本文件不自动执行。执行前确认目标库已具备对应业务表及历史迁移的基础结构。
-- 新库仍执行 schema.sql → init_data.sql（生产）或 schema.sql → data.sql（开发）。
-- 本文件不能替代 schema.sql、data.sql 和生成的 init_data.sql 的同步维护。

-- ============================================================================
-- 2026-12-04 | 收银金额字段说明（原变更日期：2026-12-02）
-- 来源：原 sql/migrate-order-pricing-meaning.sql，现已合并到本文件。
-- 前置：salon_order / salon_order_item 已存在。
-- 影响：仅更新字段注释，不修改历史订单金额、支付、资金分摊或已结快照；可重复执行。
-- ============================================================================
COMMENT ON COLUMN salon_order.item_amount IS '折前金额（明细收银单价×数量，未扣等级折扣）';
COMMENT ON COLUMN salon_order.discount_amount IS '等级折扣优惠（折前金额-折后应付，不含手工调价差额）';
COMMENT ON COLUMN salon_order_item.unit_price IS '下单时默认基准单价（服务可能为会员价，商品为销售价）';
COMMENT ON COLUMN salon_order_item.price IS '收银确认的等级折扣前单价（可与基准单价不同）';

-- ============================================================================
-- 2026-12-04 | 订单行提成资格快照（原变更日期：2026-12-02）
-- 来源：原 sql/migrate-order-commissionable-snapshot.sql，现已合并到本文件。
-- 前置：salon_order_item 已存在；包含此快照的新后端部署前须先执行本段。
-- 影响：仅新增可空字段，新订单保存快照；历史空值沿用原计提规则。
-- 不按当前项目配置倒推历史，不重算或覆盖已结提成；可重复执行。
-- ============================================================================
ALTER TABLE salon_order_item ADD COLUMN IF NOT EXISTS commissionable int4;
COMMENT ON COLUMN salon_order_item.commissionable IS '是否计算提成快照（1=是 0=否；历史空值沿用原计提规则）';

-- 2026-12-18 我的业绩。前置为已初始化的系统菜单与角色表，261、262 须空闲或已部署本菜单。
-- 仅补齐预置角色的本人查看权限，不授予全店报表、确认或月结，不修改历史业务数据。
BEGIN;
INSERT INTO sys_menu(id,parent_id,name,type,path,component,tree_path,meta,perm,tenant_id,create_by,create_time,deleted)
SELECT 261,0,'myWork',1,'/my-work','biz/my-work/index','0','{"title":"我的业绩","icon":"scissors","rank":0,"showLink":true}',NULL,1,0,CURRENT_TIMESTAMP,0
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id=261 AND name='myWork' AND deleted=0);

INSERT INTO sys_menu(id,parent_id,name,type,tree_path,meta,perm,tenant_id,create_by,create_time,deleted)
SELECT 262,261,'myWorkList',4,'0,261','{"title":"查看本人服务与提成"}','biz:myWork:list',1,0,CURRENT_TIMESTAMP,0
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id=262 AND perm='biz:myWork:list' AND deleted=0);

INSERT INTO sys_role_menu(role_id,menu_id,type)
SELECT r.id,m.id,1 FROM sys_role r CROSS JOIN sys_menu m
WHERE r.deleted=0 AND m.deleted=0 AND m.id IN (261,262)
  AND ((r.code='ROOT' AND r.tenant_id=1) OR r.code IN ('TENANT_ADMIN','STORE_MANAGER','STORE_STAFF'))
ON CONFLICT (role_id,menu_id,type) DO NOTHING;
COMMIT;
