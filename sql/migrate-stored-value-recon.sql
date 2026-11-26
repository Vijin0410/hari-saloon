-- 支付对账、验签后Inbox与持久化确认任务（PostgreSQL；开发新模型）
-- 储值批次表由 migrate-balance-batches.sql 单独维护。
-- 应用顺序：schema.sql + data.sql、migrate-p8-p9-finance.sql、migrate-activity-versioning.sql、migrate-balance-batches.sql、migrate-p7-commission.sql 后执行；支付/退款基础表必须已存在。

ALTER TABLE salon_pay_record ADD COLUMN IF NOT EXISTS recon_status varchar(16) NOT NULL DEFAULT 'PENDING';
ALTER TABLE salon_pay_record ADD COLUMN IF NOT EXISTS merchant_account_id varchar(128);
ALTER TABLE salon_pay_record ADD COLUMN IF NOT EXISTS statement_batch_id bigint;
ALTER TABLE salon_pay_record ADD COLUMN IF NOT EXISTS recon_time timestamp;
ALTER TABLE salon_pay_record ADD COLUMN IF NOT EXISTS merchant_gross_amount numeric(12,2);
ALTER TABLE salon_pay_record ADD COLUMN IF NOT EXISTS fee_status varchar(24) NOT NULL DEFAULT 'PENDING';
ALTER TABLE salon_pay_record ADD COLUMN IF NOT EXISTS fee_confirmed_at timestamp;
ALTER TABLE salon_refund_payment ADD COLUMN IF NOT EXISTS returned_fee_amount numeric(12,2);
ALTER TABLE salon_refund_payment ADD COLUMN IF NOT EXISTS fee_status varchar(16) NOT NULL DEFAULT 'PENDING';
ALTER TABLE salon_refund_payment ADD COLUMN IF NOT EXISTS fee_source varchar(16);
ALTER TABLE salon_refund_payment ADD COLUMN IF NOT EXISTS fee_confirmed_at timestamp;
ALTER TABLE salon_refund_payment ADD COLUMN IF NOT EXISTS fee_evidence_reference varchar(500);
ALTER TABLE salon_refund_payment ADD COLUMN IF NOT EXISTS channel_success_time timestamp;
ALTER TABLE salon_refund_payment ALTER COLUMN fee_returned DROP DEFAULT;
COMMENT ON COLUMN salon_pay_record.merchant_gross_amount IS '商家费前交易所得（与顾客实付分开）';
COMMENT ON COLUMN salon_pay_record.fee_status IS '费用状态（PENDING/CONFIRMED/MANUAL_CONFIRMED/ADJUSTED）';
COMMENT ON COLUMN salon_pay_record.fee_confirmed_at IS '最近费用确认时间';
COMMENT ON COLUMN salon_refund_payment.returned_fee_amount IS '实际返还给商家的退款手续费金额，未知为NULL';
COMMENT ON COLUMN salon_refund_payment.fee_status IS '退款手续费状态（PENDING/CONFIRMED/ADJUSTED）';
COMMENT ON COLUMN salon_refund_payment.fee_source IS '退款手续费确认来源（callback/bill/manual）';
COMMENT ON COLUMN salon_refund_payment.fee_confirmed_at IS '退款手续费最近确认时间';
COMMENT ON COLUMN salon_refund_payment.fee_evidence_reference IS '退款手续费确认凭证引用';
COMMENT ON COLUMN salon_refund_payment.channel_success_time IS '渠道退款首次确认成功时间，独立于本地整单权益确认';
COMMENT ON COLUMN salon_refund_payment.fee_returned IS '手续费是否返还（0=否 1=是 NULL=未知）';
COMMENT ON COLUMN salon_pay_record.recon_status IS '对账状态（PENDING/RECONCILED/EXCEPTION/ADJUSTED）';
COMMENT ON COLUMN salon_pay_record.merchant_account_id IS '渠道商户号/平台商户账号';
COMMENT ON COLUMN salon_pay_record.statement_batch_id IS '匹配的对账批次ID';
COMMENT ON COLUMN salon_pay_record.recon_time IS '最近对账时间';
CREATE UNIQUE INDEX IF NOT EXISTS uk_pay_record_channel_trade ON salon_pay_record (tenant_id, channel, transaction_id)
    WHERE deleted = 0 AND transaction_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_pay_record_recon ON salon_pay_record (tenant_id, channel, recon_status, paid_at)
    WHERE deleted = 0;

