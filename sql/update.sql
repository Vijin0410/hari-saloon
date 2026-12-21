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

-- 2026-12-18 抖音团购核销。前置为系统表及收银中心菜单20，270至273须空闲或为同名菜单。
-- 新增独立核销台账及预置角色权限，不写支付、财务或绩效。未配置抖音门店时禁用渠道。
BEGIN;
-- PostgreSQL，普通抖音团购券。一次准备只允许消费一张，同券未撤销时禁止重复提交。
CREATE TABLE IF NOT EXISTS salon_douyin_voucher (
    id bigint PRIMARY KEY,
    tenant_id bigint NOT NULL,
    store_id bigint NOT NULL,
    poi_id varchar(64) NOT NULL,
    batch_no varchar(40) NOT NULL,
    certificate_id varchar(100) NOT NULL,
    title varchar(300) NOT NULL,
    verify_id varchar(100),
    status varchar(24) NOT NULL,
    verified_at timestamp,
    cancel_reason varchar(200),
    cancel_by bigint,
    cancelled_at timestamp,
    code_cipher text NOT NULL,
    token_cipher text,
    create_by bigint NOT NULL,
    create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_by bigint,
    update_time timestamp,
    deleted smallint NOT NULL DEFAULT 0
);
COMMENT ON TABLE salon_douyin_voucher IS '抖音团购券核销台账';
COMMENT ON COLUMN salon_douyin_voucher.id IS '记录ID';
COMMENT ON COLUMN salon_douyin_voucher.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_douyin_voucher.store_id IS '门店ID';
COMMENT ON COLUMN salon_douyin_voucher.poi_id IS '抖音门店标识或演示标记';
COMMENT ON COLUMN salon_douyin_voucher.batch_no IS '验券准备批次';
COMMENT ON COLUMN salon_douyin_voucher.certificate_id IS '平台券标识';
COMMENT ON COLUMN salon_douyin_voucher.title IS '套餐名称';
COMMENT ON COLUMN salon_douyin_voucher.verify_id IS '平台核销流水号';
COMMENT ON COLUMN salon_douyin_voucher.status IS '核销状态';
COMMENT ON COLUMN salon_douyin_voucher.verified_at IS '发起核销时间';
COMMENT ON COLUMN salon_douyin_voucher.cancel_reason IS '撤销原因';
COMMENT ON COLUMN salon_douyin_voucher.cancel_by IS '撤销人ID';
COMMENT ON COLUMN salon_douyin_voucher.cancelled_at IS '撤销成功时间';
COMMENT ON COLUMN salon_douyin_voucher.code_cipher IS '加密保存的平台密文券码';
COMMENT ON COLUMN salon_douyin_voucher.token_cipher IS '加密保存的验券凭据';
COMMENT ON COLUMN salon_douyin_voucher.create_by IS '验券人ID';
COMMENT ON COLUMN salon_douyin_voucher.create_time IS '验券准备时间';
COMMENT ON COLUMN salon_douyin_voucher.update_by IS '更新人ID';
COMMENT ON COLUMN salon_douyin_voucher.update_time IS '更新时间';
COMMENT ON COLUMN salon_douyin_voucher.deleted IS '逻辑删除标记';
CREATE UNIQUE INDEX IF NOT EXISTS uk_dy_active_cert ON salon_douyin_voucher
    (tenant_id, (poi_id='DEMO'), certificate_id) WHERE deleted=0 AND status IN ('VERIFYING','UNKNOWN','VERIFIED','CANCELLING','CANCEL_UNKNOWN');
CREATE UNIQUE INDEX IF NOT EXISTS uk_dy_used_batch ON salon_douyin_voucher(tenant_id,batch_no)
    WHERE deleted=0 AND status!='PREPARED';
CREATE INDEX IF NOT EXISTS idx_dy_store_time ON salon_douyin_voucher(tenant_id,store_id,create_time DESC) WHERE deleted=0;
INSERT INTO sys_menu(id,parent_id,name,type,path,component,tree_path,meta,perm,tenant_id,create_by,create_time,deleted)
SELECT v.*,1,0,CURRENT_TIMESTAMP,0 FROM (VALUES
 (270::bigint,20::bigint,'douyinVoucher',1,'douyin','biz/douyin/index','0,20','{"title":"抖音团购核销","icon":"ticket","rank":3,"showLink":true}',NULL),
 (271,270,'douyinList',4,NULL,NULL,'0,20,270','{"title":"查看核销台账"}','biz:douyin:list'),
 (272,270,'douyinVerify',4,NULL,NULL,'0,20,270','{"title":"验券与核销"}','biz:douyin:verify'),
 (273,270,'douyinCancel',4,NULL,NULL,'0,20,270','{"title":"撤销核销"}','biz:douyin:cancel')
) v(id,parent_id,name,type,path,component,tree_path,meta,perm)
WHERE NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.id=v.id AND m.name=v.name AND m.deleted=0);

INSERT INTO sys_role_menu(role_id,menu_id,type)
SELECT r.id,m.id,1 FROM sys_role r CROSS JOIN sys_menu m
WHERE r.deleted=0 AND m.deleted=0 AND m.id IN (20,270,271,272,273)
 AND ((r.code='ROOT' AND r.tenant_id=1) OR r.code IN ('TENANT_ADMIN','STORE_MANAGER')
   OR (r.code='STORE_STAFF' AND m.id!=273))
