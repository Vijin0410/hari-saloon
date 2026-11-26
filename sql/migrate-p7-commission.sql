-- P7 员工提成（PostgreSQL）；百分比/固定额先交付，阶梯后续实现。
-- 应用顺序：schema.sql + data.sql、migrate-p8-p9-finance.sql、migrate-activity-versioning.sql、migrate-balance-batches.sql 后执行；stored-value-recon 可随后执行。
ALTER TABLE salon_recharge_order ADD COLUMN IF NOT EXISTS sales_staff_id int8;
COMMENT ON COLUMN salon_recharge_order.sales_staff_id IS '充值销售归属员工ID，空表示待补归属';
CREATE TABLE IF NOT EXISTS salon_commission_rule (
 id int8 PRIMARY KEY, tenant_id int8 NOT NULL, name varchar(64) NOT NULL, store_id int8, source_type varchar(16) NOT NULL,
 staff_id int8, item_id int8, mode varchar(16) NOT NULL, basis varchar(16) NOT NULL, rate numeric(12,6), fixed_amount numeric(12,2),
 assistant_share numeric(12,6) NOT NULL, refund_clawback int4 NOT NULL DEFAULT 1, start_date date NOT NULL, end_date date,
 status varchar(16) NOT NULL DEFAULT 'DRAFT', version_no int4 NOT NULL DEFAULT 1, rule_snapshot text,
 create_by int8, create_time timestamp, update_by int8, update_time timestamp, deleted int4 NOT NULL DEFAULT 0
);
COMMENT ON TABLE salon_commission_rule IS '员工提成不可变发布规则';
COMMENT ON COLUMN salon_commission_rule.id IS '规则ID';
COMMENT ON COLUMN salon_commission_rule.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_commission_rule.name IS '规则名称';
COMMENT ON COLUMN salon_commission_rule.store_id IS '门店ID（NULL=租户默认）';
COMMENT ON COLUMN salon_commission_rule.source_type IS '来源类型（SERVICE/GOODS/RECHARGE）';
COMMENT ON COLUMN salon_commission_rule.staff_id IS '指定员工ID';
COMMENT ON COLUMN salon_commission_rule.item_id IS '指定项目ID';
COMMENT ON COLUMN salon_commission_rule.mode IS '计算模式（PERCENT/FIXED）';
COMMENT ON COLUMN salon_commission_rule.basis IS '基数（LABOR/NET）';
COMMENT ON COLUMN salon_commission_rule.rate IS '提成比例';
COMMENT ON COLUMN salon_commission_rule.fixed_amount IS '每单位固定提成';
COMMENT ON COLUMN salon_commission_rule.assistant_share IS '助理份额';
COMMENT ON COLUMN salon_commission_rule.refund_clawback IS '退款是否冲回';
COMMENT ON COLUMN salon_commission_rule.start_date IS '生效日期';
COMMENT ON COLUMN salon_commission_rule.end_date IS '失效日期';
COMMENT ON COLUMN salon_commission_rule.status IS '发布状态';
COMMENT ON COLUMN salon_commission_rule.version_no IS '规则版本';
COMMENT ON COLUMN salon_commission_rule.rule_snapshot IS '完整发布快照';
COMMENT ON COLUMN salon_commission_rule.create_by IS '创建人';
COMMENT ON COLUMN salon_commission_rule.create_time IS '创建时间';
COMMENT ON COLUMN salon_commission_rule.update_by IS '更新人';
COMMENT ON COLUMN salon_commission_rule.update_time IS '更新时间';
COMMENT ON COLUMN salon_commission_rule.deleted IS '逻辑删除';
CREATE TABLE IF NOT EXISTS salon_commission_settlement (
 id int8 PRIMARY KEY, tenant_id int8 NOT NULL, store_id int8 NOT NULL, period varchar(7) NOT NULL, amount numeric(12,2) NOT NULL,
 record_count int4 NOT NULL, snapshot text NOT NULL, status varchar(16) NOT NULL, reason varchar(255) NOT NULL,
 create_by int8, create_time timestamp, update_by int8, update_time timestamp, deleted int4 NOT NULL DEFAULT 0
);
COMMENT ON TABLE salon_commission_settlement IS '提成月结审计单';
COMMENT ON COLUMN salon_commission_settlement.id IS '月结ID';
COMMENT ON COLUMN salon_commission_settlement.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_commission_settlement.store_id IS '门店ID';
COMMENT ON COLUMN salon_commission_settlement.period IS '结算月份';
COMMENT ON COLUMN salon_commission_settlement.amount IS '结算金额';
COMMENT ON COLUMN salon_commission_settlement.record_count IS '结算明细数量';
COMMENT ON COLUMN salon_commission_settlement.snapshot IS '结算明细快照';
COMMENT ON COLUMN salon_commission_settlement.status IS '结算与发放状态';
COMMENT ON COLUMN salon_commission_settlement.reason IS '结算说明';
COMMENT ON COLUMN salon_commission_settlement.create_by IS '结算人';
COMMENT ON COLUMN salon_commission_settlement.create_time IS '结算时间';
COMMENT ON COLUMN salon_commission_settlement.update_by IS '更新人';
COMMENT ON COLUMN salon_commission_settlement.update_time IS '更新时间';
COMMENT ON COLUMN salon_commission_settlement.deleted IS '逻辑删除';
CREATE TABLE IF NOT EXISTS salon_commission_record (
 id int8 PRIMARY KEY, tenant_id int8 NOT NULL, store_id int8 NOT NULL, staff_id int8, staff_name varchar(100), source_type varchar(16) NOT NULL,
 source_id int8 NOT NULL, source_no varchar(64), source_item_id int8 NOT NULL DEFAULT 0, item_name varchar(100), staff_role varchar(16) NOT NULL,
 face_amount numeric(12,2) NOT NULL DEFAULT 0, labor_basis numeric(12,2) NOT NULL DEFAULT 0, net_basis numeric(12,2), rule_id int8, rule_version int4,
 rule_snapshot text, share numeric(12,6) NOT NULL, commission_amount numeric(12,2), business_date date NOT NULL, period varchar(7) NOT NULL,
 status varchar(24) NOT NULL, direction varchar(16) NOT NULL, original_record_id int8 NOT NULL DEFAULT 0, refund_id int8 NOT NULL DEFAULT 0,
 settlement_id int8, reason varchar(255), create_by int8, create_time timestamp, update_by int8, update_time timestamp, deleted int4 NOT NULL DEFAULT 0
);
COMMENT ON TABLE salon_commission_record IS '员工提成应计/回冲/更正台账';
COMMENT ON COLUMN salon_commission_record.id IS '提成台账ID';
COMMENT ON COLUMN salon_commission_record.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_commission_record.store_id IS '门店ID';
COMMENT ON COLUMN salon_commission_record.staff_id IS '归属员工ID';
COMMENT ON COLUMN salon_commission_record.staff_name IS '员工名称快照';
COMMENT ON COLUMN salon_commission_record.source_type IS '来源类型';
COMMENT ON COLUMN salon_commission_record.source_id IS '原业务ID';
COMMENT ON COLUMN salon_commission_record.source_no IS '原业务单号';
COMMENT ON COLUMN salon_commission_record.source_item_id IS '原订单行ID';
COMMENT ON COLUMN salon_commission_record.item_name IS '项目名称快照';
COMMENT ON COLUMN salon_commission_record.staff_role IS '主员工/助理/销售角色';
COMMENT ON COLUMN salon_commission_record.face_amount IS '分摊业绩面额';
COMMENT ON COLUMN salon_commission_record.labor_basis IS '独立劳动计提基数';
COMMENT ON COLUMN salon_commission_record.net_basis IS '经营净值，待确认时NULL';
COMMENT ON COLUMN salon_commission_record.rule_id IS '规则ID';
COMMENT ON COLUMN salon_commission_record.rule_version IS '规则版本';
COMMENT ON COLUMN salon_commission_record.rule_snapshot IS '成交时规则快照';
COMMENT ON COLUMN salon_commission_record.share IS '人员份额';
COMMENT ON COLUMN salon_commission_record.commission_amount IS '应计金额，待确认时NULL';
COMMENT ON COLUMN salon_commission_record.business_date IS '业务发生日期';
COMMENT ON COLUMN salon_commission_record.period IS '结算归属月份';
COMMENT ON COLUMN salon_commission_record.status IS '待办/确认/结算状态';
COMMENT ON COLUMN salon_commission_record.direction IS '应计/退款/更正方向';
COMMENT ON COLUMN salon_commission_record.original_record_id IS '关联原台账ID';
COMMENT ON COLUMN salon_commission_record.refund_id IS '关联退款ID';
COMMENT ON COLUMN salon_commission_record.settlement_id IS '关联月结ID';
COMMENT ON COLUMN salon_commission_record.reason IS '回冲/调整原因';
COMMENT ON COLUMN salon_commission_record.create_by IS '创建人';
COMMENT ON COLUMN salon_commission_record.create_time IS '创建时间';
COMMENT ON COLUMN salon_commission_record.update_by IS '更新人';
COMMENT ON COLUMN salon_commission_record.update_time IS '更新时间';
COMMENT ON COLUMN salon_commission_record.deleted IS '逻辑删除';
CREATE UNIQUE INDEX IF NOT EXISTS uk_commission_accrual ON salon_commission_record(tenant_id,source_type,source_id,source_item_id,staff_role) WHERE deleted=0 AND direction='ACCRUAL';
-- 同一原计提在更正后可分属主助两人，同次退款按有效归属各记一行。
DROP INDEX IF EXISTS uk_commission_refund;
CREATE UNIQUE INDEX IF NOT EXISTS uk_commission_refund ON salon_commission_record(tenant_id,original_record_id,refund_id,COALESCE(staff_id,0)) WHERE deleted=0 AND direction='REFUND';
CREATE INDEX IF NOT EXISTS idx_commission_period ON salon_commission_record(tenant_id,store_id,period,staff_id) WHERE deleted=0;