CREATE TABLE IF NOT EXISTS salon_recon_statement_batch (
    id bigint PRIMARY KEY,
    tenant_id bigint NOT NULL,
    store_id bigint NOT NULL,
    statement_no varchar(128) NOT NULL,
    content_hash varchar(64) NOT NULL,
    channel varchar(32) NOT NULL,
    merchant_account_id varchar(128) NOT NULL,
    statement_date date NOT NULL,
    status varchar(16) NOT NULL DEFAULT 'PENDING',
    source_file varchar(500),
    total_count int NOT NULL DEFAULT 0,
    total_amount numeric(12,2) NOT NULL DEFAULT 0,
    matched_count int NOT NULL DEFAULT 0,
    exception_count int NOT NULL DEFAULT 0,
    platform_settle_amount numeric(12,2),
    bank_settle_amount numeric(12,2),
    error_message varchar(1000),
    create_by bigint,
    create_time timestamp,
    update_by bigint,
    update_time timestamp,
    deleted int NOT NULL DEFAULT 0,
    CONSTRAINT uk_recon_statement_batch UNIQUE (tenant_id, channel, merchant_account_id, statement_date, store_id)
);
COMMENT ON TABLE salon_recon_statement_batch IS '平台支付/结算对账批次';
COMMENT ON COLUMN salon_recon_statement_batch.id IS '对账批次ID';
COMMENT ON COLUMN salon_recon_statement_batch.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_recon_statement_batch.store_id IS '账单归属门店ID（跨店账单按门店分区导入）';
COMMENT ON COLUMN salon_recon_statement_batch.statement_no IS '平台账单批次号';
COMMENT ON COLUMN salon_recon_statement_batch.content_hash IS '规范化账单内容SHA256';
COMMENT ON COLUMN salon_recon_statement_batch.channel IS '支付渠道';
COMMENT ON COLUMN salon_recon_statement_batch.merchant_account_id IS '渠道商户号';
COMMENT ON COLUMN salon_recon_statement_batch.statement_date IS '账单日期';
COMMENT ON COLUMN salon_recon_statement_batch.status IS '批次状态（PENDING/IMPORTED/MATCHED/EXCEPTION）';
COMMENT ON COLUMN salon_recon_statement_batch.source_file IS '原始账单存储引用';
COMMENT ON COLUMN salon_recon_statement_batch.total_count IS '账单总笔数';
COMMENT ON COLUMN salon_recon_statement_batch.total_amount IS '账单总金额';
COMMENT ON COLUMN salon_recon_statement_batch.matched_count IS '已匹配笔数';
COMMENT ON COLUMN salon_recon_statement_batch.exception_count IS '差异笔数';
COMMENT ON COLUMN salon_recon_statement_batch.platform_settle_amount IS '平台结算到账金额';
COMMENT ON COLUMN salon_recon_statement_batch.bank_settle_amount IS '银行到账金额';
COMMENT ON COLUMN salon_recon_statement_batch.error_message IS '处理错误';
COMMENT ON COLUMN salon_recon_statement_batch.create_by IS '创建人ID';
COMMENT ON COLUMN salon_recon_statement_batch.create_time IS '创建时间';
COMMENT ON COLUMN salon_recon_statement_batch.update_by IS '更新人ID';
COMMENT ON COLUMN salon_recon_statement_batch.update_time IS '更新时间';
COMMENT ON COLUMN salon_recon_statement_batch.deleted IS '逻辑删除标记';