ON CONFLICT (role_id,menu_id,type) DO NOTHING;
COMMIT;

-- 2026-12-18 团购服务套餐及开单。前置为核销表、菜单270和支付字典。新增版本快照及店长配置权限，保留历史履约记录。
BEGIN;

-- PostgreSQL 团购服务订单与套餐版本
ALTER TABLE salon_douyin_voucher ADD COLUMN IF NOT EXISTS product_id varchar(100);
COMMENT ON COLUMN salon_douyin_voucher.product_id IS '抖音商品标识';
ALTER TABLE salon_douyin_voucher ADD COLUMN IF NOT EXISTS sku_id varchar(100);
COMMENT ON COLUMN salon_douyin_voucher.sku_id IS '抖音规格标识';
ALTER TABLE salon_douyin_voucher ADD COLUMN IF NOT EXISTS platform_order varchar(100);
COMMENT ON COLUMN salon_douyin_voucher.platform_order IS '抖音订单标识';
ALTER TABLE salon_douyin_voucher ADD COLUMN IF NOT EXISTS buyer_paid numeric(12,2);
COMMENT ON COLUMN salon_douyin_voucher.buyer_paid IS '平台返回用户实付（元）';
ALTER TABLE salon_douyin_voucher ADD COLUMN IF NOT EXISTS plan_id bigint;
COMMENT ON COLUMN salon_douyin_voucher.plan_id IS '核销套餐版本';
ALTER TABLE salon_douyin_voucher ADD COLUMN IF NOT EXISTS staff_id bigint;
COMMENT ON COLUMN salon_douyin_voucher.staff_id IS '核销主服务人员ID';
ALTER TABLE salon_douyin_voucher ADD COLUMN IF NOT EXISTS assistant_id bigint;
COMMENT ON COLUMN salon_douyin_voucher.assistant_id IS '核销助理ID';
ALTER TABLE salon_douyin_voucher ADD COLUMN IF NOT EXISTS order_id bigint;
COMMENT ON COLUMN salon_douyin_voucher.order_id IS '关联消费订单ID';
ALTER TABLE salon_douyin_voucher ADD COLUMN IF NOT EXISTS order_no varchar(32);
COMMENT ON COLUMN salon_douyin_voucher.order_no IS '关联消费订单号';
ALTER TABLE salon_douyin_voucher ADD COLUMN IF NOT EXISTS expected_amount numeric(12,2);
COMMENT ON COLUMN salon_douyin_voucher.expected_amount IS '套餐预计费前应收（元）';

CREATE UNIQUE INDEX IF NOT EXISTS uk_dy_occupied ON salon_douyin_voucher
    (tenant_id, (poi_id='DEMO'), certificate_id) WHERE deleted=0 AND status NOT IN ('PREPARED','CANCELLED');
CREATE UNIQUE INDEX IF NOT EXISTS uk_dy_order ON salon_douyin_voucher(tenant_id,order_id) WHERE order_id IS NOT NULL;
CREATE TABLE IF NOT EXISTS salon_douyin_plan (
 id bigint PRIMARY KEY, tenant_id bigint NOT NULL, store_id bigint NOT NULL, poi_id varchar(64) NOT NULL,
 product_id varchar(100) NOT NULL, sku_id varchar(100) NOT NULL, items_json text NOT NULL,
 create_by bigint NOT NULL, create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE salon_douyin_plan IS '抖音普通服务套餐绑定历史（仅追加）';
COMMENT ON COLUMN salon_douyin_plan.id IS '套餐版本';
COMMENT ON COLUMN salon_douyin_plan.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_douyin_plan.store_id IS '门店ID';
COMMENT ON COLUMN salon_douyin_plan.poi_id IS '抖音门店标识或演示标记';
COMMENT ON COLUMN salon_douyin_plan.product_id IS '抖音商品标识';
COMMENT ON COLUMN salon_douyin_plan.sku_id IS '抖音规格标识';
COMMENT ON COLUMN salon_douyin_plan.items_json IS '服务明细与分项金额快照';
COMMENT ON COLUMN salon_douyin_plan.create_by IS '配置人ID';
COMMENT ON COLUMN salon_douyin_plan.create_time IS '配置时间';
CREATE INDEX IF NOT EXISTS idx_dy_plan ON salon_douyin_plan(tenant_id,store_id,poi_id,product_id,sku_id,id DESC);
COMMENT ON COLUMN salon_order_payment.pay_method IS '支付方式（字典 pay_method，9为抖音团购应收）';
INSERT INTO sys_menu(id,parent_id,name,type,path,component,tree_path,meta,perm,tenant_id,create_by,create_time,deleted)
SELECT v.*,1,0,CURRENT_TIMESTAMP,0 FROM (VALUES
 (274,270,'douyinBind',4,NULL,NULL,'0,20,270','{"title":"绑定服务套餐"}','biz:douyin:bind')
) v(id,parent_id,name,type,path,component,tree_path,meta,perm)
WHERE NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.id=v.id AND m.name=v.name AND m.deleted=0);
INSERT INTO sys_role_menu(role_id,menu_id,type)
SELECT r.id,274,1 FROM sys_role r WHERE r.deleted=0 AND ((r.code='ROOT' AND r.tenant_id=1) OR r.code IN ('TENANT_ADMIN','STORE_MANAGER'))
ON CONFLICT (role_id,menu_id,type) DO NOTHING;
INSERT INTO sys_dict (id,type_code,name,value,sort,status,defaulted,tenant_id)
SELECT 89,'pay_method','抖音团购','9',9,1,0,1 WHERE NOT EXISTS (SELECT 1 FROM sys_dict WHERE tenant_id=1 AND type_code='pay_method' AND value='9');
INSERT INTO sys_dict (id,type_code,name,value,sort,status,defaulted,tenant_id)
SELECT (SELECT max(id) FROM sys_dict)+row_number() OVER(ORDER BY t.tenant_id),'pay_method','抖音团购','9',9,1,0,t.tenant_id
FROM sys_dict_type t WHERE t.code='pay_method' AND t.deleted=0 AND NOT EXISTS
 (SELECT 1 FROM sys_dict d WHERE d.tenant_id=t.tenant_id AND d.type_code='pay_method' AND d.value='9');
