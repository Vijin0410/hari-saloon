-- ===== P4.1 充值活动版本、冻结/过期/使用限制与充值规则快照 =====
-- 开发环境可在清库后执行；脚本可重复执行，不迁移历史业务数据。
-- 应用顺序：schema.sql + data.sql 后执行；先于 migrate-balance-batches.sql、migrate-p7-commission.sql、migrate-stored-value-recon.sql。

ALTER TABLE salon_recharge_activity ADD COLUMN IF NOT EXISTS gift_mode varchar(16);
ALTER TABLE salon_recharge_activity ADD COLUMN IF NOT EXISTS gift_rate numeric(12, 6);
ALTER TABLE salon_recharge_activity ADD COLUMN IF NOT EXISTS gift_cap numeric(12, 2);
ALTER TABLE salon_recharge_activity ADD COLUMN IF NOT EXISTS freeze_mode varchar(16);
ALTER TABLE salon_recharge_activity ADD COLUMN IF NOT EXISTS freeze_days int4;
ALTER TABLE salon_recharge_activity ADD COLUMN IF NOT EXISTS unfreeze_time timestamp;
ALTER TABLE salon_recharge_activity ADD COLUMN IF NOT EXISTS gift_valid_days int4;
ALTER TABLE salon_recharge_activity ADD COLUMN IF NOT EXISTS gift_expire_time timestamp;
ALTER TABLE salon_recharge_activity ADD COLUMN IF NOT EXISTS principal_usable_when_frozen int4;
ALTER TABLE salon_recharge_activity ADD COLUMN IF NOT EXISTS gift_independent_use int4;
ALTER TABLE salon_recharge_activity ADD COLUMN IF NOT EXISTS near_expiry_priority int4;
ALTER TABLE salon_recharge_activity ADD COLUMN IF NOT EXISTS min_consume_amount numeric(12, 2);
ALTER TABLE salon_recharge_activity ADD COLUMN IF NOT EXISTS single_use_limit numeric(12, 2);
ALTER TABLE salon_recharge_activity ADD COLUMN IF NOT EXISTS period_use_limit numeric(12, 2);
ALTER TABLE salon_recharge_activity ADD COLUMN IF NOT EXISTS period_days int4;
ALTER TABLE salon_recharge_activity ADD COLUMN IF NOT EXISTS allow_member_discount int4;
ALTER TABLE salon_recharge_activity ADD COLUMN IF NOT EXISTS allow_points int4;
ALTER TABLE salon_recharge_activity ADD COLUMN IF NOT EXISTS allow_other_discount int4;
ALTER TABLE salon_recharge_activity ADD COLUMN IF NOT EXISTS allowed_store_ids text;
ALTER TABLE salon_recharge_activity ADD COLUMN IF NOT EXISTS allowed_item_types text;
ALTER TABLE salon_recharge_activity ADD COLUMN IF NOT EXISTS allowed_item_ids text;
ALTER TABLE salon_recharge_activity ADD COLUMN IF NOT EXISTS version_no int4;
ALTER TABLE salon_recharge_activity ADD COLUMN IF NOT EXISTS publish_status varchar(16);
ALTER TABLE salon_recharge_activity ADD COLUMN IF NOT EXISTS published_at timestamp;
ALTER TABLE salon_recharge_activity ADD COLUMN IF NOT EXISTS published_by int8;
ALTER TABLE salon_recharge_activity ALTER COLUMN gift_amount DROP NOT NULL;

CREATE TABLE IF NOT EXISTS salon_recharge_activity_version (
    id int8 PRIMARY KEY, tenant_id int8 NOT NULL, activity_id int8 NOT NULL, version_no int4 NOT NULL,
    rule_snapshot text NOT NULL, create_by int8, create_time timestamp, update_by int8, update_time timestamp,
    deleted int4 NOT NULL DEFAULT 0,
    CONSTRAINT uk_recharge_activity_version UNIQUE (tenant_id, activity_id, version_no)
);
COMMENT ON TABLE salon_recharge_activity_version IS '充值活动不可变发布版本';
COMMENT ON COLUMN salon_recharge_activity_version.id IS '发布版本ID';
COMMENT ON COLUMN salon_recharge_activity_version.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_recharge_activity_version.activity_id IS '活动模板ID';
COMMENT ON COLUMN salon_recharge_activity_version.version_no IS '活动发布版本号';
COMMENT ON COLUMN salon_recharge_activity_version.rule_snapshot IS '完整活动规则快照JSON';
COMMENT ON COLUMN salon_recharge_activity_version.create_by IS '发布人ID';
COMMENT ON COLUMN salon_recharge_activity_version.create_time IS '发布时间';
COMMENT ON COLUMN salon_recharge_activity_version.update_by IS '更新人ID';
COMMENT ON COLUMN salon_recharge_activity_version.update_time IS '更新时间';
COMMENT ON COLUMN salon_recharge_activity_version.deleted IS '逻辑删除标记';
-- 已有开发示例活动不补造发布事实；开发重置后由真实发布服务生成版本。

