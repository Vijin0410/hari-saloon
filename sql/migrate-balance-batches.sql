-- 储值批次与原构成分配（PostgreSQL，开发库可直接执行；幂等）
-- 应用顺序：schema.sql + data.sql、migrate-activity-versioning.sql、migrate-p8-p9-finance.sql 后执行；先于 migrate-p7-commission.sql、migrate-stored-value-recon.sql。
CREATE TABLE IF NOT EXISTS salon_member_balance_batch (
    id int8 NOT NULL PRIMARY KEY, tenant_id int8 NOT NULL, store_id int8 NOT NULL, member_id int8 NOT NULL,
    recharge_order_id int8, source_type varchar(16) NOT NULL,
    principal_original numeric(12,2) NOT NULL DEFAULT 0, gift_original numeric(12,2) NOT NULL DEFAULT 0,
    principal_remaining numeric(12,2) NOT NULL DEFAULT 0, gift_remaining numeric(12,2) NOT NULL DEFAULT 0,
    frozen_gift_remaining numeric(12,2) NOT NULL DEFAULT 0, unfrozen_time timestamp, unlock_at timestamp, expire_time timestamp,
    restriction_json text, net_value_total numeric(12,2), net_value_remaining numeric(12,2), fee_status varchar(16) NOT NULL DEFAULT 'PENDING',
    status varchar(16) NOT NULL DEFAULT 'ACTIVE', create_by int8, create_time timestamp,
    update_by int8, update_time timestamp, deleted int4 DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_balance_batch_recharge ON salon_member_balance_batch(tenant_id,recharge_order_id) WHERE deleted=0 AND recharge_order_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_balance_batch_member ON salon_member_balance_batch(tenant_id,member_id,status,expire_time,create_time) WHERE deleted=0;
COMMENT ON TABLE salon_member_balance_batch IS '会员储值权益批次（本金/赠送原始构成及剩余）';
COMMENT ON COLUMN salon_member_balance_batch.id IS '批次ID';
COMMENT ON COLUMN salon_member_balance_batch.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_member_balance_batch.store_id IS '充值门店ID';
COMMENT ON COLUMN salon_member_balance_batch.member_id IS '会员ID';
COMMENT ON COLUMN salon_member_balance_batch.recharge_order_id IS '来源充值单ID';
COMMENT ON COLUMN salon_member_balance_batch.source_type IS '来源类型（RECHARGE/MANUAL/TRANSFER）';
COMMENT ON COLUMN salon_member_balance_batch.principal_original IS '原始本金面额';
COMMENT ON COLUMN salon_member_balance_batch.gift_original IS '原始赠送面额';
COMMENT ON COLUMN salon_member_balance_batch.principal_remaining IS '剩余本金面额';
COMMENT ON COLUMN salon_member_balance_batch.gift_remaining IS '剩余赠送面额';
COMMENT ON COLUMN salon_member_balance_batch.frozen_gift_remaining IS '仍冻结、不可参与核销的赠送余额';
COMMENT ON COLUMN salon_member_balance_batch.unfrozen_time IS '实际解冻时间';
COMMENT ON COLUMN salon_member_balance_batch.unlock_at IS '按充值活动快照约定的赠送解冻时间';
COMMENT ON COLUMN salon_member_balance_batch.expire_time IS '赠送权益失效时间';
COMMENT ON COLUMN salon_member_balance_batch.restriction_json IS '活动使用限制快照JSON';
COMMENT ON COLUMN salon_member_balance_batch.net_value_total IS '渠道费用确认后的商家净入账价值，未知为NULL';
COMMENT ON COLUMN salon_member_balance_batch.net_value_remaining IS '剩余商家净入账价值';
COMMENT ON COLUMN salon_member_balance_batch.fee_status IS '费用状态（PENDING/CONFIRMED）';
COMMENT ON COLUMN salon_member_balance_batch.status IS '批次状态（ACTIVE/EXPIRED/REVERSED）';
COMMENT ON COLUMN salon_member_balance_batch.create_by IS '创建人ID';
COMMENT ON COLUMN salon_member_balance_batch.create_time IS '创建时间';
COMMENT ON COLUMN salon_member_balance_batch.update_by IS '更新人ID';
COMMENT ON COLUMN salon_member_balance_batch.update_time IS '更新时间';
COMMENT ON COLUMN salon_member_balance_batch.deleted IS '逻辑删除标记';

CREATE TABLE IF NOT EXISTS salon_balance_allocation (
    id int8 NOT NULL PRIMARY KEY, tenant_id int8 NOT NULL, member_id int8 NOT NULL, batch_id int8 NOT NULL,
    direction varchar(16) NOT NULL, order_id int8, order_item_id int8, refund_id int8, source_allocation_id int8,
    face_amount numeric(12,2) NOT NULL DEFAULT 0, principal_amount numeric(12,2) NOT NULL DEFAULT 0,
    gift_amount numeric(12,2) NOT NULL DEFAULT 0, net_value_amount numeric(12,2),
    create_by int8, create_time timestamp, update_by int8, update_time timestamp, deleted int4 DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_balance_alloc_order ON salon_balance_allocation(tenant_id,order_id,direction) WHERE deleted=0;
CREATE INDEX IF NOT EXISTS idx_balance_alloc_refund ON salon_balance_allocation(tenant_id,refund_id) WHERE deleted=0;
CREATE INDEX IF NOT EXISTS idx_balance_alloc_batch ON salon_balance_allocation(tenant_id,batch_id,create_time) WHERE deleted=0;
COMMENT ON TABLE salon_balance_allocation IS '储值批次消费/退款原构成分配明细';
COMMENT ON COLUMN salon_balance_allocation.id IS '分配ID';
COMMENT ON COLUMN salon_balance_allocation.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_balance_allocation.member_id IS '会员ID';
COMMENT ON COLUMN salon_balance_allocation.batch_id IS '储值批次ID';
COMMENT ON COLUMN salon_balance_allocation.direction IS '方向（CONSUME消费/REFUND退款/REVERSAL撤销）';
COMMENT ON COLUMN salon_balance_allocation.order_id IS '关联订单ID';
COMMENT ON COLUMN salon_balance_allocation.order_item_id IS '关联订单行ID';
COMMENT ON COLUMN salon_balance_allocation.refund_id IS '关联退款单ID';
COMMENT ON COLUMN salon_balance_allocation.source_allocation_id IS '退款对应原消费分配ID';
COMMENT ON COLUMN salon_balance_allocation.face_amount IS '顾客权益面额';
COMMENT ON COLUMN salon_balance_allocation.principal_amount IS '其中本金面额';
COMMENT ON COLUMN salon_balance_allocation.gift_amount IS '其中赠送面额';
COMMENT ON COLUMN salon_balance_allocation.net_value_amount IS '对应商家净入账价值，渠道费用待确认时为空';
COMMENT ON COLUMN salon_balance_allocation.create_by IS '创建人ID';
COMMENT ON COLUMN salon_balance_allocation.create_time IS '创建时间';
COMMENT ON COLUMN salon_balance_allocation.update_by IS '更新人ID';
COMMENT ON COLUMN salon_balance_allocation.update_time IS '更新时间';
COMMENT ON COLUMN salon_balance_allocation.deleted IS '逻辑删除标记';

CREATE TABLE IF NOT EXISTS salon_order_line_settlement (
    id int8 NOT NULL PRIMARY KEY, tenant_id int8 NOT NULL, order_id int8 NOT NULL, order_item_id int8 NOT NULL,
    labor_base numeric(12,2) NOT NULL DEFAULT 0, point_amount numeric(12,2) NOT NULL DEFAULT 0,
    balance_amount numeric(12,2) NOT NULL DEFAULT 0, external_amount numeric(12,2) NOT NULL DEFAULT 0,
    create_by int8, create_time timestamp, update_by int8, update_time timestamp, deleted int4 DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_order_line_settlement ON salon_order_line_settlement(tenant_id,order_id,order_item_id) WHERE deleted=0;
COMMENT ON TABLE salon_order_line_settlement IS '订单逐行劳动基数及支付构成快照';
COMMENT ON COLUMN salon_order_line_settlement.id IS '结算快照ID';
COMMENT ON COLUMN salon_order_line_settlement.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_order_line_settlement.order_id IS '订单ID';
COMMENT ON COLUMN salon_order_line_settlement.order_item_id IS '订单行ID';
COMMENT ON COLUMN salon_order_line_settlement.labor_base IS '劳动计提基数（折后、支付前）';
COMMENT ON COLUMN salon_order_line_settlement.point_amount IS '积分支付折算面额';
COMMENT ON COLUMN salon_order_line_settlement.balance_amount IS '储值余额支付面额';
COMMENT ON COLUMN salon_order_line_settlement.external_amount IS '外部支付面额';
COMMENT ON COLUMN salon_order_line_settlement.create_by IS '创建人ID';
COMMENT ON COLUMN salon_order_line_settlement.create_time IS '创建时间';
COMMENT ON COLUMN salon_order_line_settlement.update_by IS '更新人ID';
COMMENT ON COLUMN salon_order_line_settlement.update_time IS '更新时间';
COMMENT ON COLUMN salon_order_line_settlement.deleted IS '逻辑删除标记';

CREATE TABLE IF NOT EXISTS salon_recharge_refund (
    id int8 PRIMARY KEY, tenant_id int8 NOT NULL, recharge_order_id int8 NOT NULL, batch_id int8 NOT NULL,
    member_id int8 NOT NULL, store_id int8 NOT NULL, refund_no varchar(32) NOT NULL,
    refund_type varchar(24) NOT NULL, principal_amount numeric(12,2) NOT NULL,
    gift_amount numeric(12,2) NOT NULL, frozen_amount numeric(12,2) NOT NULL,
    net_value_amount numeric(12,2), pay_method int4, pay_record_id int8, channel varchar(32),
    status varchar(24) NOT NULL, channel_refund_no varchar(128), raw_payload text,
    reason varchar(500) NOT NULL, evidence_reference varchar(500), last_error varchar(1000), success_time timestamp,
    create_by int8, create_time timestamp, update_by int8, update_time timestamp, deleted int4 DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_recharge_refund_batch ON salon_recharge_refund(tenant_id,batch_id) WHERE deleted=0;
CREATE UNIQUE INDEX IF NOT EXISTS uk_recharge_refund_no ON salon_recharge_refund(tenant_id,refund_no) WHERE deleted=0;
COMMENT ON TABLE salon_recharge_refund IS '充值撤销与整批剩余权益退卡单据';
COMMENT ON COLUMN salon_recharge_refund.id IS '退款单ID';
COMMENT ON COLUMN salon_recharge_refund.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_recharge_refund.recharge_order_id IS '原充值单ID';
COMMENT ON COLUMN salon_recharge_refund.batch_id IS '原充值批次ID';
COMMENT ON COLUMN salon_recharge_refund.member_id IS '会员ID';
COMMENT ON COLUMN salon_recharge_refund.store_id IS '充值门店ID';
COMMENT ON COLUMN salon_recharge_refund.refund_no IS '商户退款单号（渠道幂等键）';
COMMENT ON COLUMN salon_recharge_refund.refund_type IS '类型（REVERSAL撤销/RETURN_CARD退卡）';
COMMENT ON COLUMN salon_recharge_refund.principal_amount IS '应退顾客本金（不扣平台手续费）';
COMMENT ON COLUMN salon_recharge_refund.gift_amount IS '撤回剩余赠送面额';
COMMENT ON COLUMN salon_recharge_refund.frozen_amount IS '撤回冻结赠送面额';
COMMENT ON COLUMN salon_recharge_refund.net_value_amount IS '撤回待核销净值（费用未知时为空）';
COMMENT ON COLUMN salon_recharge_refund.pay_method IS '原充值支付方式';
COMMENT ON COLUMN salon_recharge_refund.pay_record_id IS '原支付流水ID';
COMMENT ON COLUMN salon_recharge_refund.channel IS '原路退款渠道';
COMMENT ON COLUMN salon_recharge_refund.status IS '状态（REQUESTED/PROCESSING/SUCCESS/FAILED）';
COMMENT ON COLUMN salon_recharge_refund.channel_refund_no IS '渠道退款单号';
COMMENT ON COLUMN salon_recharge_refund.raw_payload IS '渠道原始结果';
COMMENT ON COLUMN salon_recharge_refund.reason IS '原因及协议说明';
COMMENT ON COLUMN salon_recharge_refund.evidence_reference IS '线下实际退款凭证';
COMMENT ON COLUMN salon_recharge_refund.last_error IS '失败或待处理说明';
COMMENT ON COLUMN salon_recharge_refund.success_time IS '成功时间';
COMMENT ON COLUMN salon_recharge_refund.create_by IS '创建人ID';
COMMENT ON COLUMN salon_recharge_refund.create_time IS '创建时间';
COMMENT ON COLUMN salon_recharge_refund.update_by IS '更新人ID';
COMMENT ON COLUMN salon_recharge_refund.update_time IS '更新时间';
COMMENT ON COLUMN salon_recharge_refund.deleted IS '逻辑删除标记';

INSERT INTO sys_menu(id,parent_id,name,type,tree_path,meta,perm,tenant_id,create_by,create_time,deleted)
SELECT 240,168,'rechargeRefund',4,'0,17,168','{"title":"充值退卡与撤销"}','biz:recharge:refund',1,0,CURRENT_TIMESTAMP,0
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id=240 OR perm='biz:recharge:refund');
INSERT INTO sys_role_menu(role_id,menu_id,type)
SELECT r.id,m.id,1 FROM sys_role r CROSS JOIN sys_menu m
WHERE r.code IN ('ROOT','TENANT_ADMIN','STORE_MANAGER') AND m.perm='biz:recharge:refund'
AND NOT EXISTS(SELECT 1 FROM sys_role_menu x WHERE x.role_id=r.id AND x.menu_id=m.id AND x.type=1);