COMMIT;

-- 2026-12-18 抖音逐券到账核对。前置为套餐开单增量，新增账单字段与店长权限，历史不自动确认。
BEGIN;

-- PostgreSQL 抖音逐券手工核对
ALTER TABLE salon_douyin_voucher ADD COLUMN IF NOT EXISTS statement_ref varchar(80);
COMMENT ON COLUMN salon_douyin_voucher.statement_ref IS '账单明细唯一编号';
ALTER TABLE salon_douyin_voucher ADD COLUMN IF NOT EXISTS settled_gross numeric(12,2);
COMMENT ON COLUMN salon_douyin_voucher.settled_gross IS '账单费前分账金额（元）';
ALTER TABLE salon_douyin_voucher ADD COLUMN IF NOT EXISTS settled_fee numeric(12,2);
COMMENT ON COLUMN salon_douyin_voucher.settled_fee IS '账单手续费（元）';
ALTER TABLE salon_douyin_voucher ADD COLUMN IF NOT EXISTS settled_net numeric(12,2);
COMMENT ON COLUMN salon_douyin_voucher.settled_net IS '实际到账金额（元）';
ALTER TABLE salon_douyin_voucher ADD COLUMN IF NOT EXISTS received_date date;
COMMENT ON COLUMN salon_douyin_voucher.received_date IS '银行到账日期';
ALTER TABLE salon_douyin_voucher ADD COLUMN IF NOT EXISTS settled_by bigint;
COMMENT ON COLUMN salon_douyin_voucher.settled_by IS '核对人ID';
ALTER TABLE salon_douyin_voucher ADD COLUMN IF NOT EXISTS settled_at timestamp;
COMMENT ON COLUMN salon_douyin_voucher.settled_at IS '核对时间';

CREATE UNIQUE INDEX IF NOT EXISTS uk_dy_statement ON salon_douyin_voucher(tenant_id,statement_ref)
    WHERE deleted=0 AND statement_ref IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_dy_received ON salon_douyin_voucher(tenant_id,store_id,received_date)
    WHERE deleted=0 AND received_date IS NOT NULL;
INSERT INTO sys_menu(id,parent_id,name,type,path,component,tree_path,meta,perm,tenant_id,create_by,create_time,deleted)
SELECT v.*,1,0,CURRENT_TIMESTAMP,0 FROM (VALUES
 (275,270,'douyinSettle',4,NULL,NULL,'0,20,270','{"title":"核对团购到账"}','biz:douyin:settle')
) v(id,parent_id,name,type,path,component,tree_path,meta,perm)
WHERE NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.id=v.id AND m.name=v.name AND m.deleted=0);
INSERT INTO sys_role_menu(role_id,menu_id,type)
SELECT r.id,275,1 FROM sys_role r WHERE r.deleted=0 AND ((r.code='ROOT' AND r.tenant_id=1) OR r.code IN ('TENANT_ADMIN','STORE_MANAGER'))
ON CONFLICT (role_id,menu_id,type) DO NOTHING;
COMMIT;