CREATE TABLE IF NOT EXISTS salon_recon_statement_line (
    id bigint PRIMARY KEY,
    tenant_id bigint NOT NULL,
    batch_id bigint NOT NULL,
    channel varchar(32) NOT NULL,
    merchant_account_id varchar(128) NOT NULL,
    transaction_id varchar(128),
    out_trade_no varchar(64),
    trade_type varchar(24),
    trade_status varchar(24),
    amount numeric(12,2),
    payer_amount numeric(12,2),
    fee_amount numeric(12,2),
    merchant_gross_amount numeric(12,2),
    merchant_amount numeric(12,2),
    settle_date date,
    raw_line text,
    match_status varchar(16) NOT NULL DEFAULT 'UNMATCHED',
    pay_record_id bigint,
    difference_reason varchar(500),
    create_by bigint,
    create_time timestamp,
    update_by bigint,
    update_time timestamp,
    deleted int NOT NULL DEFAULT 0
);
COMMENT ON TABLE salon_recon_statement_line IS '平台账单明细及本地支付流水匹配结果';
COMMENT ON COLUMN salon_recon_statement_line.id IS '账单明细ID';
COMMENT ON COLUMN salon_recon_statement_line.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_recon_statement_line.batch_id IS '对账批次ID';
COMMENT ON COLUMN salon_recon_statement_line.channel IS '支付渠道';
COMMENT ON COLUMN salon_recon_statement_line.merchant_account_id IS '渠道商户号';
COMMENT ON COLUMN salon_recon_statement_line.transaction_id IS '渠道交易号';
COMMENT ON COLUMN salon_recon_statement_line.out_trade_no IS '商户订单号';
COMMENT ON COLUMN salon_recon_statement_line.trade_type IS '交易类型';
COMMENT ON COLUMN salon_recon_statement_line.trade_status IS '渠道交易状态';
COMMENT ON COLUMN salon_recon_statement_line.amount IS '账单订单金额';
COMMENT ON COLUMN salon_recon_statement_line.payer_amount IS '账单用户实付';
COMMENT ON COLUMN salon_recon_statement_line.fee_amount IS '账单手续费';
COMMENT ON COLUMN salon_recon_statement_line.merchant_gross_amount IS '商家费前交易所得';
COMMENT ON COLUMN salon_recon_statement_line.merchant_amount IS '账单商家实收';
COMMENT ON COLUMN salon_recon_statement_line.settle_date IS '账单结算日期';
COMMENT ON COLUMN salon_recon_statement_line.raw_line IS '原始账单行';
COMMENT ON COLUMN salon_recon_statement_line.match_status IS '匹配状态（UNMATCHED/MATCHED/EXCEPTION）';
COMMENT ON COLUMN salon_recon_statement_line.pay_record_id IS '匹配本地支付流水ID';
COMMENT ON COLUMN salon_recon_statement_line.difference_reason IS '差异说明';
COMMENT ON COLUMN salon_recon_statement_line.create_time IS '创建时间';
COMMENT ON COLUMN salon_recon_statement_line.create_by IS '创建人ID';
COMMENT ON COLUMN salon_recon_statement_line.update_by IS '更新人ID';
COMMENT ON COLUMN salon_recon_statement_line.update_time IS '更新时间';
COMMENT ON COLUMN salon_recon_statement_line.deleted IS '逻辑删除标记';
CREATE UNIQUE INDEX IF NOT EXISTS uk_recon_line_trade ON salon_recon_statement_line
    (tenant_id, batch_id, transaction_id) WHERE deleted = 0;