INSERT INTO sys_menu(id,parent_id,name,type,path,component,tree_path,meta,perm,tenant_id,create_by,create_time,deleted)
SELECT v.id,v.parent_id,v.name,v.type,v.path,v.component,v.tree_path,v.meta,v.perm,1,0,CURRENT_TIMESTAMP,0 FROM (VALUES
 (230::int8,210::int8,'commissions',1,'commissions','biz/commissions/index','0,210','{"title":"员工绩效","icon":"users","rank":4,"showLink":true}',NULL),
 (231::int8,230::int8,'commissionList',4,NULL,NULL,'0,210,230','{"title":"查看绩效"}','biz:commission:list'),
 (232::int8,230::int8,'commissionRule',4,NULL,NULL,'0,210,230','{"title":"配置绩效规则"}','biz:commission:rule'),
 (233::int8,230::int8,'commissionConfirm',4,NULL,NULL,'0,210,230','{"title":"确认提成"}','biz:commission:confirm'),
 (234::int8,230::int8,'commissionSettle',4,NULL,NULL,'0,210,230','{"title":"提成月结"}','biz:commission:settle')
) v(id,parent_id,name,type,path,component,tree_path,meta,perm)
WHERE NOT EXISTS(SELECT 1 FROM sys_menu m WHERE m.id=v.id OR (v.perm IS NOT NULL AND m.perm=v.perm));
INSERT INTO sys_role_menu(role_id,menu_id,type)
SELECT r.id,m.id,1 FROM sys_role r CROSS JOIN sys_menu m WHERE r.deleted=0 AND r.code IN('ROOT','TENANT_ADMIN','STORE_MANAGER')
AND (m.id=230 OR m.perm IN('biz:commission:list','biz:commission:rule','biz:commission:confirm','biz:commission:settle'))
AND NOT EXISTS(SELECT 1 FROM sys_role_menu rm WHERE rm.role_id=r.id AND rm.menu_id=m.id AND rm.type=1);