-- 2026-12-18 排班与预约。依赖系统用户、门店及菜单20，新增日程、改期通知及角色权限。
BEGIN;
CREATE TABLE IF NOT EXISTS salon_agenda (
    id bigint PRIMARY KEY,
    tenant_id bigint NOT NULL,
    store_id bigint NOT NULL,
    staff_id bigint NOT NULL,
    work_day date NOT NULL,
    start_at time NOT NULL,
    end_at time NOT NULL,
    kind varchar(12) NOT NULL CHECK(kind IN ('SHIFT','BOOK')),
    state varchar(12) NOT NULL DEFAULT 'ACTIVE',
    service_id bigint,
    guest varchar(40),
    phone varchar(11),
    version int NOT NULL DEFAULT 1,
    create_by bigint NOT NULL,
    create_time timestamp DEFAULT now(), CHECK(start_at<end_at)
);
COMMENT ON TABLE salon_agenda IS '员工班次与服务预约';
COMMENT ON COLUMN salon_agenda.id IS '日程ID';
COMMENT ON COLUMN salon_agenda.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_agenda.store_id IS '门店ID';
COMMENT ON COLUMN salon_agenda.staff_id IS '员工ID';
COMMENT ON COLUMN salon_agenda.work_day IS '营业日';
COMMENT ON COLUMN salon_agenda.start_at IS '开始时间';
COMMENT ON COLUMN salon_agenda.end_at IS '结束时间';
COMMENT ON COLUMN salon_agenda.kind IS '日程类型';
COMMENT ON COLUMN salon_agenda.state IS '日程状态';
COMMENT ON COLUMN salon_agenda.service_id IS '服务项目ID';
COMMENT ON COLUMN salon_agenda.guest IS '顾客称呼';
COMMENT ON COLUMN salon_agenda.phone IS '联系手机';
COMMENT ON COLUMN salon_agenda.version IS '日程版本';
COMMENT ON COLUMN salon_agenda.create_by IS '登记人ID';
COMMENT ON COLUMN salon_agenda.create_time IS '登记时间';
CREATE INDEX IF NOT EXISTS idx_agenda_staff ON salon_agenda(tenant_id,staff_id,work_day,state);
CREATE INDEX IF NOT EXISTS idx_agenda_store ON salon_agenda(tenant_id,store_id,work_day);
CREATE TABLE IF NOT EXISTS salon_agenda_notice (
    id bigint PRIMARY KEY,
    tenant_id bigint NOT NULL,
    store_id bigint NOT NULL,
    agenda_id bigint NOT NULL,
    message varchar(500) NOT NULL,
    create_by bigint NOT NULL,
    create_time timestamp DEFAULT now(),
    notified_by bigint,
    notified_at timestamp
);
COMMENT ON TABLE salon_agenda_notice IS '预约调整与人工通知记录';
COMMENT ON COLUMN salon_agenda_notice.id IS '通知ID';
COMMENT ON COLUMN salon_agenda_notice.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_agenda_notice.store_id IS '门店ID';
COMMENT ON COLUMN salon_agenda_notice.agenda_id IS '预约ID';
COMMENT ON COLUMN salon_agenda_notice.message IS '调整信息';
COMMENT ON COLUMN salon_agenda_notice.create_by IS '操作人ID';
COMMENT ON COLUMN salon_agenda_notice.create_time IS '调整时间';
COMMENT ON COLUMN salon_agenda_notice.notified_by IS '通知人ID';
COMMENT ON COLUMN salon_agenda_notice.notified_at IS '实际通知时间';
CREATE INDEX IF NOT EXISTS idx_agenda_notice ON salon_agenda_notice(tenant_id,store_id,agenda_id) WHERE notified_at IS NULL;
INSERT INTO sys_menu(id,parent_id,name,type,path,component,tree_path,meta,perm,tenant_id,create_by,create_time,deleted)
SELECT v.*,1,0,CURRENT_TIMESTAMP,0 FROM (VALUES
 (280::bigint,20::bigint,'agenda',1,'agenda','biz/agenda/index','0,20','{"title":"排班与预约","icon":"calendar","rank":4,"showLink":true}',NULL),
 (281,280,'agendaList',4,NULL,NULL,'0,20,280','{"title":"查看日程"}','biz:agenda:list'),
 (282,280,'agendaShift',4,NULL,NULL,'0,20,280','{"title":"管理班次"}','biz:agenda:shift'),
 (283,280,'agendaBook',4,NULL,NULL,'0,20,280','{"title":"预约与通知"}','biz:agenda:book')
) v(id,parent_id,name,type,path,component,tree_path,meta,perm)
WHERE NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.id=v.id AND m.name=v.name AND m.deleted=0);
INSERT INTO sys_role_menu(role_id,menu_id,type)
SELECT r.id,m.id,1 FROM sys_role r CROSS JOIN sys_menu m
WHERE r.deleted=0 AND m.deleted=0 AND m.id IN (20,280,281,282,283)
 AND ((r.code='ROOT' AND r.tenant_id=1) OR r.code IN ('TENANT_ADMIN','STORE_MANAGER')
 OR (r.code='STORE_STAFF' AND m.id!=282))
ON CONFLICT (role_id,menu_id,type) DO NOTHING;
COMMIT;

-- 2026-12-18 抖音账单同步及更正。依赖抖音逐券核对增量，沿用到账核对权限。
BEGIN;