CREATE TABLE IF NOT EXISTS salon_recon_adjustment (
    id bigint PRIMARY KEY,
    tenant_id bigint NOT NULL,
    store_id bigint NOT NULL,
    pay_record_id bigint,
    refund_payment_id bigint,
    batch_id bigint,
    statement_line_id bigint,
    source varchar(16),
    evidence_reference varchar(500),
    adjustment_type varchar(32) NOT NULL,
    before_fee_amount numeric(12,2),
    after_fee_amount numeric(12,2),
    before_merchant_amount numeric(12,2),
    after_merchant_amount numeric(12,2),
    before_returned_fee_amount numeric(12,2),
    after_returned_fee_amount numeric(12,2),
    reason varchar(500) NOT NULL,
    create_by bigint,
    create_time timestamp,
    update_by bigint,
    update_time timestamp,
    deleted int NOT NULL DEFAULT 0
);
COMMENT ON TABLE salon_recon_adjustment IS '支付费用/净值回填及对账差异调整审计';
COMMENT ON COLUMN salon_recon_adjustment.id IS '调整ID';
COMMENT ON COLUMN salon_recon_adjustment.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_recon_adjustment.store_id IS '归属门店ID';
COMMENT ON COLUMN salon_recon_adjustment.statement_line_id IS '关联账单明细ID';
COMMENT ON COLUMN salon_recon_adjustment.source IS '确认来源（bill/manual）';
COMMENT ON COLUMN salon_recon_adjustment.evidence_reference IS '原始凭证或私有对象存储引用';
COMMENT ON COLUMN salon_recon_adjustment.pay_record_id IS '支付流水ID';
COMMENT ON COLUMN salon_recon_adjustment.refund_payment_id IS '退款分摊明细ID';
COMMENT ON COLUMN salon_recon_adjustment.batch_id IS '对账批次ID';
COMMENT ON COLUMN salon_recon_adjustment.adjustment_type IS '调整类型（FEE/SETTLEMENT/MANUAL）';
COMMENT ON COLUMN salon_recon_adjustment.before_fee_amount IS '调整前手续费';
COMMENT ON COLUMN salon_recon_adjustment.after_fee_amount IS '调整后手续费';
COMMENT ON COLUMN salon_recon_adjustment.before_merchant_amount IS '调整前商家实收';
COMMENT ON COLUMN salon_recon_adjustment.after_merchant_amount IS '调整后商家实收';
COMMENT ON COLUMN salon_recon_adjustment.before_returned_fee_amount IS '调整前退款手续费返还金额';
COMMENT ON COLUMN salon_recon_adjustment.after_returned_fee_amount IS '调整后退款手续费返还金额';
COMMENT ON COLUMN salon_recon_adjustment.reason IS '调整原因';
COMMENT ON COLUMN salon_recon_adjustment.create_by IS '操作者ID';
COMMENT ON COLUMN salon_recon_adjustment.create_time IS '操作时间';
COMMENT ON COLUMN salon_recon_adjustment.update_by IS '更新人ID';
COMMENT ON COLUMN salon_recon_adjustment.update_time IS '更新时间';
COMMENT ON COLUMN salon_recon_adjustment.deleted IS '逻辑删除标记';

CREATE TABLE IF NOT EXISTS salon_pay_inbox (
    id bigint PRIMARY KEY, tenant_id bigint NOT NULL, pay_record_id bigint NOT NULL,
    channel varchar(32) NOT NULL, merchant_account_id varchar(128), transaction_id varchar(128) NOT NULL,
    event_key varchar(64) NOT NULL, verify_status varchar(16) NOT NULL,
    raw_payload text, confirmation_json text NOT NULL, status varchar(16) NOT NULL DEFAULT 'PENDING',
    create_by bigint, create_time timestamp, update_by bigint, update_time timestamp, deleted int NOT NULL DEFAULT 0
);
COMMENT ON TABLE salon_pay_inbox IS '验签后支付通知及主动查单持久化收件箱';
COMMENT ON COLUMN salon_pay_inbox.id IS '收件箱ID';
COMMENT ON COLUMN salon_pay_inbox.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_pay_inbox.pay_record_id IS '本地支付流水ID';
COMMENT ON COLUMN salon_pay_inbox.channel IS '支付渠道';
COMMENT ON COLUMN salon_pay_inbox.merchant_account_id IS '渠道商户号';
COMMENT ON COLUMN salon_pay_inbox.transaction_id IS '渠道交易号';
COMMENT ON COLUMN salon_pay_inbox.event_key IS '渠道交易幂等事件SHA256';
COMMENT ON COLUMN salon_pay_inbox.verify_status IS '验签结果（VERIFIED）';
COMMENT ON COLUMN salon_pay_inbox.raw_payload IS '原始回调或查单报文';
COMMENT ON COLUMN salon_pay_inbox.confirmation_json IS '标准化确认参数JSON';
COMMENT ON COLUMN salon_pay_inbox.status IS '处理状态（PENDING/DONE/FAILED）';
COMMENT ON COLUMN salon_pay_inbox.create_by IS '创建人ID';
COMMENT ON COLUMN salon_pay_inbox.create_time IS '创建时间';
COMMENT ON COLUMN salon_pay_inbox.update_by IS '更新人ID';
COMMENT ON COLUMN salon_pay_inbox.update_time IS '更新时间';
COMMENT ON COLUMN salon_pay_inbox.deleted IS '逻辑删除标记';
CREATE UNIQUE INDEX IF NOT EXISTS uk_pay_inbox_event ON salon_pay_inbox(tenant_id,event_key) WHERE deleted=0;