UPDATE salon_recharge_activity
SET gift_mode = COALESCE(gift_mode, 'FIXED'),
    freeze_mode = COALESCE(freeze_mode, 'NONE'),
    principal_usable_when_frozen = COALESCE(principal_usable_when_frozen, 1),
    gift_independent_use = COALESCE(gift_independent_use, 1),
    near_expiry_priority = COALESCE(near_expiry_priority, 1),
    allow_member_discount = COALESCE(allow_member_discount, 1),
    allow_points = COALESCE(allow_points, 1),
    allow_other_discount = COALESCE(allow_other_discount, 1),
    version_no = COALESCE(version_no, 1),
    publish_status = COALESCE(publish_status, 'DRAFT')
WHERE deleted = 0;

CREATE INDEX IF NOT EXISTS idx_salon_recharge_activity_publish
    ON salon_recharge_activity (tenant_id, publish_status, status, threshold_amount)
    WHERE deleted = 0;

COMMENT ON COLUMN salon_recharge_activity.gift_mode IS '赠送模式（FIXED=固定金额，RATE=按比例）';
COMMENT ON COLUMN salon_recharge_activity.gift_rate IS '赠送比例（0.10表示10%）';
COMMENT ON COLUMN salon_recharge_activity.gift_cap IS '按比例赠送上限（NULL=不限制）';
COMMENT ON COLUMN salon_recharge_activity.freeze_mode IS '赠送冻结模式（NONE/DAYS/NEXT_MONTH/UNTIL_DATE）';
COMMENT ON COLUMN salon_recharge_activity.freeze_days IS '赠送冻结天数（DAYS模式）';
COMMENT ON COLUMN salon_recharge_activity.unfreeze_time IS '指定解冻时间（UNTIL_DATE模式）';
COMMENT ON COLUMN salon_recharge_activity.gift_valid_days IS '赠送有效天数（NULL=不设置）';
COMMENT ON COLUMN salon_recharge_activity.gift_expire_time IS '赠送失效时间（NULL=按有效天数或长期有效）';
COMMENT ON COLUMN salon_recharge_activity.principal_usable_when_frozen IS '冻结期间本金是否可用（1=是 0=否）';
COMMENT ON COLUMN salon_recharge_activity.gift_independent_use IS '赠送是否允许独立使用（1=是 0=否）';
COMMENT ON COLUMN salon_recharge_activity.near_expiry_priority IS '是否临期赠送优先（1=是 0=否）';
COMMENT ON COLUMN salon_recharge_activity.min_consume_amount IS '赠送最低消费金额';
COMMENT ON COLUMN salon_recharge_activity.single_use_limit IS '单笔赠送使用上限';
COMMENT ON COLUMN salon_recharge_activity.period_use_limit IS '周期赠送使用上限';
COMMENT ON COLUMN salon_recharge_activity.period_days IS '周期使用上限的周期天数';
COMMENT ON COLUMN salon_recharge_activity.allow_member_discount IS '是否允许与会员折扣叠加（1=是 0=否）';
COMMENT ON COLUMN salon_recharge_activity.allow_points IS '是否允许与积分抵扣叠加（1=是 0=否）';
COMMENT ON COLUMN salon_recharge_activity.allow_other_discount IS '是否允许与其他优惠叠加（1=是 0=否）';
COMMENT ON COLUMN salon_recharge_activity.allowed_store_ids IS '适用门店ID JSON数组（NULL=全部门店）';
COMMENT ON COLUMN salon_recharge_activity.allowed_item_types IS '适用项目/商品类型 JSON数组（NULL=全部类型）';
COMMENT ON COLUMN salon_recharge_activity.allowed_item_ids IS '适用项目/商品ID JSON数组（NULL=全部项目）';
COMMENT ON COLUMN salon_recharge_activity.version_no IS '发布版本号，每次发布递增';
COMMENT ON COLUMN salon_recharge_activity.publish_status IS '发布状态（DRAFT/PUBLISHED/DISABLED）';
COMMENT ON COLUMN salon_recharge_activity.published_at IS '发布时间';
COMMENT ON COLUMN salon_recharge_activity.published_by IS '发布人ID';

ALTER TABLE salon_recharge_order ADD COLUMN IF NOT EXISTS activity_version_no int4;
ALTER TABLE salon_recharge_order ADD COLUMN IF NOT EXISTS activity_snapshot text;
UPDATE salon_recharge_order o
SET activity_version_no = a.version_no
FROM salon_recharge_activity a
WHERE o.activity_id = a.id AND o.activity_version_no IS NULL;
COMMENT ON COLUMN salon_recharge_order.activity_version_no IS '充值成功时命中的活动发布版本号';
COMMENT ON COLUMN salon_recharge_order.activity_snapshot IS '充值成功时完整活动规则快照（JSON文本）';