-- PostgreSQL 到账更正版本
ALTER TABLE salon_douyin_voucher ADD COLUMN IF NOT EXISTS settlement_version int NOT NULL DEFAULT 0;
COMMENT ON COLUMN salon_douyin_voucher.settlement_version IS '对账版本';
CREATE TABLE IF NOT EXISTS salon_dy_revision (
    id bigint PRIMARY KEY,
    tenant_id bigint NOT NULL,
    voucher_id bigint NOT NULL,
    before_json jsonb NOT NULL,
    after_json jsonb NOT NULL,
    reason varchar(200) NOT NULL,
    actor bigint NOT NULL,
    created_at timestamp DEFAULT now()
);
COMMENT ON TABLE salon_dy_revision IS '抖音账单更正记录';
COMMENT ON COLUMN salon_dy_revision.id IS '记录ID';
COMMENT ON COLUMN salon_dy_revision.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_dy_revision.voucher_id IS '核销ID';
COMMENT ON COLUMN salon_dy_revision.before_json IS '更正前账目信息';
COMMENT ON COLUMN salon_dy_revision.after_json IS '更正后账目信息';
COMMENT ON COLUMN salon_dy_revision.reason IS '更正原因';
COMMENT ON COLUMN salon_dy_revision.actor IS '操作人';
COMMENT ON COLUMN salon_dy_revision.created_at IS '操作时间';
CREATE TABLE IF NOT EXISTS salon_dy_sync (
    tenant_id bigint NOT NULL,
    store_id bigint NOT NULL,
    bill_date date NOT NULL,
    page_cursor varchar(100) NOT NULL,
    updated_at timestamp NOT NULL, PRIMARY KEY(tenant_id,store_id,bill_date)
);
COMMENT ON TABLE salon_dy_sync IS '抖音账单同步进度';
COMMENT ON COLUMN salon_dy_sync.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_dy_sync.store_id IS '门店ID';
COMMENT ON COLUMN salon_dy_sync.bill_date IS '核销日';
COMMENT ON COLUMN salon_dy_sync.page_cursor IS '下一页游标';
COMMENT ON COLUMN salon_dy_sync.updated_at IS '最后同步时间';
CREATE TABLE IF NOT EXISTS salon_dy_ledger (
    tenant_id bigint NOT NULL,
    store_id bigint NOT NULL,
    bill_date date NOT NULL,
    ledger_id varchar(150) NOT NULL,
    certificate_id varchar(100) NOT NULL,
    platform_order varchar(100) NOT NULL,
    paid numeric(12,2),
    status varchar(30),
    updated_at timestamp NOT NULL, PRIMARY KEY(tenant_id,store_id,bill_date,ledger_id)
);
COMMENT ON TABLE salon_dy_ledger IS '抖音预计分账原始明细（不含券码）';
COMMENT ON COLUMN salon_dy_ledger.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_dy_ledger.store_id IS '门店ID';
COMMENT ON COLUMN salon_dy_ledger.bill_date IS '核销日';
COMMENT ON COLUMN salon_dy_ledger.ledger_id IS '平台账单标识';
COMMENT ON COLUMN salon_dy_ledger.certificate_id IS '平台券标识';
COMMENT ON COLUMN salon_dy_ledger.platform_order IS '平台订单号';
COMMENT ON COLUMN salon_dy_ledger.paid IS '平台支付金额';
COMMENT ON COLUMN salon_dy_ledger.status IS '原始状态码';
COMMENT ON COLUMN salon_dy_ledger.updated_at IS '最后拉取时间';
COMMIT;

-- 2026-12-18 储值券。依赖团购核销与储值批次，保留服务券历史，新增会员与赠送快照。
BEGIN;

-- PostgreSQL 储值券
ALTER TABLE salon_douyin_voucher ADD COLUMN IF NOT EXISTS member_id bigint;
COMMENT ON COLUMN salon_douyin_voucher.member_id IS '储值券充值会员ID';
ALTER TABLE salon_douyin_voucher ADD COLUMN IF NOT EXISTS gift_amount numeric(12,2);
COMMENT ON COLUMN salon_douyin_voucher.gift_amount IS '储值券赠送额（元）';
COMMENT ON COLUMN salon_douyin_voucher.order_id IS '关联消费或充值订单ID';
COMMENT ON COLUMN salon_douyin_voucher.order_no IS '关联消费或充值订单号';
COMMENT ON COLUMN salon_recharge_order.gift_source IS '赠送来源（1活动 2等级 3无赠送 4团购约定）';
COMMENT ON COLUMN salon_recharge_order.pay_method IS '支付方式（1现金 2微信 3支付宝 4银行卡 8其他 9抖音团购）';
COMMIT;

-- 2026-12-18 工资与成本。前置为经营财务菜单210及提成台账，仅管理员默认授权。
BEGIN;
CREATE TABLE IF NOT EXISTS salon_month_cost (
    id bigint PRIMARY KEY,
    tenant_id bigint NOT NULL,
    store_id bigint NOT NULL,
    period varchar(7) NOT NULL,
    staff_id bigint,
    category varchar(20) NOT NULL,
    amount numeric(12,2) NOT NULL,
    guarantee numeric(12,2) NOT NULL,
    bonus numeric(12,2) NOT NULL,
    deduction numeric(12,2) NOT NULL,
    employer numeric(12,2) NOT NULL,
    evidence varchar(100) NOT NULL,
    create_by bigint NOT NULL,
    create_time timestamp DEFAULT now(),
    void_by bigint,
    void_at timestamp,
    paid_at timestamp,
    paid_by bigint,
    paid_commission numeric(12,2)
);
COMMENT ON TABLE salon_month_cost IS '门店月度工资与经营成本凭据';
COMMENT ON COLUMN salon_month_cost.id IS '记录ID';
COMMENT ON COLUMN salon_month_cost.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_month_cost.store_id IS '归属门店ID';
COMMENT ON COLUMN salon_month_cost.period IS '归属月份';
COMMENT ON COLUMN salon_month_cost.staff_id IS '工资归属员工ID';
COMMENT ON COLUMN salon_month_cost.category IS '成本类别';
COMMENT ON COLUMN salon_month_cost.amount IS '底薪或成本金额';
COMMENT ON COLUMN salon_month_cost.guarantee IS '保底金额';
COMMENT ON COLUMN salon_month_cost.bonus IS '补贴与奖金';
COMMENT ON COLUMN salon_month_cost.deduction IS '代扣金额';
COMMENT ON COLUMN salon_month_cost.employer IS '额外雇主成本';
COMMENT ON COLUMN salon_month_cost.evidence IS '凭据编号';
COMMENT ON COLUMN salon_month_cost.create_by IS '登记人ID';
COMMENT ON COLUMN salon_month_cost.create_time IS '登记时间';
COMMENT ON COLUMN salon_month_cost.void_by IS '作废人ID';
COMMENT ON COLUMN salon_month_cost.void_at IS '作废时间';
COMMENT ON COLUMN salon_month_cost.paid_at IS '发放登记时间';
COMMENT ON COLUMN salon_month_cost.paid_by IS '发放登记人ID';
COMMENT ON COLUMN salon_month_cost.paid_commission IS '发放时提成快照';