CREATE TABLE IF NOT EXISTS salon_pay_task (
    id bigint PRIMARY KEY, tenant_id bigint NOT NULL, inbox_id bigint NOT NULL, pay_record_id bigint NOT NULL,
    task_type varchar(32) NOT NULL, status varchar(16) NOT NULL DEFAULT 'PENDING', retry_count int NOT NULL DEFAULT 0,
    next_retry_time timestamp, last_error varchar(1000),
    create_by bigint, create_time timestamp, update_by bigint, update_time timestamp, deleted int NOT NULL DEFAULT 0
);
COMMENT ON TABLE salon_pay_task IS '支付确认持久化补偿任务';
COMMENT ON COLUMN salon_pay_task.id IS '任务ID';
COMMENT ON COLUMN salon_pay_task.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_pay_task.inbox_id IS '支付收件箱ID';
COMMENT ON COLUMN salon_pay_task.pay_record_id IS '支付流水ID';
COMMENT ON COLUMN salon_pay_task.task_type IS '任务类型（PAYMENT_CONFIRM）';
COMMENT ON COLUMN salon_pay_task.status IS '任务状态（PENDING/DONE/FAILED）';
COMMENT ON COLUMN salon_pay_task.retry_count IS '失败重试次数';
COMMENT ON COLUMN salon_pay_task.next_retry_time IS '下次允许重试时间';
COMMENT ON COLUMN salon_pay_task.last_error IS '最近失败摘要';
COMMENT ON COLUMN salon_pay_task.create_by IS '创建人ID';
COMMENT ON COLUMN salon_pay_task.create_time IS '创建时间';
COMMENT ON COLUMN salon_pay_task.update_by IS '更新人ID';
COMMENT ON COLUMN salon_pay_task.update_time IS '更新时间';
COMMENT ON COLUMN salon_pay_task.deleted IS '逻辑删除标记';
CREATE UNIQUE INDEX IF NOT EXISTS uk_pay_task_inbox ON salon_pay_task(tenant_id,inbox_id,task_type) WHERE deleted=0;
CREATE INDEX IF NOT EXISTS idx_pay_task_retry ON salon_pay_task(tenant_id,status,next_retry_time) WHERE deleted=0;

-- 支付对账按钮权限：按 perm 幂等，兼容已有环境中菜单ID已被占用或由管理端创建的情况。
INSERT INTO sys_menu(id,parent_id,name,type,path,component,tree_path,meta,perm,tenant_id,create_by,create_time,deleted)
SELECT v.id,v.parent_id,v.name,v.type,v.path,v.component,v.tree_path,v.meta,v.perm,1,0,CURRENT_TIMESTAMP,0
FROM (VALUES
 (251::int8,211::int8,'reconcileView',4,NULL,NULL,'0,210,211','{"title":"查看支付对账"}','biz:pay:reconcile:view'),
 (252::int8,211::int8,'reconcileImport',4,NULL,NULL,'0,210,211','{"title":"导入支付账单"}','biz:pay:reconcile:import'),
 (253::int8,211::int8,'reconcileConfirm',4,NULL,NULL,'0,210,211','{"title":"确认支付费用"}','biz:pay:reconcile:confirm')
) v(id,parent_id,name,type,path,component,tree_path,meta,perm)
WHERE NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.id=v.id OR (v.perm IS NOT NULL AND m.perm=v.perm));
INSERT INTO sys_role_menu(role_id,menu_id,type)
SELECT r.id,m.id,1 FROM sys_role r CROSS JOIN sys_menu m
WHERE r.deleted=0 AND r.code IN ('ROOT','TENANT_ADMIN','STORE_MANAGER')
  AND m.perm IN ('biz:pay:reconcile:view','biz:pay:reconcile:import','biz:pay:reconcile:confirm')
  AND NOT EXISTS (SELECT 1 FROM sys_role_menu x WHERE x.role_id=r.id AND x.menu_id=m.id AND x.type=1);
