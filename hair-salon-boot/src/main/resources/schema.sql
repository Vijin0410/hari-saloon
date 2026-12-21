-- PostgreSQL 全量结构：新部署执行本文件后执行 init_data.sql，无需补跑历史迁移。
-- 后续新增/修改表结构必须同步汇总本文件（包括 ALTER、索引、约束及注释）。
-- PostgreSQL：系统管理表（含多租户 tenant_id）
-- tenant_id：NOT NULL，无库级 DEFAULT，避免遗漏赋值时静默落到 1
-- 写入由应用 MetaObjectHandler / 业务显式赋值；种子数据在 data.sql 里写死 tenant_id=1
-- sys_tenant 为租户主数据，本身不做行级租户过滤

CREATE TABLE IF NOT EXISTS sys_tenant (
    id            int8         NOT NULL PRIMARY KEY,
    name          varchar(64)  NOT NULL,
    code          varchar(64)  NOT NULL,
    status        int4         DEFAULT 1,
    contact       varchar(64),
    phone         varchar(20),
    expire_time   timestamp,
    remark        varchar(255),
    create_by     int8,
    create_time   timestamp,
    update_by     int8,
    update_time   timestamp,
    deleted       int4         DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_tenant_code ON sys_tenant (code);
COMMENT ON TABLE sys_tenant IS '租户主数据';
COMMENT ON COLUMN sys_tenant.id IS '租户ID';
COMMENT ON COLUMN sys_tenant.name IS '租户名称';
COMMENT ON COLUMN sys_tenant.code IS '租户编码（全局唯一）';
COMMENT ON COLUMN sys_tenant.status IS '状态（1=启用 0=禁用）';
COMMENT ON COLUMN sys_tenant.contact IS '联系人';
COMMENT ON COLUMN sys_tenant.phone IS '联系电话';
COMMENT ON COLUMN sys_tenant.expire_time IS '到期时间';
COMMENT ON COLUMN sys_tenant.remark IS '备注';
COMMENT ON COLUMN sys_tenant.create_by IS '创建人ID（0=系统）';
COMMENT ON COLUMN sys_tenant.create_time IS '创建时间';
COMMENT ON COLUMN sys_tenant.update_by IS '更新人ID';
COMMENT ON COLUMN sys_tenant.update_time IS '更新时间';
COMMENT ON COLUMN sys_tenant.deleted IS '逻辑删除（0=未删除 1=已删除）';

CREATE TABLE IF NOT EXISTS sys_user (
    id            int8         NOT NULL PRIMARY KEY,
    username      varchar(64)  NOT NULL,
    password      varchar(128) NOT NULL,
    nickname      varchar(64),
    gender        int4,
    avatar        varchar(255),
    phone         varchar(20),
    email         varchar(128),
    status        int4         DEFAULT 1,
    dept_id       int8,
    -- 最近一次用户自行改密时间；NULL=从未改过（首次须重置）；超期见 wj.salon.password-expire-days
    last_password_change_time timestamp,
    tenant_id     int8         NOT NULL,
    create_by     int8,
    create_time   timestamp,
    update_by     int8,
    update_time   timestamp,
    deleted       int4         DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_user_username_tenant ON sys_user (tenant_id, username);
COMMENT ON TABLE sys_user IS '系统用户';
COMMENT ON COLUMN sys_user.id IS '用户ID';
COMMENT ON COLUMN sys_user.username IS '登录账号';
COMMENT ON COLUMN sys_user.password IS '登录密码（加密存储）';
COMMENT ON COLUMN sys_user.nickname IS '昵称';
COMMENT ON COLUMN sys_user.gender IS '性别（1=男 2=女）';
COMMENT ON COLUMN sys_user.avatar IS '头像URL';
COMMENT ON COLUMN sys_user.phone IS '手机号';
COMMENT ON COLUMN sys_user.email IS '邮箱';
COMMENT ON COLUMN sys_user.status IS '状态（1=启用 0=禁用）';
COMMENT ON COLUMN sys_user.dept_id IS '所属部门ID';
COMMENT ON COLUMN sys_user.last_password_change_time IS '最近一次改密时间；NULL=从未改过（首次/重置后须重置），超期见 wj.salon.password-expire-days';
COMMENT ON COLUMN sys_user.tenant_id IS '租户ID';
COMMENT ON COLUMN sys_user.create_by IS '创建人ID（0=系统）';
COMMENT ON COLUMN sys_user.create_time IS '创建时间';
COMMENT ON COLUMN sys_user.update_by IS '更新人ID';
COMMENT ON COLUMN sys_user.update_time IS '更新时间';
COMMENT ON COLUMN sys_user.deleted IS '逻辑删除（0=未删除 1=已删除）';

CREATE TABLE IF NOT EXISTS sys_dept (
    id            int8         NOT NULL PRIMARY KEY,
    name          varchar(64)  NOT NULL,
    parent_id     int8         DEFAULT 0,
    tree_path     varchar(255),
    sort          int4         DEFAULT 0,
    status        int4         DEFAULT 1,
    leader_id     int8,
    tenant_id     int8         NOT NULL,
    create_by     int8,
    create_time   timestamp,
    update_by     int8,
    update_time   timestamp,
    deleted       int4         DEFAULT 0
);
COMMENT ON TABLE sys_dept IS '部门';
COMMENT ON COLUMN sys_dept.id IS '部门ID';
COMMENT ON COLUMN sys_dept.name IS '部门名称';
COMMENT ON COLUMN sys_dept.parent_id IS '父级部门ID（0=顶级）';
COMMENT ON COLUMN sys_dept.tree_path IS '层级路径（逗号分隔，如 0,1）';
COMMENT ON COLUMN sys_dept.sort IS '排序（升序）';
COMMENT ON COLUMN sys_dept.status IS '状态（1=启用 0=禁用）';
COMMENT ON COLUMN sys_dept.leader_id IS '负责人ID';
COMMENT ON COLUMN sys_dept.tenant_id IS '租户ID';
COMMENT ON COLUMN sys_dept.create_by IS '创建人ID（0=系统）';
COMMENT ON COLUMN sys_dept.create_time IS '创建时间';
COMMENT ON COLUMN sys_dept.update_by IS '更新人ID';
COMMENT ON COLUMN sys_dept.update_time IS '更新时间';
COMMENT ON COLUMN sys_dept.deleted IS '逻辑删除（0=未删除 1=已删除）';

CREATE TABLE IF NOT EXISTS sys_role (
    id            int8         NOT NULL PRIMARY KEY,
    name          varchar(64)  NOT NULL,
    code          varchar(64)  NOT NULL,
    sort          int4         DEFAULT 0,
    order_staff_type varchar(16) NOT NULL DEFAULT 'NONE' CHECK (order_staff_type IN ('NONE', 'STAFF', 'ASSISTANT')),
    status        int4         DEFAULT 1,
    data_scope    int4         DEFAULT 1,
    dept_ids      varchar(512),
    tenant_id     int8         NOT NULL,
    create_by     int8,
    create_time   timestamp,
    update_by     int8,
    update_time   timestamp,
    deleted       int4         DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_role_code_tenant ON sys_role (tenant_id, code);
COMMENT ON TABLE sys_role IS '角色';
COMMENT ON COLUMN sys_role.id IS '角色ID';
COMMENT ON COLUMN sys_role.name IS '角色名称';
COMMENT ON COLUMN sys_role.code IS '角色编码（租户内唯一）';
COMMENT ON COLUMN sys_role.order_staff_type IS '开单默认身份（NONE=默认服务人员 STAFF=服务人员 ASSISTANT=助理）';
COMMENT ON COLUMN sys_role.sort IS '排序（升序）';
COMMENT ON COLUMN sys_role.status IS '状态（1=启用 0=禁用）';
COMMENT ON COLUMN sys_role.data_scope IS '数据权限范围（见 DataScopeEnum：1全部 2本部门及子 3本部门 4仅本人 5自定义）';
COMMENT ON COLUMN sys_role.dept_ids IS '自定义数据权限部门ID（逗号分隔）';
COMMENT ON COLUMN sys_role.tenant_id IS '租户ID';
COMMENT ON COLUMN sys_role.create_by IS '创建人ID（0=系统）';
COMMENT ON COLUMN sys_role.create_time IS '创建时间';
COMMENT ON COLUMN sys_role.update_by IS '更新人ID';
COMMENT ON COLUMN sys_role.update_time IS '更新时间';
COMMENT ON COLUMN sys_role.deleted IS '逻辑删除（0=未删除 1=已删除）';

CREATE TABLE IF NOT EXISTS sys_menu (
    id            int8         NOT NULL PRIMARY KEY,
    parent_id     int8         DEFAULT 0,
    name          varchar(64),
    type          int4,
    path          varchar(128),
    component     varchar(128),
    redirect      varchar(128),
    tree_path     varchar(255),
    meta          text,
    perm          varchar(128),
    api_path      varchar(255),
    remark        varchar(255),
    tenant_id     int8         NOT NULL,
    create_by     int8,
    create_time   timestamp,
    update_by     int8,
    update_time   timestamp,
    deleted       int4         DEFAULT 0
);
COMMENT ON TABLE sys_menu IS '菜单/按钮权限（各租户通过 sys_role_menu 挂同一套菜单，全局共享）';
COMMENT ON COLUMN sys_menu.id IS '菜单ID';
COMMENT ON COLUMN sys_menu.parent_id IS '父级菜单ID（0=顶级）';
COMMENT ON COLUMN sys_menu.name IS '菜单/按钮名称';
COMMENT ON COLUMN sys_menu.type IS '类型（1=菜单 2=目录 3=外链 4=按钮，见 MenuTypeEnum）';
COMMENT ON COLUMN sys_menu.path IS '路由路径';
COMMENT ON COLUMN sys_menu.component IS '前端组件路径';
COMMENT ON COLUMN sys_menu.redirect IS '重定向路径';
COMMENT ON COLUMN sys_menu.tree_path IS '层级路径（逗号分隔）';
COMMENT ON COLUMN sys_menu.meta IS '元数据（JSON：标题/图标/排序/是否显示等）';
COMMENT ON COLUMN sys_menu.perm IS '权限标识（如 system:user:add）；目录/菜单 type=1/2 留空，按钮 type=4 挂 :list/:view/:add/:edit/:delete/:status/:password/:assign';
COMMENT ON COLUMN sys_menu.api_path IS '接口路径';
COMMENT ON COLUMN sys_menu.remark IS '备注';
COMMENT ON COLUMN sys_menu.tenant_id IS '租户ID';
COMMENT ON COLUMN sys_menu.create_by IS '创建人ID（0=系统）';
COMMENT ON COLUMN sys_menu.create_time IS '创建时间';
COMMENT ON COLUMN sys_menu.update_by IS '更新人ID';
COMMENT ON COLUMN sys_menu.update_time IS '更新时间';
COMMENT ON COLUMN sys_menu.deleted IS '逻辑删除（0=未删除 1=已删除）';

CREATE TABLE IF NOT EXISTS sys_user_role (
    user_id       int8 NOT NULL,
    role_id       int8 NOT NULL,
    PRIMARY KEY (user_id, role_id)
);
COMMENT ON TABLE sys_user_role IS '用户-角色关联';
COMMENT ON COLUMN sys_user_role.user_id IS '用户ID';
COMMENT ON COLUMN sys_user_role.role_id IS '角色ID';

CREATE TABLE IF NOT EXISTS sys_role_menu (
    role_id       int8 NOT NULL,
    menu_id       int8 NOT NULL,
    type          int4 DEFAULT 1,
    PRIMARY KEY (role_id, menu_id, type)
);
COMMENT ON TABLE sys_role_menu IS '角色-菜单关联';
COMMENT ON COLUMN sys_role_menu.role_id IS '角色ID';
COMMENT ON COLUMN sys_role_menu.menu_id IS '菜单ID';
COMMENT ON COLUMN sys_role_menu.type IS '终端类型（1=web 2=app，一期仅用1）';

CREATE TABLE IF NOT EXISTS sys_dict_type (
    id            int8         NOT NULL PRIMARY KEY,
    name          varchar(64)  NOT NULL,
    code          varchar(64)  NOT NULL,
    status        int4         DEFAULT 1,
    remark        varchar(255),
    group_code    varchar(64),
    tenant_id     int8         NOT NULL,
    create_by     int8,
    create_time   timestamp,
    update_by     int8,
    update_time   timestamp,
    deleted       int4         DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_dict_type_code_tenant ON sys_dict_type (tenant_id, code);
COMMENT ON TABLE sys_dict_type IS '字典类型（通用(默认租户1)+租户覆盖：走 ignore-tables，由代码按租户分键写缓存；value 多为后端代码契约，仅系统管理员维护）';
COMMENT ON COLUMN sys_dict_type.id IS '字典类型ID';
COMMENT ON COLUMN sys_dict_type.name IS '字典类型名称';
COMMENT ON COLUMN sys_dict_type.code IS '字典类型编码（租户内唯一）';
COMMENT ON COLUMN sys_dict_type.status IS '状态（1=启用 0=禁用）';
COMMENT ON COLUMN sys_dict_type.remark IS '备注';
COMMENT ON COLUMN sys_dict_type.group_code IS '分组编码';
COMMENT ON COLUMN sys_dict_type.tenant_id IS '租户ID';
COMMENT ON COLUMN sys_dict_type.create_by IS '创建人ID（0=系统）';
COMMENT ON COLUMN sys_dict_type.create_time IS '创建时间';
COMMENT ON COLUMN sys_dict_type.update_by IS '更新人ID';
COMMENT ON COLUMN sys_dict_type.update_time IS '更新时间';
COMMENT ON COLUMN sys_dict_type.deleted IS '逻辑删除（0=未删除 1=已删除）';

CREATE TABLE IF NOT EXISTS sys_dict (
    id            int8         NOT NULL PRIMARY KEY,
    type_code     varchar(64)  NOT NULL,
    name          varchar(64)  NOT NULL,
    value         varchar(64)  NOT NULL,
    sort          int4         DEFAULT 0,
    status        int4         DEFAULT 1,
    defaulted     int4         DEFAULT 0,
    remark        varchar(255),
    tenant_id     int8         NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_sys_dict_type_code ON sys_dict (tenant_id, type_code);
COMMENT ON TABLE sys_dict IS '字典数据项（通用(默认租户1)+租户覆盖：走 ignore-tables，由代码按租户分键写缓存，同 value 租户覆盖通用）';
COMMENT ON COLUMN sys_dict.id IS '字典项ID';
COMMENT ON COLUMN sys_dict.type_code IS '字典类型编码';
COMMENT ON COLUMN sys_dict.name IS '字典项名称';
COMMENT ON COLUMN sys_dict.value IS '字典项值';
COMMENT ON COLUMN sys_dict.sort IS '排序（升序）';
COMMENT ON COLUMN sys_dict.status IS '状态（1=启用 0=禁用）';
COMMENT ON COLUMN sys_dict.defaulted IS '是否默认（0=否 1=是）';
COMMENT ON COLUMN sys_dict.remark IS '备注';
COMMENT ON COLUMN sys_dict.tenant_id IS '租户ID';

-- 门店（业务独立，不再绑定 sys_dept；门店数据权限走 salon_store_user）
CREATE TABLE IF NOT EXISTS salon_store (
    id              int8         NOT NULL PRIMARY KEY,
    name            varchar(64)  NOT NULL,
    code            varchar(64),
    phone           varchar(20),
    address         varchar(255),
    province        varchar(64),
    city            varchar(64),
    district        varchar(64),
    longitude       numeric(10, 6),
    latitude        numeric(10, 6),
    business_hours  varchar(255),
    open_time       time,
    close_time      time,
    rest_days       varchar(64),
    status          int4         DEFAULT 1,
    sort            int4         DEFAULT 0,
    remark          varchar(255),
    tenant_id       int8         NOT NULL,
    create_by       int8,
    create_time     timestamp,
    update_by       int8,
    update_time     timestamp,
    deleted         int4         DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_salon_store_code ON salon_store (tenant_id, code) WHERE deleted = 0 AND code IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_salon_store_status ON salon_store (tenant_id, status);
COMMENT ON TABLE salon_store IS '门店营业档案（独立于 sys_dept，权限范围走 salon_store_user）';
COMMENT ON COLUMN salon_store.id IS '门店ID';
COMMENT ON COLUMN salon_store.name IS '门店名称';
COMMENT ON COLUMN salon_store.code IS '门店编码（租户内唯一）';
COMMENT ON COLUMN salon_store.phone IS '联系电话';
COMMENT ON COLUMN salon_store.address IS '详细地址';
COMMENT ON COLUMN salon_store.province IS '省';
COMMENT ON COLUMN salon_store.city IS '市';
COMMENT ON COLUMN salon_store.district IS '区/县';
COMMENT ON COLUMN salon_store.longitude IS '经度';
COMMENT ON COLUMN salon_store.latitude IS '纬度';
COMMENT ON COLUMN salon_store.business_hours IS '营业时间文案（如 09:00-21:00）';
COMMENT ON COLUMN salon_store.open_time IS '开门时间';
COMMENT ON COLUMN salon_store.close_time IS '关门时间';
COMMENT ON COLUMN salon_store.rest_days IS '休息日（逗号分隔，如 0,6 表示周日/周六）';
COMMENT ON COLUMN salon_store.status IS '状态（1=营业 0=停业）';
COMMENT ON COLUMN salon_store.sort IS '排序（升序）';
COMMENT ON COLUMN salon_store.remark IS '备注';
COMMENT ON COLUMN salon_store.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_store.create_by IS '创建人ID（0=系统）';
COMMENT ON COLUMN salon_store.create_time IS '创建时间';
COMMENT ON COLUMN salon_store.update_by IS '更新人ID';
COMMENT ON COLUMN salon_store.update_time IS '更新时间';
COMMENT ON COLUMN salon_store.deleted IS '逻辑删除（0=未删除 1=已删除）';

CREATE TABLE IF NOT EXISTS salon_store_user (
    id              int8         NOT NULL PRIMARY KEY,
    store_id        int8         NOT NULL,
    user_id         int8         NOT NULL,
    tenant_id       int8         NOT NULL,
    create_by       int8,
    create_time     timestamp,
    update_by       int8,
    update_time     timestamp,
    deleted         int4         DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_salon_store_user ON salon_store_user (tenant_id, store_id, user_id) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_salon_store_user_user ON salon_store_user (tenant_id, user_id) WHERE deleted = 0;
COMMENT ON TABLE salon_store_user IS '门店-用户数据权限授权';
COMMENT ON COLUMN salon_store_user.id IS '授权ID';
COMMENT ON COLUMN salon_store_user.store_id IS '门店ID';
COMMENT ON COLUMN salon_store_user.user_id IS '用户ID';
COMMENT ON COLUMN salon_store_user.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_store_user.create_by IS '创建人ID（0=系统）';
COMMENT ON COLUMN salon_store_user.create_time IS '创建时间';
COMMENT ON COLUMN salon_store_user.update_by IS '更新人ID';
COMMENT ON COLUMN salon_store_user.update_time IS '更新时间';
COMMENT ON COLUMN salon_store_user.deleted IS '逻辑删除（0=未删除 1=已删除）';

-- 会员（租户 + 门店数据权限）
CREATE TABLE IF NOT EXISTS salon_member (
    id              int8         NOT NULL PRIMARY KEY,
    name            varchar(64)  NOT NULL,
    phone           varchar(20),
    gender          int4,
    birthday        date,
    level_id        int8,
    balance         numeric(12, 2) DEFAULT 0,
    points          int4         DEFAULT 0,
    total_recharge_amount numeric(12, 2) DEFAULT 0,
    total_consume_amount  numeric(12, 2) DEFAULT 0,
    source          varchar(32),
    status          int4         DEFAULT 1,
    remark          varchar(255),
    store_id        int8         NOT NULL,
    tenant_id       int8         NOT NULL,
    create_by       int8,
    create_time     timestamp,
    update_by       int8,
    update_time     timestamp,
    deleted         int4         DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_salon_member_phone ON salon_member (tenant_id, phone);
CREATE INDEX IF NOT EXISTS idx_salon_member_store ON salon_member (tenant_id, store_id);
COMMENT ON TABLE salon_member IS '会员（租户 + 门店数据权限）';
COMMENT ON COLUMN salon_member.id IS '会员ID';
COMMENT ON COLUMN salon_member.name IS '会员姓名';
COMMENT ON COLUMN salon_member.phone IS '手机号';
COMMENT ON COLUMN salon_member.gender IS '性别（1=男 2=女）';
COMMENT ON COLUMN salon_member.birthday IS '生日';
COMMENT ON COLUMN salon_member.level_id IS '会员等级ID（关联salon_member_level，空=普通，建档时由service填默认等级）';
COMMENT ON COLUMN salon_member.balance IS '可用总余额（冗余=本金+赠送-冻结，真源在salon_member_balance）';
COMMENT ON COLUMN salon_member.points IS '可用总积分（冗余，真源由salon_member_point_log汇总）';
COMMENT ON COLUMN salon_member.total_recharge_amount IS '累计充值金额（本金，不含赠送；升级口径=与累计消费取大）';
COMMENT ON COLUMN salon_member.total_consume_amount IS '累计消费金额（订单实收，含余额支付；升级口径=与累计充值取大）';
COMMENT ON COLUMN salon_member.source IS '会员来源';
COMMENT ON COLUMN salon_member.status IS '状态（1=启用 0=禁用）';
COMMENT ON COLUMN salon_member.remark IS '备注';
COMMENT ON COLUMN salon_member.store_id IS '所属门店ID';
COMMENT ON COLUMN salon_member.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_member.create_by IS '创建人ID（0=系统）';
COMMENT ON COLUMN salon_member.create_time IS '创建时间';
COMMENT ON COLUMN salon_member.update_by IS '更新人ID';
COMMENT ON COLUMN salon_member.update_time IS '更新时间';
COMMENT ON COLUMN salon_member.deleted IS '逻辑删除（0=未删除 1=已删除）';

-- 通用文件档案（MinIO 对象元数据落库；业务表存 object_key 软关联）
-- 权限归属：dept_id + create_by 走 @DataPermission；is_public=0 私有文件访问须校验归属
CREATE TABLE IF NOT EXISTS sys_file (
    id                int8         NOT NULL PRIMARY KEY,
    object_key        varchar(255) NOT NULL,
    bucket            varchar(64)  NOT NULL,
    original_name     varchar(255),
    content_type      varchar(128),
    extension         varchar(32),
    size              int8         DEFAULT 0,
    biz               varchar(32),
    biz_id            int8,
    directory_id      int8,
    is_public         int4         DEFAULT 0,
    dept_id           int8,
    tenant_id         int8         NOT NULL,
    create_by         int8,
    create_time       timestamp,
    update_by         int8,
    update_time       timestamp,
    deleted           int4         DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_file_object_key ON sys_file (object_key);
CREATE INDEX IF NOT EXISTS idx_sys_file_biz ON sys_file (tenant_id, biz, biz_id);
CREATE INDEX IF NOT EXISTS idx_sys_file_dept ON sys_file (tenant_id, dept_id);
COMMENT ON TABLE sys_file IS '通用文件档案（MinIO 对象元数据落库，业务表存 object_key 软关联）';
COMMENT ON COLUMN sys_file.id IS '文件ID';
COMMENT ON COLUMN sys_file.object_key IS '桶内对象键（{tenant}/{biz}/{yyyyMMdd}/{uuid}.ext），业务表存此值';
COMMENT ON COLUMN sys_file.bucket IS '存储桶名称';
COMMENT ON COLUMN sys_file.original_name IS '原始文件名';
COMMENT ON COLUMN sys_file.content_type IS 'MIME 类型';
COMMENT ON COLUMN sys_file.extension IS '扩展名（无点小写）';
COMMENT ON COLUMN sys_file.size IS '文件大小（字节）';
COMMENT ON COLUMN sys_file.biz IS '业务类型，如 avatar/logo/product/contract';
COMMENT ON COLUMN sys_file.biz_id IS '关联业务ID（上传时可能未落库，事后回填）';
COMMENT ON COLUMN sys_file.directory_id IS '所属目录ID（一期可空，用 biz 分类）';
COMMENT ON COLUMN sys_file.is_public IS '是否公开（0=私有，访问须校验归属+预签名；1=公开，直链 publicUrl）';
COMMENT ON COLUMN sys_file.dept_id IS '上传人部门ID（@DataPermission 行级过滤用）';
COMMENT ON COLUMN sys_file.tenant_id IS '租户ID';
COMMENT ON COLUMN sys_file.create_by IS '创建人ID（0=系统）';
COMMENT ON COLUMN sys_file.create_time IS '创建时间';
COMMENT ON COLUMN sys_file.update_by IS '更新人ID';
COMMENT ON COLUMN sys_file.update_time IS '更新时间';
COMMENT ON COLUMN sys_file.deleted IS '逻辑删除（0=未删除 1=已删除）';

-- ===== P1 会员资产闭环 =====

-- 会员等级配置（租户级，影响折扣/积分倍率/充值优惠/权益）
CREATE TABLE IF NOT EXISTS salon_member_level (
    id                  int8          NOT NULL PRIMARY KEY,
    tenant_id           int8          NOT NULL,
    name                varchar(64)   NOT NULL,
    level_no            int4          NOT NULL,
    card_image          varchar(255),
    card_template       varchar(32)   NOT NULL DEFAULT 'auto' CHECK (card_template IN ('auto','lilac','silver','gold','plum','black-gold')),
    level_type          varchar(16)   NOT NULL DEFAULT 'REGULAR' CHECK (level_type IN ('REGULAR','ACTIVITY')),
    service_discount    numeric(3, 2),
    goods_discount      numeric(3, 2),
    point_rate          numeric(3, 2) DEFAULT 1.00,
    recharge_gift_rate  numeric(5, 2) DEFAULT 0.00,
    upgrade_threshold   numeric(12, 2),
    rights              jsonb,
    sort                int4          DEFAULT 0,
    status              int4          DEFAULT 1,
    remark              varchar(255),
    create_by           int8,
    create_time         timestamp,
    update_by           int8,
    update_time         timestamp,
    deleted             int4          DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_salon_member_level_no ON salon_member_level (tenant_id, level_no) WHERE deleted = 0;
CREATE UNIQUE INDEX IF NOT EXISTS uk_salon_member_level_name ON salon_member_level (tenant_id, name) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_salon_member_level_sort ON salon_member_level (tenant_id, sort) WHERE deleted = 0;
COMMENT ON TABLE salon_member_level IS '会员等级配置（租户级）';
COMMENT ON COLUMN salon_member_level.id IS '等级ID';
COMMENT ON COLUMN salon_member_level.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_member_level.name IS '等级名称（如普通/银卡/金卡/钻石）';
COMMENT ON COLUMN salon_member_level.level_no IS '等级序号（0=普通，数值越大等级越高，用于比较）';
COMMENT ON COLUMN salon_member_level.card_image IS '会员卡自选贴图对象键，NULL=使用内置卡面';
COMMENT ON COLUMN salon_member_level.card_template IS '内置卡面模板（auto/lilac/silver/gold/plum/black-gold）';
COMMENT ON COLUMN salon_member_level.level_type IS '等级类型（REGULAR=常规等级，ACTIVITY=活动等级）';
COMMENT ON COLUMN salon_member_level.service_discount IS '服务折扣（0.00-1.00，1=不打折，NULL=不参与折扣）';
COMMENT ON COLUMN salon_member_level.goods_discount IS '商品折扣（0.00-1.00，1=不打折，NULL=不参与折扣）';
COMMENT ON COLUMN salon_member_level.point_rate IS '积分倍率（1.00=正常，1.50=1.5倍）';
COMMENT ON COLUMN salon_member_level.recharge_gift_rate IS '充值赠送率（0.10=充100送10），等级默认值，P4充值活动可叠加';
COMMENT ON COLUMN salon_member_level.upgrade_threshold IS '升级门槛（累计充值与累计消费取大者达到即升级，只升不降），NULL=不自动升级';
COMMENT ON COLUMN salon_member_level.rights IS '专属权益（JSON，如生日礼包、专属项目）';
COMMENT ON COLUMN salon_member_level.sort IS '排序';
COMMENT ON COLUMN salon_member_level.status IS '状态（1=启用 0=禁用）';
COMMENT ON COLUMN salon_member_level.remark IS '备注';
COMMENT ON COLUMN salon_member_level.create_by IS '创建人ID（0=系统）';
COMMENT ON COLUMN salon_member_level.create_time IS '创建时间';
COMMENT ON COLUMN salon_member_level.update_by IS '更新人ID';
COMMENT ON COLUMN salon_member_level.update_time IS '更新时间';
COMMENT ON COLUMN salon_member_level.deleted IS '逻辑删除（0=未删除 1=已删除）';

-- 会员余额（1:1 salon_member；本金/赠送/冻结分桶 + 乐观锁）
CREATE TABLE IF NOT EXISTS salon_member_balance (
    id                  int8          NOT NULL PRIMARY KEY,
    member_id           int8          NOT NULL,
    tenant_id           int8          NOT NULL,
    principal_balance   numeric(12, 2) DEFAULT 0,
    gift_balance        numeric(12, 2) DEFAULT 0,
    frozen_balance      numeric(12, 2) DEFAULT 0,
    last_recharge_time  timestamp,
    last_consume_time   timestamp,
    version             int4          DEFAULT 0,
    create_by           int8,
    create_time         timestamp,
    update_by           int8,
    update_time         timestamp,
    deleted             int4          DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_salon_member_balance_member ON salon_member_balance (tenant_id, member_id) WHERE deleted = 0;
COMMENT ON TABLE salon_member_balance IS '会员余额（1:1 salon_member）';
COMMENT ON COLUMN salon_member_balance.id IS '余额ID';
COMMENT ON COLUMN salon_member_balance.member_id IS '会员ID';
COMMENT ON COLUMN salon_member_balance.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_member_balance.principal_balance IS '本金余额';
COMMENT ON COLUMN salon_member_balance.gift_balance IS '赠送余额';
COMMENT ON COLUMN salon_member_balance.frozen_balance IS '冻结金额（可用=本金+赠送-冻结）';
COMMENT ON COLUMN salon_member_balance.last_recharge_time IS '最近充值时间';
COMMENT ON COLUMN salon_member_balance.last_consume_time IS '最近消费时间';
COMMENT ON COLUMN salon_member_balance.version IS '乐观锁版本号';
COMMENT ON COLUMN salon_member_balance.create_by IS '创建人ID（0=系统）';
COMMENT ON COLUMN salon_member_balance.create_time IS '创建时间';
COMMENT ON COLUMN salon_member_balance.update_by IS '更新人ID';
COMMENT ON COLUMN salon_member_balance.update_time IS '更新时间';
COMMENT ON COLUMN salon_member_balance.deleted IS '逻辑删除（0=未删除 1=已删除）';

-- 会员余额流水（每次变动必记；按桶分行：一次充值产生本金/赠送两条）
CREATE TABLE IF NOT EXISTS salon_member_balance_log (
    id              int8          NOT NULL PRIMARY KEY,
    member_id       int8          NOT NULL,
    tenant_id       int8          NOT NULL,
    store_id        int8,
    balance_type    int4          NOT NULL,
    change_type     int4          NOT NULL,
    before_amount   numeric(12, 2) NOT NULL,
    change_amount   numeric(12, 2) NOT NULL,
    after_amount    numeric(12, 2) NOT NULL,
    biz_type        varchar(32),
    biz_id          int8,
    biz_no          varchar(64),
    operator_id     int8,
    remark          varchar(255),
    create_by       int8,
    create_time     timestamp,
    update_by       int8,
    update_time     timestamp,
    deleted         int4          DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_salon_member_balance_log_member ON salon_member_balance_log (tenant_id, member_id, create_time) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_salon_member_balance_log_biz ON salon_member_balance_log (tenant_id, biz_type, biz_id) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_salon_member_balance_log_store ON salon_member_balance_log (tenant_id, store_id, create_time) WHERE deleted = 0;
COMMENT ON TABLE salon_member_balance_log IS '会员余额流水';
COMMENT ON COLUMN salon_member_balance_log.id IS '流水ID';
COMMENT ON COLUMN salon_member_balance_log.member_id IS '会员ID';
COMMENT ON COLUMN salon_member_balance_log.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_member_balance_log.store_id IS '发生门店ID（冗余，便于门店维度查询）';
COMMENT ON COLUMN salon_member_balance_log.balance_type IS '余额桶（1=本金 2=赠送 3=冻结）';
COMMENT ON COLUMN salon_member_balance_log.change_type IS '业务类型（1=充值 2=充值赠送 3=消费扣款 4=退款退回 5=手工调整 6=余额转入 7=余额转出 8=冻结 9=解冻）';
COMMENT ON COLUMN salon_member_balance_log.before_amount IS '变动前金额（该桶）';
COMMENT ON COLUMN salon_member_balance_log.change_amount IS '变动金额（正=增加 负=减少）';
COMMENT ON COLUMN salon_member_balance_log.after_amount IS '变动后金额（该桶）';
COMMENT ON COLUMN salon_member_balance_log.biz_type IS '关联业务类型（RECHARGE/ORDER/REFUND/MANUAL/TRANSFER）';
COMMENT ON COLUMN salon_member_balance_log.biz_id IS '关联业务单据ID（充值单/订单/退款单）';
COMMENT ON COLUMN salon_member_balance_log.biz_no IS '关联业务单号';
COMMENT ON COLUMN salon_member_balance_log.operator_id IS '操作人ID';
COMMENT ON COLUMN salon_member_balance_log.remark IS '备注';
COMMENT ON COLUMN salon_member_balance_log.create_by IS '创建人ID（0=系统）';
COMMENT ON COLUMN salon_member_balance_log.create_time IS '创建时间';
COMMENT ON COLUMN salon_member_balance_log.update_by IS '更新人ID';
COMMENT ON COLUMN salon_member_balance_log.update_time IS '更新时间';
COMMENT ON COLUMN salon_member_balance_log.deleted IS '逻辑删除（0=未删除 1=已删除）';

-- 会员积分流水（获得类带 expire_time/remaining_points 兼作批次，支持过期清零）
CREATE TABLE IF NOT EXISTS salon_member_point_log (
    id                int8         NOT NULL PRIMARY KEY,
    member_id         int8         NOT NULL,
    tenant_id         int8         NOT NULL,
    store_id          int8,
    change_type       int4         NOT NULL,
    before_points     int4         NOT NULL,
    change_points     int4         NOT NULL,
    after_points      int4         NOT NULL,
    expire_time       timestamp,
    remaining_points  int4,
    source_log_id     int8,
    biz_type          varchar(32),
    biz_id            int8,
    biz_no            varchar(64),
    operator_id       int8,
    remark            varchar(255),
    create_by         int8,
    create_time       timestamp,
    update_by         int8,
    update_time       timestamp,
    deleted           int4         DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_salon_member_point_log_member ON salon_member_point_log (tenant_id, member_id, create_time) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_salon_member_point_log_biz ON salon_member_point_log (tenant_id, biz_type, biz_id) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_salon_member_point_log_expire ON salon_member_point_log (tenant_id, expire_time) WHERE deleted = 0 AND remaining_points > 0;
COMMENT ON TABLE salon_member_point_log IS '会员积分流水';
COMMENT ON COLUMN salon_member_point_log.id IS '流水ID';
COMMENT ON COLUMN salon_member_point_log.member_id IS '会员ID';
COMMENT ON COLUMN salon_member_point_log.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_member_point_log.store_id IS '发生门店ID（冗余，便于门店维度查询）';
COMMENT ON COLUMN salon_member_point_log.change_type IS '变动类型（1=消费获得 2=充值获得 3=活动赠送 4=手工调整 5=抵扣消费 6=兑换商品 7=手工扣减 8=过期清零）';
COMMENT ON COLUMN salon_member_point_log.before_points IS '变动前积分';
COMMENT ON COLUMN salon_member_point_log.change_points IS '变动积分（正=增加 负=减少）';
COMMENT ON COLUMN salon_member_point_log.after_points IS '变动后积分';
COMMENT ON COLUMN salon_member_point_log.expire_time IS '过期时间（仅获得类有效，按天；选当天则在当天24:00后过期）';
COMMENT ON COLUMN salon_member_point_log.remaining_points IS '批次剩余可扣积分（仅获得类有效，FIFO消费/过期时递减）';
COMMENT ON COLUMN salon_member_point_log.source_log_id IS '被扣减的获得批次流水ID（消费/过期类指向源批次）';
COMMENT ON COLUMN salon_member_point_log.biz_type IS '关联业务类型（ORDER/RECHARGE/ACTIVITY/MANUAL/EXCHANGE）';
COMMENT ON COLUMN salon_member_point_log.biz_id IS '关联业务单据ID';
COMMENT ON COLUMN salon_member_point_log.biz_no IS '关联业务单号';
COMMENT ON COLUMN salon_member_point_log.operator_id IS '操作人ID';
COMMENT ON COLUMN salon_member_point_log.remark IS '备注';
COMMENT ON COLUMN salon_member_point_log.create_by IS '创建人ID（0=系统）';
COMMENT ON COLUMN salon_member_point_log.create_time IS '创建时间';
COMMENT ON COLUMN salon_member_point_log.update_by IS '更新人ID';
COMMENT ON COLUMN salon_member_point_log.update_time IS '更新时间';
COMMENT ON COLUMN salon_member_point_log.deleted IS '逻辑删除（0=未删除 1=已删除）';

-- 会员标签字典（租户级）
CREATE TABLE IF NOT EXISTS salon_member_tag (
    id              int8          NOT NULL PRIMARY KEY,
    tenant_id       int8          NOT NULL,
    name            varchar(32)   NOT NULL,
    color           varchar(16),
    sort            int4          DEFAULT 0,
    status          int4          DEFAULT 1,
    remark          varchar(255),
    create_by       int8,
    create_time     timestamp,
    update_by       int8,
    update_time     timestamp,
    deleted         int4          DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_salon_member_tag_name ON salon_member_tag (tenant_id, name) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_salon_member_tag_sort ON salon_member_tag (tenant_id, sort) WHERE deleted = 0;
COMMENT ON TABLE salon_member_tag IS '会员标签字典（租户级）';
COMMENT ON COLUMN salon_member_tag.id IS '标签ID';
COMMENT ON COLUMN salon_member_tag.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_member_tag.name IS '标签名称';
COMMENT ON COLUMN salon_member_tag.color IS '标签颜色（前端展示）';
COMMENT ON COLUMN salon_member_tag.sort IS '排序';
COMMENT ON COLUMN salon_member_tag.status IS '状态（1=启用 0=禁用）';
COMMENT ON COLUMN salon_member_tag.remark IS '备注';
COMMENT ON COLUMN salon_member_tag.create_by IS '创建人ID（0=系统）';
COMMENT ON COLUMN salon_member_tag.create_time IS '创建时间';
COMMENT ON COLUMN salon_member_tag.update_by IS '更新人ID';
COMMENT ON COLUMN salon_member_tag.update_time IS '更新时间';
COMMENT ON COLUMN salon_member_tag.deleted IS '逻辑删除（0=未删除 1=已删除）';

-- 会员-标签关联
CREATE TABLE IF NOT EXISTS salon_member_tag_rel (
    id              int8          NOT NULL PRIMARY KEY,
    member_id       int8          NOT NULL,
    tag_id          int8          NOT NULL,
    tenant_id       int8          NOT NULL,
    create_by       int8,
    create_time     timestamp,
    update_by       int8,
    update_time     timestamp,
    deleted         int4          DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_salon_member_tag_rel ON salon_member_tag_rel (tenant_id, member_id, tag_id) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_salon_member_tag_rel_tag ON salon_member_tag_rel (tenant_id, tag_id) WHERE deleted = 0;
COMMENT ON TABLE salon_member_tag_rel IS '会员-标签关联';
COMMENT ON COLUMN salon_member_tag_rel.id IS '关联ID';
COMMENT ON COLUMN salon_member_tag_rel.member_id IS '会员ID';
COMMENT ON COLUMN salon_member_tag_rel.tag_id IS '标签ID';
COMMENT ON COLUMN salon_member_tag_rel.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_member_tag_rel.create_by IS '创建人ID（0=系统）';
COMMENT ON COLUMN salon_member_tag_rel.create_time IS '创建时间';
COMMENT ON COLUMN salon_member_tag_rel.update_by IS '更新人ID';
COMMENT ON COLUMN salon_member_tag_rel.update_time IS '更新时间';
COMMENT ON COLUMN salon_member_tag_rel.deleted IS '逻辑删除（0=未删除 1=已删除）';

-- 会员结构化备注（1:1 salon_member）
CREATE TABLE IF NOT EXISTS salon_member_profile (
    id                  int8          NOT NULL PRIMARY KEY,
    member_id           int8          NOT NULL,
    tenant_id           int8          NOT NULL,
    hair_quality        varchar(64),
    preferred_style     varchar(128),
    preferred_stylist_id int8,
    allergy             varchar(255),
    taboo               varchar(255),
    remark              varchar(500),
    create_by           int8,
    create_time         timestamp,
    update_by           int8,
    update_time         timestamp,
    deleted             int4          DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_salon_member_profile_member ON salon_member_profile (tenant_id, member_id) WHERE deleted = 0;
COMMENT ON TABLE salon_member_profile IS '会员结构化备注（1:1 salon_member）';
COMMENT ON COLUMN salon_member_profile.id IS '备注ID';
COMMENT ON COLUMN salon_member_profile.member_id IS '会员ID';
COMMENT ON COLUMN salon_member_profile.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_member_profile.hair_quality IS '发质情况';
COMMENT ON COLUMN salon_member_profile.preferred_style IS '偏好发型';
COMMENT ON COLUMN salon_member_profile.preferred_stylist_id IS '常用发型师ID（关联sys_user）';
COMMENT ON COLUMN salon_member_profile.allergy IS '过敏信息';
COMMENT ON COLUMN salon_member_profile.taboo IS '服务禁忌';
COMMENT ON COLUMN salon_member_profile.remark IS '扩展备注';
COMMENT ON COLUMN salon_member_profile.create_by IS '创建人ID（0=系统）';
COMMENT ON COLUMN salon_member_profile.create_time IS '创建时间';
COMMENT ON COLUMN salon_member_profile.update_by IS '更新人ID';
COMMENT ON COLUMN salon_member_profile.update_time IS '更新时间';
COMMENT ON COLUMN salon_member_profile.deleted IS '逻辑删除（0=未删除 1=已删除）';

-- ===== P2 服务项目与商品主数据 =====

-- 服务项目分类（租户级）
CREATE TABLE IF NOT EXISTS salon_service_category (
    id                  int8          NOT NULL PRIMARY KEY,
    tenant_id           int8          NOT NULL,
    name                varchar(64)   NOT NULL,
    sort                int4          DEFAULT 0,
    status              int4          DEFAULT 1,
    remark              varchar(255),
    create_by           int8,
    create_time         timestamp,
    update_by           int8,
    update_time         timestamp,
    deleted             int4          DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_salon_service_category_name ON salon_service_category (tenant_id, name) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_salon_service_category_sort ON salon_service_category (tenant_id, sort) WHERE deleted = 0;
COMMENT ON TABLE salon_service_category IS '服务项目分类（租户级）';
COMMENT ON COLUMN salon_service_category.id IS '分类ID';
COMMENT ON COLUMN salon_service_category.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_service_category.name IS '分类名称';
COMMENT ON COLUMN salon_service_category.sort IS '排序';
COMMENT ON COLUMN salon_service_category.status IS '状态（1=启用 0=禁用）';
COMMENT ON COLUMN salon_service_category.remark IS '备注';
COMMENT ON COLUMN salon_service_category.create_by IS '创建人ID（0=系统）';
COMMENT ON COLUMN salon_service_category.create_time IS '创建时间';
COMMENT ON COLUMN salon_service_category.update_by IS '更新人ID';
COMMENT ON COLUMN salon_service_category.update_time IS '更新时间';
COMMENT ON COLUMN salon_service_category.deleted IS '逻辑删除（0=未删除 1=已删除）';

-- 服务项目（租户级，收银开单可选）
CREATE TABLE IF NOT EXISTS salon_service (
    id                  int8          NOT NULL PRIMARY KEY,
    tenant_id           int8          NOT NULL,
    name                varchar(64)   NOT NULL,
    category_id         int8,
    standard_price      numeric(12, 2) NOT NULL,
    member_price        numeric(12, 2),
    duration            int4,
    discountable        int4          DEFAULT 1,
    commissionable      int4          DEFAULT 1,
    sort                int4          DEFAULT 0,
    status              int4          DEFAULT 1,
    remark              varchar(255),
    create_by           int8,
    create_time         timestamp,
    update_by           int8,
    update_time         timestamp,
    deleted             int4          DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_salon_service_category_id ON salon_service (tenant_id, category_id) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_salon_service_sort ON salon_service (tenant_id, sort) WHERE deleted = 0;
COMMENT ON TABLE salon_service IS '服务项目（租户级，收银开单可选）';
COMMENT ON COLUMN salon_service.id IS '项目ID';
COMMENT ON COLUMN salon_service.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_service.name IS '项目名称';
COMMENT ON COLUMN salon_service.category_id IS '项目分类ID（关联salon_service_category）';
COMMENT ON COLUMN salon_service.standard_price IS '标准价格';
COMMENT ON COLUMN salon_service.member_price IS '会员价格（NULL=无会员价，按标准价）';
COMMENT ON COLUMN salon_service.duration IS '服务时长（分钟）';
COMMENT ON COLUMN salon_service.discountable IS '是否参与折扣（1=是 0=否）';
COMMENT ON COLUMN salon_service.commissionable IS '是否计算提成（1=是 0=否）';
COMMENT ON COLUMN salon_service.sort IS '排序';
COMMENT ON COLUMN salon_service.status IS '状态（1=启用 0=禁用）';
COMMENT ON COLUMN salon_service.remark IS '备注';
COMMENT ON COLUMN salon_service.create_by IS '创建人ID（0=系统）';
COMMENT ON COLUMN salon_service.create_time IS '创建时间';
COMMENT ON COLUMN salon_service.update_by IS '更新人ID';
COMMENT ON COLUMN salon_service.update_time IS '更新时间';
COMMENT ON COLUMN salon_service.deleted IS '逻辑删除（0=未删除 1=已删除）';

-- 商品分类（租户级）
CREATE TABLE IF NOT EXISTS salon_goods_category (
    id                  int8          NOT NULL PRIMARY KEY,
    tenant_id           int8          NOT NULL,
    name                varchar(64)   NOT NULL,
    sort                int4          DEFAULT 0,
    status              int4          DEFAULT 1,
    remark              varchar(255),
    create_by           int8,
    create_time         timestamp,
    update_by           int8,
    update_time         timestamp,
    deleted             int4          DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_salon_goods_category_name ON salon_goods_category (tenant_id, name) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_salon_goods_category_sort ON salon_goods_category (tenant_id, sort) WHERE deleted = 0;
COMMENT ON TABLE salon_goods_category IS '商品分类（租户级）';
COMMENT ON COLUMN salon_goods_category.id IS '分类ID';
COMMENT ON COLUMN salon_goods_category.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_goods_category.name IS '分类名称';
COMMENT ON COLUMN salon_goods_category.sort IS '排序';
COMMENT ON COLUMN salon_goods_category.status IS '状态（1=启用 0=禁用）';
COMMENT ON COLUMN salon_goods_category.remark IS '备注';
COMMENT ON COLUMN salon_goods_category.create_by IS '创建人ID（0=系统）';
COMMENT ON COLUMN salon_goods_category.create_time IS '创建时间';
COMMENT ON COLUMN salon_goods_category.update_by IS '更新人ID';
COMMENT ON COLUMN salon_goods_category.update_time IS '更新时间';
COMMENT ON COLUMN salon_goods_category.deleted IS '逻辑删除（0=未删除 1=已删除）';

-- 商品（租户级，收银开单可选；库存数量为冗余，P5销售扣减，完整进销存见P17）
CREATE TABLE IF NOT EXISTS salon_goods (
    id                  int8          NOT NULL PRIMARY KEY,
    tenant_id           int8          NOT NULL,
    name                varchar(64)   NOT NULL,
    category_id         int8,
    barcode             varchar(64),
    sale_price          numeric(12, 2) NOT NULL,
    cost_price          numeric(12, 2),
    stock_quantity      int4          DEFAULT 0,
    discountable        int4          DEFAULT 1,
    commissionable      int4          DEFAULT 1,
    sort                int4          DEFAULT 0,
    status              int4          DEFAULT 1,
    remark              varchar(255),
    create_by           int8,
    create_time         timestamp,
    update_by           int8,
    update_time         timestamp,
    deleted             int4          DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_salon_goods_category_id ON salon_goods (tenant_id, category_id) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_salon_goods_sort ON salon_goods (tenant_id, sort) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_salon_goods_barcode ON salon_goods (tenant_id, barcode) WHERE deleted = 0;
COMMENT ON TABLE salon_goods IS '商品（租户级，收银开单可选）';
COMMENT ON COLUMN salon_goods.id IS '商品ID';
COMMENT ON COLUMN salon_goods.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_goods.name IS '商品名称';
COMMENT ON COLUMN salon_goods.category_id IS '商品分类ID（关联salon_goods_category）';
COMMENT ON COLUMN salon_goods.barcode IS '商品条码';
COMMENT ON COLUMN salon_goods.sale_price IS '销售价格';
COMMENT ON COLUMN salon_goods.cost_price IS '成本价';
COMMENT ON COLUMN salon_goods.stock_quantity IS '库存数量（冗余，P5销售扣减；完整进销存见P17）';
COMMENT ON COLUMN salon_goods.discountable IS '是否参与折扣（1=是 0=否）';
COMMENT ON COLUMN salon_goods.commissionable IS '是否计算提成（1=是 0=否）';
COMMENT ON COLUMN salon_goods.sort IS '排序';
COMMENT ON COLUMN salon_goods.status IS '状态（1=启用 0=禁用）';
COMMENT ON COLUMN salon_goods.remark IS '备注';
COMMENT ON COLUMN salon_goods.create_by IS '创建人ID（0=系统）';
COMMENT ON COLUMN salon_goods.create_time IS '创建时间';
COMMENT ON COLUMN salon_goods.update_by IS '更新人ID';
COMMENT ON COLUMN salon_goods.update_time IS '更新时间';
COMMENT ON COLUMN salon_goods.deleted IS '逻辑删除（0=未删除 1=已删除）';

-- ===== P4 会员充值 =====

-- 充值活动（租户级，充 X 送 Y 档位）
CREATE TABLE IF NOT EXISTS salon_recharge_activity (
    id                  int8          NOT NULL PRIMARY KEY,
    tenant_id           int8          NOT NULL,
    name                varchar(64)   NOT NULL,
    threshold_amount    numeric(12, 2) NOT NULL,
    gift_amount         numeric(12, 2) NOT NULL,
    start_time          timestamp,
    end_time            timestamp,
    sort                int4          DEFAULT 0,
    status              int4          DEFAULT 1,
    remark              varchar(255),
    create_by           int8,
    create_time         timestamp,
    update_by           int8,
    update_time         timestamp,
    deleted             int4          DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_salon_recharge_activity_tenant ON salon_recharge_activity (tenant_id, status) WHERE deleted = 0;
COMMENT ON TABLE salon_recharge_activity IS '充值活动（租户级，充X送Y档位）';
COMMENT ON COLUMN salon_recharge_activity.id IS '活动ID';
COMMENT ON COLUMN salon_recharge_activity.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_recharge_activity.name IS '活动名称（如充500送50）';
COMMENT ON COLUMN salon_recharge_activity.threshold_amount IS '充值门槛（单笔充值金额>=该值可享）';
COMMENT ON COLUMN salon_recharge_activity.gift_amount IS '赠送金额';
COMMENT ON COLUMN salon_recharge_activity.start_time IS '生效时间（NULL=立即生效）';
COMMENT ON COLUMN salon_recharge_activity.end_time IS '失效时间（NULL=长期有效）';
COMMENT ON COLUMN salon_recharge_activity.sort IS '排序';
COMMENT ON COLUMN salon_recharge_activity.status IS '状态（1=启用 0=禁用）';
COMMENT ON COLUMN salon_recharge_activity.remark IS '备注';
COMMENT ON COLUMN salon_recharge_activity.create_by IS '创建人ID（0=系统）';
COMMENT ON COLUMN salon_recharge_activity.create_time IS '创建时间';
COMMENT ON COLUMN salon_recharge_activity.update_by IS '更新人ID';
COMMENT ON COLUMN salon_recharge_activity.update_time IS '更新时间';
COMMENT ON COLUMN salon_recharge_activity.deleted IS '逻辑删除（0=未删除 1=已删除）';

-- 充值订单（P4；支付一期为收银员手动确认，渠道直连见 payment-design.md）
CREATE TABLE IF NOT EXISTS salon_recharge_order (
    id                  int8          NOT NULL PRIMARY KEY,
    tenant_id           int8          NOT NULL,
    store_id            int8          NOT NULL,
    recharge_no         varchar(32)   NOT NULL,
    member_id           int8          NOT NULL,
    activity_id         int8,
    principal_amount    numeric(12, 2) NOT NULL,
    gift_amount         numeric(12, 2) DEFAULT 0,
    gift_source         int4          NOT NULL DEFAULT 3,
    gift_frozen         int4          DEFAULT 0,
    unfrozen_time       timestamp,
    pay_method          int4          NOT NULL,
    status              int4          NOT NULL DEFAULT 1,
    pay_time            timestamp,
    operator_id         int8,
    remark              varchar(255),
    create_by           int8,
    create_time         timestamp,
    update_by           int8,
    update_time         timestamp,
    deleted             int4          DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_salon_recharge_order_member ON salon_recharge_order (tenant_id, member_id, create_time) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_salon_recharge_order_store ON salon_recharge_order (tenant_id, store_id, create_time) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_salon_recharge_order_unfreeze ON salon_recharge_order (tenant_id, gift_frozen, unfrozen_time) WHERE deleted = 0 AND gift_frozen = 1;
COMMENT ON TABLE salon_recharge_order IS '充值订单（本金计预收款不计营业收入；赠送单独记录）';
COMMENT ON COLUMN salon_recharge_order.id IS '充值单ID';
COMMENT ON COLUMN salon_recharge_order.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_recharge_order.store_id IS '充值门店ID';
COMMENT ON COLUMN salon_recharge_order.recharge_no IS '充值单号';
COMMENT ON COLUMN salon_recharge_order.member_id IS '会员ID';
COMMENT ON COLUMN salon_recharge_order.activity_id IS '命中的充值活动ID（NULL=未命中活动，走等级兜底或无赠送）';
COMMENT ON COLUMN salon_recharge_order.principal_amount IS '本金金额（实收，计入预收款）';
COMMENT ON COLUMN salon_recharge_order.gift_amount IS '赠送金额（不计营业收入，与本金分流水）';
COMMENT ON COLUMN salon_recharge_order.gift_source IS '赠送来源（1=充值活动 2=等级赠送率兜底 3=无赠送）';
COMMENT ON COLUMN salon_recharge_order.gift_frozen IS '赠送是否冻结至次月（1=活动赠送冻结，次月1日后解冻；0=不冻结）';
COMMENT ON COLUMN salon_recharge_order.unfrozen_time IS '赠送解冻时间（NULL=未解冻或无需解冻）';
COMMENT ON COLUMN salon_recharge_order.pay_method IS '支付方式（字典 pay_method：1现金 2微信 3支付宝 4银行卡 8其他）';
COMMENT ON COLUMN salon_recharge_order.status IS '支付状态（0=待支付（渠道扫码中） 1=已支付 2=已取消（超时关闭或人工取消）；默认1兼容一期手动确认即入账）';
COMMENT ON COLUMN salon_recharge_order.pay_time IS '支付确认时间';
COMMENT ON COLUMN salon_recharge_order.operator_id IS '操作人ID';
COMMENT ON COLUMN salon_recharge_order.remark IS '备注';
COMMENT ON COLUMN salon_recharge_order.create_by IS '创建人ID（0=系统）';
COMMENT ON COLUMN salon_recharge_order.create_time IS '创建时间';
COMMENT ON COLUMN salon_recharge_order.update_by IS '更新人ID';
COMMENT ON COLUMN salon_recharge_order.update_time IS '更新时间';
COMMENT ON COLUMN salon_recharge_order.deleted IS '逻辑删除（0=未删除 1=已删除）';

-- ===== P5 收银开单 =====

-- 收银订单
CREATE TABLE IF NOT EXISTS salon_order (
    id                  int8          NOT NULL PRIMARY KEY,
    tenant_id           int8          NOT NULL,
    store_id            int8          NOT NULL,
    order_no            varchar(32)   NOT NULL,
    member_id           int8,
    item_amount         numeric(12, 2) NOT NULL DEFAULT 0,
    discount_amount     numeric(12, 2) DEFAULT 0,
    payable_amount      numeric(12, 2) NOT NULL DEFAULT 0,
    point_deduct_points int4          DEFAULT 0,
    point_deduct_amount numeric(12, 2) DEFAULT 0,
    received_amount     numeric(12, 2) DEFAULT 0,
    change_amount       numeric(12, 2) DEFAULT 0,
    status              int4          NOT NULL DEFAULT 0,
    paid_time           timestamp,
    remark              varchar(255),
    create_by           int8,
    create_time         timestamp,
    update_by           int8,
    update_time         timestamp,
    deleted             int4          DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_salon_order_no ON salon_order (order_no) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_salon_order_member ON salon_order (tenant_id, member_id, create_time) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_salon_order_store ON salon_order (tenant_id, store_id, create_time) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_salon_order_status ON salon_order (tenant_id, status, create_time) WHERE deleted = 0;
COMMENT ON TABLE salon_order IS '收银订单（挂单=status 0）';
COMMENT ON COLUMN salon_order.id IS '订单ID';
COMMENT ON COLUMN salon_order.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_order.store_id IS '开单门店ID';
COMMENT ON COLUMN salon_order.order_no IS '订单号';
COMMENT ON COLUMN salon_order.member_id IS '会员ID（NULL=散客）';
COMMENT ON COLUMN salon_order.item_amount IS '折前金额（明细收银单价×数量，未扣等级折扣）';
COMMENT ON COLUMN salon_order.discount_amount IS '等级折扣优惠（折前金额-折后应付，不含手工调价差额）';
COMMENT ON COLUMN salon_order.payable_amount IS '应收金额（折后-积分抵扣前）';
COMMENT ON COLUMN salon_order.point_deduct_points IS '积分抵扣使用的积分数';
COMMENT ON COLUMN salon_order.point_deduct_amount IS '积分抵扣金额';
COMMENT ON COLUMN salon_order.received_amount IS '实收金额（应收-积分抵扣；含会员余额支付部分）';
COMMENT ON COLUMN salon_order.change_amount IS '找零金额（现金投入-现金应收，>=0）';
COMMENT ON COLUMN salon_order.status IS '状态（0=挂单 1=已支付 2=部分退款 3=已退款 4=已取消）';
COMMENT ON COLUMN salon_order.paid_time IS '支付完成时间';
COMMENT ON COLUMN salon_order.remark IS '备注';
COMMENT ON COLUMN salon_order.create_by IS '创建人ID（0=系统）';
COMMENT ON COLUMN salon_order.create_time IS '创建时间';
COMMENT ON COLUMN salon_order.update_by IS '更新人ID';
COMMENT ON COLUMN salon_order.update_time IS '更新时间';
COMMENT ON COLUMN salon_order.deleted IS '逻辑删除（0=未删除 1=已删除）';

-- 订单明细（服务/商品行，含服务人员绑定）
CREATE TABLE IF NOT EXISTS salon_order_item (
    id                  int8          NOT NULL PRIMARY KEY,
    tenant_id           int8          NOT NULL,
    order_id            int8          NOT NULL,
    item_type           int4          NOT NULL,
    item_id             int8          NOT NULL,
    item_name           varchar(64)   NOT NULL,
    unit_price          numeric(12, 2) NOT NULL,
    price               numeric(12, 2) NOT NULL,
    quantity            int4          NOT NULL DEFAULT 1,
    discount_rate       numeric(4, 2) DEFAULT 1.00,
    subtotal            numeric(12, 2) NOT NULL,
    staff_id            int8,
    assistant_id        int8,
    remark              varchar(255),
    create_by           int8,
    create_time         timestamp,
    update_by           int8,
    update_time         timestamp,
    deleted             int4          DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_salon_order_item_order ON salon_order_item (tenant_id, order_id) WHERE deleted = 0;
COMMENT ON TABLE salon_order_item IS '订单明细（服务/商品行 + 服务人员绑定）';
ALTER TABLE salon_order_item ADD COLUMN IF NOT EXISTS commissionable int4;
COMMENT ON COLUMN salon_order_item.commissionable IS '是否计算提成快照（1=是 0=否；历史空值沿用原计提规则）';
COMMENT ON COLUMN salon_order_item.id IS '明细ID';
COMMENT ON COLUMN salon_order_item.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_order_item.order_id IS '订单ID';
COMMENT ON COLUMN salon_order_item.item_type IS '明细类型（1=服务项目 2=商品）';
COMMENT ON COLUMN salon_order_item.item_id IS '项目/商品ID';
COMMENT ON COLUMN salon_order_item.item_name IS '名称快照（下单时）';
COMMENT ON COLUMN salon_order_item.unit_price IS '下单时默认基准单价（服务可能为会员价，商品为销售价）';
COMMENT ON COLUMN salon_order_item.price IS '收银确认的等级折扣前单价（可与基准单价不同）';
COMMENT ON COLUMN salon_order_item.quantity IS '数量';
COMMENT ON COLUMN salon_order_item.discount_rate IS '行折扣率快照（会员等级折扣，1.00=未折；discountable=0 的行恒为1）';
COMMENT ON COLUMN salon_order_item.subtotal IS '行小计（price×quantity×discount_rate）';
COMMENT ON COLUMN salon_order_item.staff_id IS '主服务人员ID（关联sys_user）';
COMMENT ON COLUMN salon_order_item.assistant_id IS '助理ID（关联sys_user）';
COMMENT ON COLUMN salon_order_item.remark IS '备注';
COMMENT ON COLUMN salon_order_item.create_by IS '创建人ID（0=系统）';
COMMENT ON COLUMN salon_order_item.create_time IS '创建时间';
COMMENT ON COLUMN salon_order_item.update_by IS '更新人ID';
COMMENT ON COLUMN salon_order_item.update_time IS '更新时间';
COMMENT ON COLUMN salon_order_item.deleted IS '逻辑删除（0=未删除 1=已删除）';

CREATE TABLE IF NOT EXISTS salon_order_staff_change (
    id int8 NOT NULL PRIMARY KEY,
    tenant_id int8 NOT NULL,
    order_id int8 NOT NULL,
    order_item_id int8 NOT NULL,
    item_name varchar(255) NOT NULL,
    before_staff_id int8,
    after_staff_id int8 NOT NULL,
    before_assistant_id int8,
    after_assistant_id int8,
    before_staff_name varchar(128),
    after_staff_name varchar(128),
    before_assistant_name varchar(128),
    after_assistant_name varchar(128),
    reason varchar(255) NOT NULL,
    operator_name varchar(128),
    create_by int8,
    create_time timestamp,
    update_by int8,
    update_time timestamp,
    deleted int4 DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_salon_order_staff_change_order
    ON salon_order_staff_change (tenant_id, order_id, create_time DESC);
COMMENT ON TABLE salon_order_staff_change IS '订单服务人员更正记录';
COMMENT ON COLUMN salon_order_staff_change.id IS '更正记录ID';
COMMENT ON COLUMN salon_order_staff_change.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_order_staff_change.order_id IS '订单ID';
COMMENT ON COLUMN salon_order_staff_change.order_item_id IS '订单明细ID';
COMMENT ON COLUMN salon_order_staff_change.item_name IS '明细名称快照';
COMMENT ON COLUMN salon_order_staff_change.before_staff_id IS '原主服务人员ID';
COMMENT ON COLUMN salon_order_staff_change.after_staff_id IS '新主服务人员ID';
COMMENT ON COLUMN salon_order_staff_change.before_assistant_id IS '原助理ID';
COMMENT ON COLUMN salon_order_staff_change.after_assistant_id IS '新助理ID';
COMMENT ON COLUMN salon_order_staff_change.before_staff_name IS '原主服务人员姓名快照';
COMMENT ON COLUMN salon_order_staff_change.after_staff_name IS '新主服务人员姓名快照';
COMMENT ON COLUMN salon_order_staff_change.before_assistant_name IS '原助理姓名快照';
COMMENT ON COLUMN salon_order_staff_change.after_assistant_name IS '新助理姓名快照';
COMMENT ON COLUMN salon_order_staff_change.reason IS '更正原因';
COMMENT ON COLUMN salon_order_staff_change.operator_name IS '操作人姓名快照';
COMMENT ON COLUMN salon_order_staff_change.create_by IS '操作人ID';
COMMENT ON COLUMN salon_order_staff_change.create_time IS '更正时间';
COMMENT ON COLUMN salon_order_staff_change.update_by IS '更新人ID';
COMMENT ON COLUMN salon_order_staff_change.update_time IS '更新时间';
COMMENT ON COLUMN salon_order_staff_change.deleted IS '逻辑删除（0=未删除 1=已删除）';

-- 订单支付明细（组合支付，每方式一行）
CREATE TABLE IF NOT EXISTS salon_order_payment (
    id                  int8          NOT NULL PRIMARY KEY,
    tenant_id           int8          NOT NULL,
    order_id            int8          NOT NULL,
    pay_method          int4          NOT NULL,
    amount              numeric(12, 2) NOT NULL,
    remark              varchar(255),
    create_by           int8,
    create_time         timestamp,
    update_by           int8,
    update_time         timestamp,
    deleted             int4          DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_salon_order_payment_order ON salon_order_payment (tenant_id, order_id) WHERE deleted = 0;
COMMENT ON TABLE salon_order_payment IS '订单支付明细（组合支付，每方式一行）';
COMMENT ON COLUMN salon_order_payment.id IS '支付明细ID';
COMMENT ON COLUMN salon_order_payment.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_order_payment.order_id IS '订单ID';
COMMENT ON COLUMN salon_order_payment.pay_method IS '支付方式（字典 pay_method：1现金 2微信 3支付宝 4银行卡 5会员余额 6赠送余额 7积分抵扣 8其他）';
COMMENT ON COLUMN salon_order_payment.amount IS '支付金额';
COMMENT ON COLUMN salon_order_payment.remark IS '备注';
COMMENT ON COLUMN salon_order_payment.create_by IS '创建人ID（0=系统）';
COMMENT ON COLUMN salon_order_payment.create_time IS '创建时间';
COMMENT ON COLUMN salon_order_payment.update_by IS '更新人ID';
COMMENT ON COLUMN salon_order_payment.update_time IS '更新时间';
COMMENT ON COLUMN salon_order_payment.deleted IS '逻辑删除（0=未删除 1=已删除）';

-- ===== 支付渠道配置（二期直连前置，见 docs/payment-design.md §7.1） =====

-- 租户支付配置（一租户一渠道一条；敏感字段 SM4 加密存储，证书文件走 MinIO 私有桶）
CREATE TABLE IF NOT EXISTS salon_tenant_pay_config (
    id                  int8          NOT NULL PRIMARY KEY,
    tenant_id           int8          NOT NULL,
    channel             varchar(16)   NOT NULL,
    settle_type         varchar(16)   NOT NULL,
    enabled             int4          DEFAULT 1,
    app_id              varchar(64),
    mch_id              varchar(32),
    api_v3_key          varchar(512),
    cert_serial_no      varchar(64),
    private_key         text,
    platform_public_key text,
    sub_mch_id          varchar(64),
    store_no            varchar(64),
    auth_token          varchar(2048),
    license_object_key  varchar(255),
    cert_object_key     varchar(255),
    pull_interval_sec   int4,
    status              varchar(16)   NOT NULL DEFAULT 'pending',
    remark              varchar(255),
    create_by           int8,
    create_time         timestamp,
    update_by           int8,
    update_time         timestamp,
    deleted             int4          DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_salon_tenant_pay_config_channel ON salon_tenant_pay_config (tenant_id, channel) WHERE deleted = 0;
COMMENT ON TABLE salon_tenant_pay_config IS '租户支付配置（渠道参数；一租户一渠道一条，敏感字段SM4加密）';
COMMENT ON COLUMN salon_tenant_pay_config.id IS '配置ID';
COMMENT ON COLUMN salon_tenant_pay_config.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_tenant_pay_config.channel IS '支付渠道（字典 pay_channel：wxpay/alipay/shouqianba/saibe/fuzhanggui/manual）';
COMMENT ON COLUMN salon_tenant_pay_config.settle_type IS '结算模式（字典 pay_settle_type：self_merchant直连/aggregate_pull聚合拉单/manual手动）';
COMMENT ON COLUMN salon_tenant_pay_config.enabled IS '是否启用（1=启用 0=停用）';
COMMENT ON COLUMN salon_tenant_pay_config.app_id IS '直连：AppID（微信公众号/小程序或支付宝应用）';
COMMENT ON COLUMN salon_tenant_pay_config.mch_id IS '直连：商户号（微信mch_id/支付宝合作者身份ID）';
COMMENT ON COLUMN salon_tenant_pay_config.api_v3_key IS '直连：微信APIv3密钥（SM4加密存储）';
COMMENT ON COLUMN salon_tenant_pay_config.cert_serial_no IS '直连：商户证书序列号（微信）';
COMMENT ON COLUMN salon_tenant_pay_config.private_key IS '直连：商户/应用私钥PEM全文（SM4加密存储）';
COMMENT ON COLUMN salon_tenant_pay_config.platform_public_key IS '直连：平台公钥（支付宝公钥，SM4加密存储）';
COMMENT ON COLUMN salon_tenant_pay_config.sub_mch_id IS '聚合：服务商商户号/子商户号';
COMMENT ON COLUMN salon_tenant_pay_config.store_no IS '聚合：门店号/终端号';
COMMENT ON COLUMN salon_tenant_pay_config.auth_token IS '聚合：开放平台授权token（SM4加密存储）';
COMMENT ON COLUMN salon_tenant_pay_config.license_object_key IS '营业执照文件MinIO object_key（私有桶）';
COMMENT ON COLUMN salon_tenant_pay_config.cert_object_key IS '证书/密钥文件MinIO object_key（私有桶，如微信apiclient_cert.p12）';
COMMENT ON COLUMN salon_tenant_pay_config.pull_interval_sec IS '聚合拉单间隔（秒，如120）';
COMMENT ON COLUMN salon_tenant_pay_config.status IS '配置状态（字典 pay_config_status：pending待验证/active验证通过/invalid验证失败）';
COMMENT ON COLUMN salon_tenant_pay_config.remark IS '备注';
COMMENT ON COLUMN salon_tenant_pay_config.create_by IS '创建人ID（0=系统）';
COMMENT ON COLUMN salon_tenant_pay_config.create_time IS '创建时间';
COMMENT ON COLUMN salon_tenant_pay_config.update_by IS '更新人ID';
COMMENT ON COLUMN salon_tenant_pay_config.update_time IS '更新时间';
COMMENT ON COLUMN salon_tenant_pay_config.deleted IS '逻辑删除（0=未删除 1=已删除）';

-- 支付流水（渠道直连下单即落 pending，回调/查单确认 paid；P8 对账依据，见 docs/payment-design.md §7.2）
CREATE TABLE IF NOT EXISTS salon_pay_record (
    id                  int8          NOT NULL PRIMARY KEY,
    tenant_id           int8          NOT NULL,
    biz_type            int4          NOT NULL,
    biz_id              int8          NOT NULL,
    order_id            int8,
    refund_id           int8,
    channel             varchar(16)   NOT NULL,
    settle_type         varchar(16)   NOT NULL,
    out_trade_no        varchar(32)   NOT NULL,
    transaction_id      varchar(64),
    amount              numeric(12, 2) NOT NULL,
    payer_amount        numeric(12, 2),
    fee_amount          numeric(12, 2),
    merchant_amount     numeric(12, 2),
    settle_date         date,
    fee_source          varchar(16),
    biz_form            text,
    status              varchar(16)   NOT NULL DEFAULT 'pending',
    source              varchar(24),
    paid_at             timestamp,
    raw_payload         text,
    remark              varchar(255),
    create_by           int8,
    create_time         timestamp,
    update_by           int8,
    update_time         timestamp,
    deleted             int4          DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_salon_pay_record_out_trade_no ON salon_pay_record (tenant_id, out_trade_no) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_salon_pay_record_biz ON salon_pay_record (tenant_id, biz_type, biz_id) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_salon_pay_record_pending ON salon_pay_record (tenant_id, status, create_time) WHERE deleted = 0 AND status = 'pending';
CREATE INDEX IF NOT EXISTS idx_salon_pay_record_transaction ON salon_pay_record (transaction_id) WHERE deleted = 0 AND transaction_id IS NOT NULL;
COMMENT ON TABLE salon_pay_record IS '支付流水（渠道下单即落pending，回调/查单确认；P8对账依据）';
COMMENT ON COLUMN salon_pay_record.id IS '支付流水ID';
COMMENT ON COLUMN salon_pay_record.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_pay_record.biz_type IS '业务类型（1=充值订单 2=收银订单，预留）';
COMMENT ON COLUMN salon_pay_record.biz_id IS '业务单据ID（biz_type 对应表主键）';
COMMENT ON COLUMN salon_pay_record.order_id IS '关联收银订单ID（收银场景）';
COMMENT ON COLUMN salon_pay_record.refund_id IS '关联退款单ID（渠道流水被退款全额退光置 refunded 时记录首次触发的退款单；精确分摊见 salon_refund_payment.pay_record_id）';
COMMENT ON COLUMN salon_pay_record.channel IS '支付渠道（字典 pay_channel：wxpay 等）';
COMMENT ON COLUMN salon_pay_record.settle_type IS '结算模式（字典 pay_settle_type：self_merchant 直连）';
COMMENT ON COLUMN salon_pay_record.out_trade_no IS '系统内部交易单号（租户内唯一，下单传渠道；回调反查键）';
COMMENT ON COLUMN salon_pay_record.transaction_id IS '渠道交易单号（微信 transaction_id；回调/查单回填）';
COMMENT ON COLUMN salon_pay_record.amount IS '订单金额（商家应收，元；渠道下单金额，入账与回调校验锚点）';
COMMENT ON COLUMN salon_pay_record.payer_amount IS '用户实付金额（元；微信payer_total/支付宝buyer_pay_amount，平台补贴优惠时小于订单金额，仅留痕解释不参与入账）';
COMMENT ON COLUMN salon_pay_record.fee_amount IS '渠道手续费（元；直连回调无此字段由P8对账单回填，服务商（收钱吧/富掌柜）回调可带）';
COMMENT ON COLUMN salon_pay_record.merchant_amount IS '商家实收金额（元=订单金额-商家侧优惠-手续费；直连对账回填，服务商回调可带，老板到手口径）';
COMMENT ON COLUMN salon_pay_record.settle_date IS '结算到账日期（服务商D+1等；直连对账回填）';
COMMENT ON COLUMN salon_pay_record.fee_source IS '手续费来源（callback=回调实时获取 bill=对账单回填）';
COMMENT ON COLUMN salon_pay_record.biz_form IS '业务支付表单快照（JSON；订单扫码两阶段确认反序列化重放结算，充值等单据自含场景为空）';
COMMENT ON COLUMN salon_pay_record.status IS '流水状态（pending=已下单待支付 paid=已支付 refunded=已退款 failed=失败/超时关闭）';
COMMENT ON COLUMN salon_pay_record.source IS '确认来源（realtime_callback=实时回调 query_compensate=查单补偿 aggregate_pull=聚合拉单 manual_input=手动录入）';
COMMENT ON COLUMN salon_pay_record.paid_at IS '支付完成时间（渠道口径）';
COMMENT ON COLUMN salon_pay_record.raw_payload IS '回调/查单原始报文（JSON 留痕，可审计）';
COMMENT ON COLUMN salon_pay_record.remark IS '备注';
COMMENT ON COLUMN salon_pay_record.create_by IS '创建人ID（0=系统）';
COMMENT ON COLUMN salon_pay_record.create_time IS '创建时间';
COMMENT ON COLUMN salon_pay_record.update_by IS '更新人ID';
COMMENT ON COLUMN salon_pay_record.update_time IS '更新时间';
COMMENT ON COLUMN salon_pay_record.deleted IS '逻辑删除（0=未删除 1=已删除）';

-- 退款单（P6，docs/payment-design.md §9 阶段5）：一次退款动作一行，退款单是整体生效/失败的事务边界；
-- 分摊明细（每支付方式一行，含渠道侧字段）见 salon_refund_payment
CREATE TABLE IF NOT EXISTS salon_refund_order (
    id                   int8          NOT NULL PRIMARY KEY,
    tenant_id            int8          NOT NULL,
    store_id             int8          NOT NULL,
    refund_no            varchar(32)   NOT NULL,
    order_id             int8          NOT NULL,
    order_no             varchar(32),
    member_id            int8,
    refund_amount        numeric(12, 2) NOT NULL,
    point_refund_points  int4          DEFAULT 0,
    point_refund_amount  numeric(12, 2) DEFAULT 0,
    balance_refund_amount numeric(12, 2) DEFAULT 0,
    reason               varchar(255),
    status               int4          NOT NULL DEFAULT 0,
    success_time         timestamp,
    remark               varchar(255),
    create_by            int8,
    create_time          timestamp,
    update_by            int8,
    update_time          timestamp,
    deleted              int4          DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_salon_refund_no ON salon_refund_order (tenant_id, refund_no) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_salon_refund_order ON salon_refund_order (tenant_id, order_id, create_time) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_salon_refund_processing ON salon_refund_order (tenant_id, create_time) WHERE deleted = 0 AND status = 0;
COMMENT ON TABLE salon_refund_order IS '退款单（一次退款动作一行；0=处理中 1=成功 2=失败，整体生效/失败）';
COMMENT ON COLUMN salon_refund_order.id IS '退款单ID';
COMMENT ON COLUMN salon_refund_order.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_refund_order.store_id IS '原订单开单门店ID（冗余，门店权限校验）';
COMMENT ON COLUMN salon_refund_order.refund_no IS '退款单号（SR+时间+随机；渠道侧商户退款单号 out_refund_no 复用此号）';
COMMENT ON COLUMN salon_refund_order.order_id IS '原订单ID';
COMMENT ON COLUMN salon_refund_order.order_no IS '原订单号（冗余展示）';
COMMENT ON COLUMN salon_refund_order.member_id IS '会员ID（NULL=散客）';
COMMENT ON COLUMN salon_refund_order.refund_amount IS '退款总额（元，资金口径=退回顾客的钱，含退回会员余额部分，不含积分退回折算）';
COMMENT ON COLUMN salon_refund_order.point_refund_points IS '退回积分数（订单资金全额退光时一并退回积分抵扣）';
COMMENT ON COLUMN salon_refund_order.point_refund_amount IS '退回积分折算金额（100积分=1元，留痕）';
COMMENT ON COLUMN salon_refund_order.balance_refund_amount IS '其中退回会员余额的金额（先本后赠，分桶流水见 salon_member_balance_log）';
COMMENT ON COLUMN salon_refund_order.reason IS '退款原因（必填）';
COMMENT ON COLUMN salon_refund_order.status IS '退款单状态（0=处理中 1=成功 2=失败；系统内退回与订单状态流转在置 1 时同事务生效）';
COMMENT ON COLUMN salon_refund_order.success_time IS '退款成功时间';
COMMENT ON COLUMN salon_refund_order.remark IS '备注（失败原因等）';
COMMENT ON COLUMN salon_refund_order.create_by IS '创建人ID（0=系统，退款申请人）';
COMMENT ON COLUMN salon_refund_order.create_time IS '创建时间';
COMMENT ON COLUMN salon_refund_order.update_by IS '更新人ID';
COMMENT ON COLUMN salon_refund_order.update_time IS '更新时间';
COMMENT ON COLUMN salon_refund_order.deleted IS '逻辑删除（0=未删除 1=已删除）';

-- 退款分摊明细（P6）：退款按原支付方式贪心分摊（先系统内后外部），每方式一行；对称 salon_order_payment
CREATE TABLE IF NOT EXISTS salon_refund_payment (
    id                  int8          NOT NULL PRIMARY KEY,
    tenant_id           int8          NOT NULL,
    refund_id           int8          NOT NULL,
    pay_method          int4          NOT NULL,
    amount              numeric(12, 2) NOT NULL,
    pay_record_id       int8,
    channel             varchar(16),
    out_refund_no       varchar(32),
    channel_refund_no   varchar(64),
    channel_status      varchar(16)   NOT NULL DEFAULT 'processing',
    fee_amount          numeric(12, 2),
    fee_returned        int4          DEFAULT 0,
    raw_payload         text,
    remark              varchar(255),
    create_by           int8,
    create_time         timestamp,
    update_by           int8,
    update_time         timestamp,
    deleted             int4          DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_salon_refund_payment ON salon_refund_payment (tenant_id, refund_id) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_salon_refund_payment_record ON salon_refund_payment (tenant_id, pay_record_id) WHERE deleted = 0 AND pay_record_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_salon_refund_payment_processing ON salon_refund_payment (tenant_id, channel, update_time) WHERE deleted = 0 AND channel_status = 'processing';
COMMENT ON TABLE salon_refund_payment IS '退款分摊明细（每支付方式一行；外部渠道行绑定原支付流水调渠道退款，系统内退回行渠道为空）';
COMMENT ON COLUMN salon_refund_payment.id IS '退款分摊行ID';
COMMENT ON COLUMN salon_refund_payment.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_refund_payment.refund_id IS '退款单ID';
COMMENT ON COLUMN salon_refund_payment.pay_method IS '退回支付方式（字典 pay_method；7积分退回记退款单头不落行）';
COMMENT ON COLUMN salon_refund_payment.amount IS '本行退款金额';
COMMENT ON COLUMN salon_refund_payment.pay_record_id IS '绑定的原支付流水ID（渠道退款的调用依据；系统内退回/线下退款为空）';
COMMENT ON COLUMN salon_refund_payment.channel IS '退款渠道（wxpay/alipay 调渠道原路退回；系统内退回为空）';
COMMENT ON COLUMN salon_refund_payment.out_refund_no IS '商户退款单号（渠道幂等键，=退款单号；微信 out_refund_no / 支付宝 out_request_no）';
COMMENT ON COLUMN salon_refund_payment.channel_refund_no IS '渠道退款单号（微信 refund_id / 支付宝 trade_no；回调/查单回填）';
COMMENT ON COLUMN salon_refund_payment.channel_status IS '退款处理状态（processing=处理中 success=已生效 failed=失败；系统内退回在退款单确认时置 success）';
COMMENT ON COLUMN salon_refund_payment.fee_amount IS '渠道退款手续费（元；直连退款响应无此数据由 P8 对账单回填）';
COMMENT ON COLUMN salon_refund_payment.fee_returned IS '手续费是否返还（0=否 1=是；直连退款手续费不返还属常态，商家承担，默认 0）';
COMMENT ON COLUMN salon_refund_payment.raw_payload IS '渠道退款响应原始报文（JSON 留痕）';
COMMENT ON COLUMN salon_refund_payment.remark IS '备注（如：线下退款-无系统支付流水）';
COMMENT ON COLUMN salon_refund_payment.create_by IS '创建人ID（0=系统）';
COMMENT ON COLUMN salon_refund_payment.create_time IS '创建时间';
COMMENT ON COLUMN salon_refund_payment.update_by IS '更新人ID';
COMMENT ON COLUMN salon_refund_payment.update_time IS '更新时间';
COMMENT ON COLUMN salon_refund_payment.deleted IS '逻辑删除（0=未删除 1=已删除）';


-- PostgreSQL；存量库升级；幂等。首次升级旧租户显式保留启用，后续新租户默认关闭。
BEGIN;
ALTER TABLE sys_tenant ADD COLUMN IF NOT EXISTS points_enabled int4 NOT NULL DEFAULT 1;
ALTER TABLE sys_tenant ALTER COLUMN points_enabled SET DEFAULT 0;
COMMENT ON COLUMN sys_tenant.points_enabled IS '启用会员积分（1=启用 0=停用，新租户默认停用）';
ALTER TABLE salon_member ADD COLUMN IF NOT EXISTS point_debt int4 NOT NULL DEFAULT 0;
COMMENT ON COLUMN salon_member.point_debt IS '待追回积分（后续消费奖励抵扣，非可用积分负债余额）';
ALTER TABLE salon_member_point_log ADD COLUMN IF NOT EXISTS refund_processed_points int4 NOT NULL DEFAULT 0;
ALTER TABLE salon_member_point_log ADD COLUMN IF NOT EXISTS debt_change_points int4 NOT NULL DEFAULT 0;
COMMENT ON COLUMN salon_member_point_log.refund_processed_points IS '已处理退款权益数量（含已退回、已扣回、过期免扣、待追回）';
COMMENT ON COLUMN salon_member_point_log.debt_change_points IS '待追回积分变动（正=新增待追回 负=奖励抵扣）';
ALTER TABLE salon_order ADD COLUMN IF NOT EXISTS points_enabled_snapshot int4;
ALTER TABLE salon_order ADD COLUMN IF NOT EXISTS point_rate_snapshot numeric(12,4);
COMMENT ON COLUMN salon_order.points_enabled_snapshot IS '支付开始时积分启用快照（1=启用 0=停用）';
COMMENT ON COLUMN salon_order.point_rate_snapshot IS '支付开始时消费积分倍率快照';
-- 已开始的旧扫码单保留旧行为；今后每次支付开始均由后端保存快照。
UPDATE salon_order o SET points_enabled_snapshot=1, point_rate_snapshot=COALESCE(
 (SELECT l.point_rate FROM salon_member m LEFT JOIN salon_member_level l ON l.id=m.level_id WHERE m.id=o.member_id),1)
WHERE o.points_enabled_snapshot IS NULL;
ALTER TABLE salon_refund_order ADD COLUMN IF NOT EXISTS point_clawback_points int4 NOT NULL DEFAULT 0;
COMMENT ON COLUMN salon_refund_order.point_clawback_points IS '应回收消费赠送积分';
ALTER TABLE salon_refund_order ADD COLUMN IF NOT EXISTS point_clawback_deducted int4 NOT NULL DEFAULT 0;
COMMENT ON COLUMN salon_refund_order.point_clawback_deducted IS '实际扣回可用积分';
ALTER TABLE salon_refund_order ADD COLUMN IF NOT EXISTS point_clawback_expired int4 NOT NULL DEFAULT 0;
COMMENT ON COLUMN salon_refund_order.point_clawback_expired IS '原奖励已过期免扣积分';
ALTER TABLE salon_refund_order ADD COLUMN IF NOT EXISTS point_clawback_debt int4 NOT NULL DEFAULT 0;
COMMENT ON COLUMN salon_refund_order.point_clawback_debt IS '本次新增待追回积分';
COMMENT ON COLUMN salon_refund_order.point_refund_points IS '退回原抵扣积分数（按累计成功资金比例，纯积分订单全退）';
COMMENT ON COLUMN salon_member_point_log.change_type IS '变动类型（1消费获得 2充值获得 3活动赠送 4手工调整 5抵扣消费 6兑换商品 7手工扣减 8过期清零 9退款退回 10退款奖励回收 11奖励抵扣待追回）';
CREATE TABLE IF NOT EXISTS salon_member_settings_audit (
 id int8 PRIMARY KEY, tenant_id int8 NOT NULL, before_enabled int4 NOT NULL, after_enabled int4 NOT NULL,
 create_by int8, create_time timestamp, update_by int8, update_time timestamp, deleted int4 DEFAULT 0
);
COMMENT ON TABLE salon_member_settings_audit IS '会员积分开关修改审计';
COMMENT ON COLUMN salon_member_settings_audit.id IS '审计ID';
COMMENT ON COLUMN salon_member_settings_audit.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_member_settings_audit.before_enabled IS '修改前积分开关（1=启用 0=停用）';
COMMENT ON COLUMN salon_member_settings_audit.after_enabled IS '修改后积分开关（1=启用 0=停用）';
COMMENT ON COLUMN salon_member_settings_audit.create_by IS '操作者ID';
COMMENT ON COLUMN salon_member_settings_audit.create_time IS '操作时间';
COMMENT ON COLUMN salon_member_settings_audit.update_by IS '更新人ID';
COMMENT ON COLUMN salon_member_settings_audit.update_time IS '更新时间';
COMMENT ON COLUMN salon_member_settings_audit.deleted IS '逻辑删除（0=未删除 1=已删除）';
-- 旧退款已退回抵扣积分：标记原扣减流水已处理，防再次退回；旧流水未关联批次不猜造有效期。
UPDATE salon_member_point_log d SET refund_processed_points=ABS(d.change_points)
WHERE d.change_type=5 AND d.biz_type='ORDER' AND d.refund_processed_points=0
 AND EXISTS (SELECT 1 FROM salon_refund_order r WHERE r.order_id=d.biz_id AND r.tenant_id=d.tenant_id AND r.status=1 AND r.deleted=0 AND r.point_refund_points>0
 AND EXISTS (SELECT 1 FROM salon_member_point_log old_back WHERE old_back.biz_type='REFUND'
 AND old_back.biz_id=r.id AND old_back.change_type=9 AND old_back.source_log_id IS NULL AND old_back.deleted=0));
COMMIT;

-- PostgreSQL：门店自然日日结快照；唯一约束防并发重复结算。
CREATE TABLE IF NOT EXISTS salon_daily_settlement (
    id            int8         NOT NULL PRIMARY KEY,
    tenant_id     int8         NOT NULL,
    store_id      int8         NOT NULL,
    business_date date         NOT NULL,
    snapshot      text         NOT NULL,
    fingerprint   varchar(64)  NOT NULL,
    remark        varchar(500),
    create_by     int8,
    create_time   timestamp,
    update_by     int8,
    update_time   timestamp,
    deleted       int4         NOT NULL DEFAULT 0,
    CONSTRAINT uk_daily_settlement UNIQUE (tenant_id, store_id, business_date)
);
COMMENT ON TABLE salon_daily_settlement IS '门店自然日日结快照';
COMMENT ON COLUMN salon_daily_settlement.id IS '日结ID';
COMMENT ON COLUMN salon_daily_settlement.tenant_id IS '租户ID';
COMMENT ON COLUMN salon_daily_settlement.store_id IS '门店ID';
COMMENT ON COLUMN salon_daily_settlement.business_date IS '营业日期';
COMMENT ON COLUMN salon_daily_settlement.snapshot IS '冻结报表JSON';
COMMENT ON COLUMN salon_daily_settlement.fingerprint IS '业务明细指纹';
COMMENT ON COLUMN salon_daily_settlement.remark IS '日结备注';
COMMENT ON COLUMN salon_daily_settlement.create_by IS '确认人ID';
COMMENT ON COLUMN salon_daily_settlement.create_time IS '确认时间';
COMMENT ON COLUMN salon_daily_settlement.update_by IS '更新人ID';
COMMENT ON COLUMN salon_daily_settlement.update_time IS '更新时间';
COMMENT ON COLUMN salon_daily_settlement.deleted IS '逻辑删除标记';
CREATE INDEX IF NOT EXISTS idx_finance_order_date ON salon_order (store_id, paid_time)
    WHERE deleted = 0 AND status IN (1, 2, 3);
CREATE INDEX IF NOT EXISTS idx_finance_recharge_date ON salon_recharge_order (store_id, pay_time)
    WHERE deleted = 0 AND status = 1;
CREATE INDEX IF NOT EXISTS idx_finance_refund_date ON salon_refund_order (store_id, success_time)
    WHERE deleted = 0 AND status = 1;
CREATE INDEX IF NOT EXISTS idx_finance_balance_date ON salon_member_balance_log (store_id, balance_type, create_time)
    WHERE deleted = 0;


-- 已汇总：migrate-activity-versioning.sql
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
COMMENT ON COLUMN salon_recharge_order.activity_version_no IS '充值成功时命中的活动发布版本号';
COMMENT ON COLUMN salon_recharge_order.activity_snapshot IS '充值成功时完整活动规则快照（JSON文本）';


-- 已汇总：migrate-balance-batches.sql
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


-- 已汇总：migrate-p7-commission.sql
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
DROP INDEX IF EXISTS uk_commission_refund;
CREATE UNIQUE INDEX IF NOT EXISTS uk_commission_refund ON salon_commission_record(tenant_id,original_record_id,refund_id,COALESCE(staff_id,0)) WHERE deleted=0 AND direction='REFUND';
CREATE INDEX IF NOT EXISTS idx_commission_period ON salon_commission_record(tenant_id,store_id,period,staff_id) WHERE deleted=0;


-- 已汇总：migrate-stored-value-recon.sql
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

-- PostgreSQL 排班与预约。依赖系统用户、门店及菜单20，新增日程、改期通知及角色权限。
CREATE TABLE IF NOT EXISTS salon_agenda (
    id bigint PRIMARY KEY,
    tenant_id bigint NOT NULL,
    store_id bigint NOT NULL,
    staff_id bigint NOT NULL,
    work_day date NOT NULL,
    start_at time NOT NULL,
    end_at time NOT NULL,
    kind varchar(12) NOT NULL CHECK(kind IN ('SHIFT','BOOK','REST','LEAVE')),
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
COMMENT ON COLUMN salon_agenda.kind IS '日程类型 SHIFT 班次、BOOK 预约或接待、REST 休息、LEAVE 请假';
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

-- PostgreSQL 抖音账单同步及更正。依赖抖音逐券核对增量，沿用到账核对权限。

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

-- PostgreSQL 储值券。依赖团购核销与储值批次，保留服务券历史，新增会员与赠送快照。

-- PostgreSQL 储值券
ALTER TABLE salon_douyin_voucher ADD COLUMN IF NOT EXISTS member_id bigint;
COMMENT ON COLUMN salon_douyin_voucher.member_id IS '储值券充值会员ID';
ALTER TABLE salon_douyin_voucher ADD COLUMN IF NOT EXISTS gift_amount numeric(12,2);
COMMENT ON COLUMN salon_douyin_voucher.gift_amount IS '储值券赠送额（元）';
COMMENT ON COLUMN salon_douyin_voucher.order_id IS '关联消费或充值订单ID';
COMMENT ON COLUMN salon_douyin_voucher.order_no IS '关联消费或充值订单号';
COMMENT ON COLUMN salon_recharge_order.gift_source IS '赠送来源（1活动 2等级 3无赠送 4团购约定）';
COMMENT ON COLUMN salon_recharge_order.pay_method IS '支付方式（1现金 2微信 3支付宝 4银行卡 8其他 9抖音团购）';

-- PostgreSQL 工资与成本。前置为经营财务菜单210及提成台账，仅管理员默认授权。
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

-- 2026-12-18 散客轮牌。依赖排班与预约表，历史班次与指定预约保持原处理方式。
ALTER TABLE salon_agenda ADD COLUMN IF NOT EXISTS walk_in boolean NOT NULL DEFAULT false;
COMMENT ON COLUMN salon_agenda.walk_in IS '是否为现场散客接待';

-- 2026-12-18 散客接待取消原因。依赖 salon_agenda，历史记录不回填。
ALTER TABLE salon_agenda ADD COLUMN IF NOT EXISTS cancel_reason varchar(120);
COMMENT ON COLUMN salon_agenda.cancel_reason IS '日程取消原因';

ALTER TABLE salon_commission_rule ADD COLUMN IF NOT EXISTS tier_threshold numeric(12,2);
ALTER TABLE salon_commission_rule ADD COLUMN IF NOT EXISTS tier_rate numeric(12,6);
COMMENT ON COLUMN salon_commission_rule.mode IS '计算模式（PERCENT/FIXED/TIERED）';
COMMENT ON COLUMN salon_commission_rule.tier_threshold IS '单行或单笔提成分档门槛';
COMMENT ON COLUMN salon_commission_rule.tier_rate IS '超过门槛部分的提成比例';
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

ALTER TABLE salon_month_cost ADD COLUMN IF NOT EXISTS allocation_id bigint;
ALTER TABLE salon_month_cost ADD COLUMN IF NOT EXISTS allocation_weight integer;
COMMENT ON COLUMN salon_month_cost.allocation_id IS '跨店分摊组ID';
COMMENT ON COLUMN salon_month_cost.allocation_weight IS '门店分摊权重';
CREATE UNIQUE INDEX IF NOT EXISTS uk_month_allocation_store ON salon_month_cost(tenant_id,allocation_id,store_id) WHERE allocation_id IS NOT NULL;