CREATE UNIQUE INDEX IF NOT EXISTS uk_month_salary ON salon_month_cost(tenant_id,store_id,period,staff_id) WHERE void_at IS NULL AND staff_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uk_month_evidence ON salon_month_cost(tenant_id,store_id,period,evidence) WHERE void_at IS NULL;
INSERT INTO sys_menu(id,parent_id,name,type,path,component,tree_path,meta,perm,tenant_id,create_by,create_time,deleted)
SELECT v.*,1,0,CURRENT_TIMESTAMP,0 FROM (VALUES
 (290::bigint,210::bigint,'monthCost',1,'month-cost','biz/month-cost/index','0,210','{"title":"工资与成本","icon":"wallet","rank":6,"showLink":true}',NULL),
 (291,290,'monthCostList',4,NULL,NULL,'0,210,290','{"title":"查看月度工资与成本"}','biz:cost:list'),
 (292,290,'monthCostManage',4,NULL,NULL,'0,210,290','{"title":"管理工资与成本"}','biz:cost:manage')
) v(id,parent_id,name,type,path,component,tree_path,meta,perm)
WHERE NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.id=v.id AND m.name=v.name AND m.deleted=0);
INSERT INTO sys_role_menu(role_id,menu_id,type)
SELECT r.id,m.id,1 FROM sys_role r CROSS JOIN sys_menu m WHERE r.deleted=0 AND m.deleted=0 AND m.id IN (210,290,291,292)
 AND ((r.code='ROOT' AND r.tenant_id=1) OR r.code='TENANT_ADMIN')
ON CONFLICT (role_id,menu_id,type) DO NOTHING;
COMMIT;

BEGIN;
-- 2026-12-18 散客轮牌。依赖排班与预约表，历史班次与指定预约保持原处理方式。
ALTER TABLE salon_agenda ADD COLUMN IF NOT EXISTS walk_in boolean NOT NULL DEFAULT false;
COMMENT ON COLUMN salon_agenda.walk_in IS '是否为现场散客接待';
COMMIT;

BEGIN;
-- 2026-12-18 散客接待取消原因。依赖 salon_agenda，历史记录不回填。
ALTER TABLE salon_agenda ADD COLUMN IF NOT EXISTS cancel_reason varchar(120);
COMMENT ON COLUMN salon_agenda.cancel_reason IS '日程取消原因';
COMMIT;

BEGIN;
-- 2026-12-21 月历排班。依赖 salon_agenda，新增整日休息和请假类型，保留原班次和预约，沿用管理班次权限。
ALTER TABLE salon_agenda DROP CONSTRAINT IF EXISTS salon_agenda_kind_check;
ALTER TABLE salon_agenda ADD CONSTRAINT salon_agenda_kind_check CHECK (kind IN ('SHIFT','BOOK','REST','LEAVE'));
COMMENT ON COLUMN salon_agenda.kind IS '日程类型 SHIFT 班次、BOOK 预约或接待、REST 休息、LEAVE 请假';
COMMIT;

-- 2026-12-21 拆分员工排班和预约接待。依赖日程菜单 280—283，继承原查看日程角色，保留管理班次权限。
BEGIN;
UPDATE sys_menu SET meta=jsonb_set(meta::jsonb,'{title}','"预约接待"')::text WHERE id=280 AND name='agenda';
INSERT INTO sys_menu(id,parent_id,name,type,path,component,tree_path,meta,perm,tenant_id,create_by,create_time,deleted)
SELECT v.*,1,0,CURRENT_TIMESTAMP,0 FROM (VALUES
 (284,20,'roster',1,'roster','biz/roster/index','0,20','{"title":"员工排班","icon":"calendar","rank":5,"showLink":true}',NULL),
 (285,284,'rosterList',4,NULL,NULL,'0,20,284','{"title":"查看班表"}','biz:roster:list')
) v(id,parent_id,name,type,path,component,tree_path,meta,perm)
ON CONFLICT (id) DO NOTHING;
UPDATE sys_menu SET parent_id=284,tree_path='0,20,284' WHERE perm='biz:agenda:shift' AND id=282;
INSERT INTO sys_role_menu(role_id,menu_id,type)
SELECT DISTINCT rm.role_id,m.id,1 FROM sys_role_menu rm CROSS JOIN sys_menu m
WHERE rm.menu_id IN (281,282) AND rm.type=1 AND m.id IN (284,285) AND m.deleted=0
ON CONFLICT (role_id,menu_id,type) DO NOTHING;
COMMIT;

-- 2026-12-21 单行阶梯提成。依赖 salon_commission_rule，已有规则保留原计算模式。
BEGIN;
ALTER TABLE salon_commission_rule ADD COLUMN IF NOT EXISTS tier_threshold numeric(12,2);
ALTER TABLE salon_commission_rule ADD COLUMN IF NOT EXISTS tier_rate numeric(12,6);
COMMENT ON COLUMN salon_commission_rule.mode IS '计算模式（PERCENT/FIXED/TIERED）';
COMMENT ON COLUMN salon_commission_rule.tier_threshold IS '单行或单笔提成分档门槛';
COMMENT ON COLUMN salon_commission_rule.tier_rate IS '超过门槛部分的提成比例';
COMMIT;

-- 2026-12-21 门店月度关账、重述及差额凭据。依赖工资与成本、菜单290，已有工资不回填，重新登录获取复核权限。
BEGIN;
ALTER TABLE salon_month_cost ADD COLUMN IF NOT EXISTS settlement_ids text;
COMMENT ON COLUMN salon_month_cost.settlement_ids IS '发放时关联的提成结算单号，逗号分隔';

CREATE TABLE IF NOT EXISTS salon_month_close (
    id bigint PRIMARY KEY,
    tenant_id bigint NOT NULL,
    store_id bigint NOT NULL,
    period varchar(7) NOT NULL,
    revision integer NOT NULL,
    status varchar(12) NOT NULL CHECK (status IN ('PENDING','APPROVED','RETURNED')),
    snapshot text NOT NULL,
    reason varchar(255) NOT NULL,
    create_by bigint NOT NULL,
    create_time timestamp NOT NULL DEFAULT now(),
    reply varchar(255),
    review_by bigint,
    review_time timestamp,
    UNIQUE(tenant_id,store_id,period,revision)
);
COMMENT ON TABLE salon_month_close IS '门店月度财务关账及重述版本';
COMMENT ON COLUMN salon_month_close.id IS '记录ID';
COMMENT ON COLUMN salon_month_close.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_month_close.store_id IS '门店ID';
COMMENT ON COLUMN salon_month_close.period IS '归属月份';
COMMENT ON COLUMN salon_month_close.revision IS '送审版本号';
COMMENT ON COLUMN salon_month_close.status IS '送审状态';
COMMENT ON COLUMN salon_month_close.snapshot IS '送审时完整月报快照';
COMMENT ON COLUMN salon_month_close.reason IS '申请说明';
COMMENT ON COLUMN salon_month_close.create_by IS '申请人ID';
COMMENT ON COLUMN salon_month_close.create_time IS '申请时间';
COMMENT ON COLUMN salon_month_close.reply IS '复核意见';
COMMENT ON COLUMN salon_month_close.review_by IS '复核人ID';
COMMENT ON COLUMN salon_month_close.review_time IS '复核时间';

CREATE UNIQUE INDEX IF NOT EXISTS uk_month_review ON salon_month_close(tenant_id,store_id,period) WHERE status='PENDING';

CREATE TABLE IF NOT EXISTS salon_month_adjustment (
    id bigint PRIMARY KEY,
    tenant_id bigint NOT NULL,
    store_id bigint NOT NULL,
    period varchar(7) NOT NULL,
    cost_id bigint,
    kind varchar(12) NOT NULL CHECK (kind IN ('SALARY','COMMISSION','EXPENSE')),
    amount numeric(14,2) NOT NULL,
    commission numeric(14,2),
    settlement_ids text,
    evidence varchar(100) NOT NULL,
    reason varchar(255) NOT NULL,
    create_by bigint NOT NULL,
    create_time timestamp NOT NULL DEFAULT now(),
    UNIQUE(tenant_id,store_id,period,evidence)
);
COMMENT ON TABLE salon_month_adjustment IS '月度工资差额和关账后费用调整凭据';
COMMENT ON COLUMN salon_month_adjustment.id IS '记录ID';
COMMENT ON COLUMN salon_month_adjustment.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_month_adjustment.store_id IS '门店ID';
COMMENT ON COLUMN salon_month_adjustment.period IS '归属月份';
COMMENT ON COLUMN salon_month_adjustment.cost_id IS '原工资单ID，费用调整为空';
COMMENT ON COLUMN salon_month_adjustment.kind IS '工资补扣、提成差额或费用更正';
COMMENT ON COLUMN salon_month_adjustment.amount IS '本次有符号调整金额';
COMMENT ON COLUMN salon_month_adjustment.commission IS '本次核定提成总额';
COMMENT ON COLUMN salon_month_adjustment.settlement_ids IS '本次提成结算单号，逗号分隔';
COMMENT ON COLUMN salon_month_adjustment.evidence IS '调整凭据编号';
COMMENT ON COLUMN salon_month_adjustment.reason IS '申请说明';
COMMENT ON COLUMN salon_month_adjustment.create_by IS '申请人ID';
COMMENT ON COLUMN salon_month_adjustment.create_time IS '申请时间';

INSERT INTO sys_menu(id,parent_id,name,type,tree_path,meta,perm,tenant_id,create_by,create_time,deleted)
SELECT 293,290,'monthCostReview',4,'0,210,290','{"title":"复核月度关账"}','biz:cost:review',1,0,CURRENT_TIMESTAMP,0
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id=293 AND perm='biz:cost:review' AND deleted=0);
INSERT INTO sys_role_menu(role_id,menu_id,type)
SELECT r.id,293,1 FROM sys_role r WHERE r.deleted=0 AND ((r.code='ROOT' AND r.tenant_id=1) OR r.code='TENANT_ADMIN')
ON CONFLICT (role_id,menu_id,type) DO NOTHING;
COMMIT;

-- 2026-12-21 员工工资异议与答复。依赖月度工资表及本人业绩权限，按已发工资单记录。
BEGIN;
CREATE TABLE IF NOT EXISTS salon_salary_issue (
    id bigint PRIMARY KEY,
    tenant_id bigint NOT NULL,
    store_id bigint NOT NULL,
    period varchar(7) NOT NULL,
    cost_id bigint NOT NULL,
    reason varchar(255) NOT NULL,
    create_by bigint NOT NULL,
    create_time timestamp NOT NULL DEFAULT now(),
    reply varchar(255),
    review_by bigint,
    review_time timestamp
);
COMMENT ON TABLE salon_salary_issue IS '员工工资异议及复核意见';
COMMENT ON COLUMN salon_salary_issue.id IS '记录ID';
COMMENT ON COLUMN salon_salary_issue.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_salary_issue.store_id IS '门店ID';
COMMENT ON COLUMN salon_salary_issue.period IS '归属月份';
COMMENT ON COLUMN salon_salary_issue.cost_id IS '原工资单ID';
COMMENT ON COLUMN salon_salary_issue.reason IS '申请说明';
COMMENT ON COLUMN salon_salary_issue.create_by IS '申请人ID';
COMMENT ON COLUMN salon_salary_issue.create_time IS '申请时间';
COMMENT ON COLUMN salon_salary_issue.reply IS '复核意见';
COMMENT ON COLUMN salon_salary_issue.review_by IS '复核人ID';
COMMENT ON COLUMN salon_salary_issue.review_time IS '复核时间';

CREATE UNIQUE INDEX IF NOT EXISTS uk_salary_issue_open ON salon_salary_issue(tenant_id,cost_id) WHERE review_time IS NULL;
CREATE INDEX IF NOT EXISTS idx_salary_issue_month ON salon_salary_issue(tenant_id,store_id,period);
COMMIT;

-- 2026-12-21 员工薪酬档与实核工时。依赖 salon_month_cost，手工工资保留，历史记录无需回填。
BEGIN;
CREATE TABLE IF NOT EXISTS salon_salary_profile (
    id bigint PRIMARY KEY,
    tenant_id bigint NOT NULL,
    store_id bigint NOT NULL,
    staff_id bigint NOT NULL,
    effective_month varchar(7) NOT NULL,
    mode varchar(10) NOT NULL CHECK (mode IN ('MONTHLY','HOURLY')),
    rate numeric(11,2) NOT NULL CHECK (rate >= 0),
    guarantee numeric(11,2) NOT NULL CHECK (guarantee >= 0),
    reason varchar(180) NOT NULL,
    create_by bigint NOT NULL,
    create_time timestamp NOT NULL DEFAULT now(),
    void_by bigint,
    void_at timestamp
);
COMMENT ON TABLE salon_salary_profile IS '门店员工薪酬档版本';
COMMENT ON COLUMN salon_salary_profile.id IS '薪酬档ID';
COMMENT ON COLUMN salon_salary_profile.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_salary_profile.store_id IS '计薪门店ID';
COMMENT ON COLUMN salon_salary_profile.staff_id IS '员工ID';
COMMENT ON COLUMN salon_salary_profile.effective_month IS '生效月份';
COMMENT ON COLUMN salon_salary_profile.mode IS '计薪方式，MONTHLY月薪、HOURLY时薪';
COMMENT ON COLUMN salon_salary_profile.rate IS '月度底薪或每小时工资';
COMMENT ON COLUMN salon_salary_profile.guarantee IS '月度保底金额';
COMMENT ON COLUMN salon_salary_profile.reason IS '定薪依据';
COMMENT ON COLUMN salon_salary_profile.create_by IS '登记人ID';
COMMENT ON COLUMN salon_salary_profile.create_time IS '登记时间';
COMMENT ON COLUMN salon_salary_profile.void_by IS '停用人ID';
COMMENT ON COLUMN salon_salary_profile.void_at IS '停用时间';
CREATE UNIQUE INDEX IF NOT EXISTS uk_salary_profile_month ON salon_salary_profile(tenant_id,store_id,staff_id,effective_month) WHERE void_at IS NULL;
ALTER TABLE salon_month_cost ADD COLUMN IF NOT EXISTS profile_id bigint;
ALTER TABLE salon_month_cost ADD COLUMN IF NOT EXISTS work_hours numeric(5,2);
COMMENT ON COLUMN salon_month_cost.profile_id IS '计薪时使用的薪酬档ID';
COMMENT ON COLUMN salon_month_cost.work_hours IS '核实计薪工时';
COMMIT;

-- 2026-12-21 跨店工资与费用分摊。依赖 salon_month_cost，新增同组标识及权重，存量单店凭据留空。
BEGIN;
ALTER TABLE salon_month_cost ADD COLUMN IF NOT EXISTS allocation_id bigint;
ALTER TABLE salon_month_cost ADD COLUMN IF NOT EXISTS allocation_weight integer;
COMMENT ON COLUMN salon_month_cost.allocation_id IS '跨店分摊组ID';
COMMENT ON COLUMN salon_month_cost.allocation_weight IS '门店分摊权重';
CREATE UNIQUE INDEX IF NOT EXISTS uk_month_allocation_store ON salon_month_cost(tenant_id,allocation_id,store_id) WHERE allocation_id IS NOT NULL;
COMMIT;
