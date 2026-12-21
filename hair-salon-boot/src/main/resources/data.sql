-- 开发汇总种子：包含系统数据、模板及开发租户示例；生产请执行 init_data.sql。
-- 系统种子与代码同步；会员等级/标签属于开通模板，正式门店及账号由租户开通服务生成。
-- 初始化只插入不存在的数据，重复执行不覆盖已修改的密码和自定义配置。
BEGIN;

INSERT INTO sys_tenant (id, name, code, status, contact, phone, remark, create_by, create_time, update_by, update_time, deleted)
SELECT 1, '系统管理租户', 'default', 1, '管理员', NULL, '系统默认租户', 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM sys_tenant WHERE id = 1);

INSERT INTO sys_dept (id, name, parent_id, tree_path, sort, status, tenant_id, create_by, create_time, update_by, update_time, deleted)
SELECT 100, '系统管理部门', 0, '0', 1, 1, 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM sys_dept WHERE id = 100);

INSERT INTO sys_role (id, name, code, sort, status, data_scope, tenant_id, create_by, create_time, update_by, update_time, deleted)
SELECT 1, '系统管理员', 'ROOT', 1, 1, 1, 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM sys_role WHERE code = 'ROOT' AND tenant_id = 1);

INSERT INTO sys_user (id, username, password, nickname, phone, status, dept_id, gender, last_password_change_time, tenant_id, create_by, create_time, update_by, update_time, deleted)
SELECT 1, 'admin', '$2a$10$LugqYZNmrjuNqX48WhTAButch.k4.lV4TaFPUC4bycXyuT8LNRX3m', '管理员', NULL, 1, 100, 1, NULL, 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM sys_user WHERE username = 'admin' AND tenant_id = 1);

INSERT INTO sys_user_role (user_id, role_id)
SELECT 1, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_user_role WHERE user_id = 1 AND role_id = 1);

INSERT INTO sys_menu (id, parent_id, name, type, path, component, redirect, tree_path, meta, perm, tenant_id, create_by, create_time, update_by, update_time, deleted)
SELECT v.id, v.parent_id, v.name, v.type, v.path, v.component, v.redirect, v.tree_path, v.meta, NULL, 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
FROM (VALUES
  (1::int8,  0::int8, 'system',       2, '/system', 'Layout',            '/system/user', '0',   '{"title":"系统管理","icon":"setting","rank":100,"showLink":true}'),
  (2::int8,  1::int8, 'systemUser',   1, 'user',    'system/user/index',  NULL,           '0,1', '{"title":"用户管理","icon":"user","rank":1,"showLink":true}'),
  (3::int8,  1::int8, 'systemRole',   1, 'role',    'system/role/index',  NULL,           '0,1', '{"title":"角色管理","icon":"peoples","rank":2,"showLink":true}'),
  (4::int8,  1::int8, 'systemMenu',   1, 'menu',    'system/menu/index',  NULL,           '0,1', '{"title":"菜单管理","icon":"tree-table","rank":3,"showLink":true}'),
  (5::int8,  1::int8, 'systemDept',   1, 'dept',    'system/dept/index',  NULL,           '0,1', '{"title":"部门管理","icon":"tree","rank":4,"showLink":true}'),
  (6::int8,  1::int8, 'systemDict',   1, 'dict',    'system/dict/index',  NULL,           '0,1', '{"title":"字典管理","icon":"dict","rank":5,"showLink":true}'),
  (7::int8,  1::int8, 'systemTenant', 1, 'tenant',  'system/tenant/index',NULL,           '0,1', '{"title":"租户管理","icon":"office-building","rank":0,"showLink":true}'),
  (17::int8, 0::int8, 'memberInfo',   2, '/member-info', 'Layout', '/member-info/member', '0',    '{"title":"会员信息","icon":"peoples","rank":10,"showLink":true}'),
  (10::int8, 17::int8,'bizMember',    1, 'member',  'biz/member/index',   NULL,           '0,17', '{"title":"会员管理","icon":"member","rank":1,"showLink":true}'),
  (8::int8,  0::int8, 'storeManage',  2, '/store',  'Layout',             '/store/list',  '0',   '{"title":"门店管理","icon":"office-building","rank":30,"showLink":true}'),
  (9::int8,  8::int8, 'storeList',    1, 'list',    'biz/store/index',    NULL,           '0,8', '{"title":"门店列表","icon":"shop","rank":1,"showLink":true}'),
  (19::int8, 0::int8, 'bizConfig',    2, '/biz-config', 'Layout',         '/biz-config/level', '0', '{"title":"业务配置","icon":"tree","rank":40,"showLink":true}')
) AS v(id, parent_id, name, type, path, component, redirect, tree_path, meta)
WHERE NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.id = v.id);

INSERT INTO sys_menu (id, parent_id, name, type, tree_path, meta, perm, tenant_id, create_by, create_time, update_by, update_time, deleted)
SELECT v.id, v.parent_id, v.name, 4, v.tree_path, v.meta, v.perm, 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
FROM (VALUES
  -- 用户 system:user:*
  (21::int8, 2::int8,  'userList',     '0,1,2', '{"title":"查看列表"}', 'system:user:list'),
  (22::int8, 2::int8,  'userView',     '0,1,2', '{"title":"查看详情"}', 'system:user:view'),
  (23::int8, 2::int8,  'userAdd',      '0,1,2', '{"title":"新增用户"}', 'system:user:add'),
  (24::int8, 2::int8,  'userEdit',     '0,1,2', '{"title":"编辑用户"}', 'system:user:edit'),
  (25::int8, 2::int8,  'userDelete',   '0,1,2', '{"title":"删除用户"}', 'system:user:delete'),
  (26::int8, 2::int8,  'userPassword', '0,1,2', '{"title":"重置密码"}', 'system:user:password'),
  (27::int8, 2::int8,  'userStatus',   '0,1,2', '{"title":"改状态"}',   'system:user:status'),
  -- 角色 system:role:*
  (31::int8, 3::int8,  'roleList',     '0,1,3', '{"title":"查看列表"}', 'system:role:list'),
  (32::int8, 3::int8,  'roleView',     '0,1,3', '{"title":"查看详情"}', 'system:role:view'),
  (33::int8, 3::int8,  'roleAdd',      '0,1,3', '{"title":"新增角色"}', 'system:role:add'),
  (34::int8, 3::int8,  'roleEdit',     '0,1,3', '{"title":"编辑角色"}', 'system:role:edit'),
  (35::int8, 3::int8,  'roleDelete',   '0,1,3', '{"title":"删除角色"}', 'system:role:delete'),
  (36::int8, 3::int8,  'roleAssign',   '0,1,3', '{"title":"分配菜单"}', 'system:role:assign'),
  (37::int8, 3::int8,  'roleStatus',   '0,1,3', '{"title":"改状态"}',   'system:role:status'),
  -- 菜单 system:menu:*
  (41::int8, 4::int8,  'menuList',     '0,1,4', '{"title":"查看列表"}', 'system:menu:list'),
  (42::int8, 4::int8,  'menuView',     '0,1,4', '{"title":"查看详情"}', 'system:menu:view'),
  (43::int8, 4::int8,  'menuAdd',      '0,1,4', '{"title":"新增菜单"}', 'system:menu:add'),
  (44::int8, 4::int8,  'menuEdit',     '0,1,4', '{"title":"编辑菜单"}', 'system:menu:edit'),
  (45::int8, 4::int8,  'menuDelete',   '0,1,4', '{"title":"删除菜单"}', 'system:menu:delete'),
  -- 部门 system:dept:*
  (51::int8, 5::int8,  'deptList',     '0,1,5', '{"title":"查看列表"}', 'system:dept:list'),
  (52::int8, 5::int8,  'deptView',     '0,1,5', '{"title":"查看详情"}', 'system:dept:view'),
  (53::int8, 5::int8,  'deptAdd',      '0,1,5', '{"title":"新增部门"}', 'system:dept:add'),
  (54::int8, 5::int8,  'deptEdit',     '0,1,5', '{"title":"编辑部门"}', 'system:dept:edit'),
  (55::int8, 5::int8,  'deptDelete',   '0,1,5', '{"title":"删除部门"}', 'system:dept:delete'),
  -- 字典 system:dict:*（字典项与字典类型共用）
  (61::int8, 6::int8,  'dictList',     '0,1,6', '{"title":"查看列表"}', 'system:dict:list'),
  (62::int8, 6::int8,  'dictView',     '0,1,6', '{"title":"查看详情"}', 'system:dict:view'),
  (63::int8, 6::int8,  'dictAdd',      '0,1,6', '{"title":"新增字典"}', 'system:dict:add'),
  (64::int8, 6::int8,  'dictEdit',     '0,1,6', '{"title":"编辑字典"}', 'system:dict:edit'),
  (65::int8, 6::int8,  'dictDelete',   '0,1,6', '{"title":"删除字典"}', 'system:dict:delete'),
  -- 租户 system:tenant:*
  (71::int8, 7::int8,  'tenantList',   '0,1,7', '{"title":"查看列表"}', 'system:tenant:list'),
  (72::int8, 7::int8,  'tenantView',   '0,1,7', '{"title":"查看详情"}', 'system:tenant:view'),
  (73::int8, 7::int8,  'tenantAdd',    '0,1,7', '{"title":"新增租户"}', 'system:tenant:add'),
  (74::int8, 7::int8,  'tenantEdit',   '0,1,7', '{"title":"编辑租户"}', 'system:tenant:edit'),
  (75::int8, 7::int8,  'tenantDelete', '0,1,7', '{"title":"删除租户"}', 'system:tenant:delete'),
  (76::int8, 7::int8,  'tenantStatus', '0,1,7', '{"title":"改状态"}',   'system:tenant:status'),
  -- 门店 biz:store:*
  (91::int8, 9::int8,  'storeList',    '0,8,9',  '{"title":"查看列表"}', 'biz:store:list'),
  (92::int8, 9::int8,  'storeView',    '0,8,9',  '{"title":"查看详情"}', 'biz:store:view'),
  (93::int8, 9::int8,  'storeAdd',     '0,8,9',  '{"title":"新增门店"}', 'biz:store:add'),
  (94::int8, 9::int8,  'storeEdit',    '0,8,9',  '{"title":"编辑门店"}', 'biz:store:edit'),
  (95::int8, 9::int8,  'storeDelete',  '0,8,9',  '{"title":"删除门店"}', 'biz:store:delete'),
  -- 会员 biz:member:*（挂会员管理 10 下，目录 17）
  (101::int8, 10::int8, 'memberList',   '0,17,10', '{"title":"查看列表"}', 'biz:member:list'),
  (102::int8, 10::int8, 'memberView',   '0,17,10', '{"title":"查看详情"}', 'biz:member:view'),
  (103::int8, 10::int8, 'memberAdd',    '0,17,10', '{"title":"新增会员"}', 'biz:member:add'),
  (104::int8, 10::int8, 'memberEdit',   '0,17,10', '{"title":"编辑会员"}', 'biz:member:edit'),
  (105::int8, 10::int8, 'memberDelete', '0,17,10', '{"title":"删除会员"}', 'biz:member:delete')
) AS v(id, parent_id, name, tree_path, meta, perm)
WHERE NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.id = v.id);

INSERT INTO sys_dict_type (id, name, code, status, remark, group_code, tenant_id, create_by, create_time, update_by, update_time, deleted)
SELECT 1, '性别', 'gender', 1, '用户性别', 'system', 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE code = 'gender' AND tenant_id = 1);

INSERT INTO sys_dict_type (id, name, code, status, remark, group_code, tenant_id, create_by, create_time, update_by, update_time, deleted)
SELECT 2, '通用状态', 'status', 1, '启用/禁用', 'system', 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE code = 'status' AND tenant_id = 1);

INSERT INTO sys_dict (id, type_code, name, value, sort, status, defaulted, remark, tenant_id)
SELECT 11, 'gender', '男', '1', 1, 1, 1, NULL, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_dict WHERE type_code = 'gender' AND value = '1' AND tenant_id = 1);

INSERT INTO sys_dict (id, type_code, name, value, sort, status, defaulted, remark, tenant_id)
SELECT 12, 'gender', '女', '2', 2, 1, 0, NULL, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_dict WHERE type_code = 'gender' AND value = '2' AND tenant_id = 1);

INSERT INTO sys_dict (id, type_code, name, value, sort, status, defaulted, remark, tenant_id)
SELECT 21, 'status', '启用', '1', 1, 1, 1, NULL, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_dict WHERE type_code = 'status' AND value = '1' AND tenant_id = 1);

INSERT INTO sys_dict (id, type_code, name, value, sort, status, defaulted, remark, tenant_id)
SELECT 22, 'status', '禁用', '0', 2, 1, 0, NULL, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_dict WHERE type_code = 'status' AND value = '0' AND tenant_id = 1);

INSERT INTO salon_member_level
    (id, tenant_id, name, level_no, card_template, level_type, service_discount,
     goods_discount, point_rate, recharge_gift_rate, upgrade_threshold,
     sort, status, create_by, create_time, update_by, update_time, deleted)
SELECT v.id, 1, v.name, v.level_no, v.card_template, v.level_type,
       v.service_discount, v.goods_discount, v.point_rate, 0.00, v.upgrade_threshold,
       v.level_no, 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
FROM (VALUES
  (1001::int8, '普通会员', 0, 'lilac', 'REGULAR', 1.00, 1.00, 1.00, NULL::numeric),
  (1002::int8, '银卡会员', 1, 'silver', 'REGULAR', 0.98, 1.00, 1.00, 1000::numeric),
  (1003::int8, '金卡会员', 2, 'gold', 'REGULAR', 0.95, 0.99, 1.10, 3000::numeric),
  (1004::int8, '钻石会员', 3, 'plum', 'REGULAR', 0.93, 0.98, 1.20, 8000::numeric),
  (1009::int8, '尊享会员', 4, 'black-gold', 'REGULAR', 0.90, 0.97, 1.30, 15000::numeric),
  (1010::int8, '新客体验会员', 100, 'lilac', 'ACTIVITY', 0.98, 1.00, 1.00, NULL::numeric)
) AS v(id, name, level_no, card_template, level_type, service_discount, goods_discount, point_rate, upgrade_threshold)
WHERE NOT EXISTS (
    SELECT 1 FROM salon_member_level l WHERE l.id = v.id
       OR (l.tenant_id = 1 AND l.deleted = 0 AND (l.name = v.name OR l.level_no = v.level_no))
);

INSERT INTO salon_member_tag (id, tenant_id, name, color, sort, status, create_by, create_time, update_by, update_time, deleted)
SELECT v.id, 1, v.name, v.color, v.sort, 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
FROM (VALUES
  (2001::int8, '高价值客户', 'red',    1),
  (2002::int8, '烫染客户',   'purple', 2),
  (2003::int8, '流失风险',   'gray',   3),
  (2004::int8, '新会员',     'blue',   4),
  (2005::int8, '老客户',     'green',  5),
  (2006::int8, '生日客户',   'pink',   6)
) AS v(id, name, color, sort)
WHERE NOT EXISTS (SELECT 1 FROM salon_member_tag t WHERE t.id = v.id);

INSERT INTO sys_dict_type (id, name, code, status, remark, group_code, tenant_id, create_by, create_time, update_by, update_time, deleted)
SELECT 3, '会员来源', 'member_source', 1, '会员来源渠道', 'system', 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE code = 'member_source' AND tenant_id = 1);

INSERT INTO sys_dict (id, type_code, name, value, sort, status, defaulted, remark, tenant_id)
SELECT v.id, 'member_source', v.name, v.value, v.sort, 1, v.defaulted, NULL, 1
FROM (VALUES
  (31::int8, '到店',     '1', 1, 1),
  (32::int8, '小程序',   '2', 2, 0),
  (33::int8, '推荐',     '3', 3, 0),
  (34::int8, '活动',     '4', 4, 0),
  (35::int8, '其他',     '9', 9, 0)
) AS v(id, name, value, sort, defaulted)
WHERE NOT EXISTS (SELECT 1 FROM sys_dict d WHERE d.type_code = 'member_source' AND d.value = v.value AND d.tenant_id = 1);

INSERT INTO sys_dict_type (id, name, code, status, remark, group_code, tenant_id, create_by, create_time, update_by, update_time, deleted)
SELECT 4, '余额桶类型', 'member_balance_type', 1, '会员余额分桶', 'system', 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE code = 'member_balance_type' AND tenant_id = 1);

INSERT INTO sys_dict (id, type_code, name, value, sort, status, defaulted, remark, tenant_id)
SELECT v.id, 'member_balance_type', v.name, v.value, v.sort, 1, 0, NULL, 1
FROM (VALUES
  (41::int8, '本金', '1', 1),
  (42::int8, '赠送', '2', 2),
  (43::int8, '冻结', '3', 3)
) AS v(id, name, value, sort)
WHERE NOT EXISTS (SELECT 1 FROM sys_dict d WHERE d.type_code = 'member_balance_type' AND d.value = v.value AND d.tenant_id = 1);

INSERT INTO sys_dict_type (id, name, code, status, remark, group_code, tenant_id, create_by, create_time, update_by, update_time, deleted)
SELECT 5, '余额变动类型', 'balance_change_type', 1, '会员余额流水业务类型', 'system', 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE code = 'balance_change_type' AND tenant_id = 1);

INSERT INTO sys_dict (id, type_code, name, value, sort, status, defaulted, remark, tenant_id)
SELECT v.id, 'balance_change_type', v.name, v.value, v.sort, 1, 0, NULL, 1
FROM (VALUES
  (51::int8, '充值',     '1', 1),
  (52::int8, '充值赠送', '2', 2),
  (53::int8, '消费扣款', '3', 3),
  (54::int8, '退款退回', '4', 4),
  (55::int8, '手工调整', '5', 5),
  (56::int8, '余额转入', '6', 6),
  (57::int8, '余额转出', '7', 7),
  (58::int8, '冻结',     '8', 8),
  (59::int8, '解冻',     '9', 9)
) AS v(id, name, value, sort)
WHERE NOT EXISTS (SELECT 1 FROM sys_dict d WHERE d.type_code = 'balance_change_type' AND d.value = v.value AND d.tenant_id = 1);

INSERT INTO sys_dict_type (id, name, code, status, remark, group_code, tenant_id, create_by, create_time, update_by, update_time, deleted)
SELECT 6, '积分变动类型', 'point_change_type', 1, '会员积分流水类型', 'system', 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE code = 'point_change_type' AND tenant_id = 1);

INSERT INTO sys_dict (id, type_code, name, value, sort, status, defaulted, remark, tenant_id)
SELECT v.id, 'point_change_type', v.name, v.value, v.sort, 1, 0, NULL, 1
FROM (VALUES
  (61::int8, '消费获得', '1', 1),
  (62::int8, '充值获得', '2', 2),
  (63::int8, '活动赠送', '3', 3),
  (64::int8, '手工调整', '4', 4),
  (65::int8, '抵扣消费', '5', 5),
  (66::int8, '兑换商品', '6', 6),
  (67::int8, '手工扣减', '7', 7),
  (68::int8, '过期清零', '8', 8),
  (69::int8, '退款退回', '9', 9)
) AS v(id, name, value, sort)
WHERE NOT EXISTS (SELECT 1 FROM sys_dict d WHERE d.type_code = 'point_change_type' AND d.value = v.value AND d.tenant_id = 1);

INSERT INTO sys_menu (id, parent_id, name, type, path, component, redirect, tree_path, meta, perm, tenant_id, create_by, create_time, update_by, update_time, deleted)
SELECT v.id, v.parent_id, v.name, v.type, v.path, v.component, NULL, v.tree_path, v.meta, NULL, 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
FROM (VALUES
  (11::int8, 19::int8, 'memberLevel', 1, 'level', 'biz/member/level/index', '0,19', '{"title":"会员等级","icon":"medal","rank":1,"showLink":true}'),
  (12::int8, 19::int8, 'memberTag',   1, 'tag',   'biz/member/tag/index',   '0,19', '{"title":"会员标签","icon":"tag","rank":2,"showLink":true}')
) AS v(id, parent_id, name, type, path, component, tree_path, meta)
WHERE NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.id = v.id);

INSERT INTO sys_menu (id, parent_id, name, type, path, component, redirect, tree_path, meta, perm, tenant_id, create_by, create_time, update_by, update_time, deleted)
SELECT v.id, v.parent_id, v.name, 4, NULL, NULL, NULL, v.tree_path, v.meta, v.perm, 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
FROM (VALUES
  (111::int8, 11::int8, 'memberLevelList',   '0,19,11', '{"title":"查看列表"}', 'biz:memberLevel:list'),
  (112::int8, 11::int8, 'memberLevelView',   '0,19,11', '{"title":"查看详情"}', 'biz:memberLevel:view'),
  (113::int8, 11::int8, 'memberLevelAdd',    '0,19,11', '{"title":"新增等级"}', 'biz:memberLevel:add'),
  (114::int8, 11::int8, 'memberLevelEdit',   '0,19,11', '{"title":"编辑等级"}', 'biz:memberLevel:edit'),
  (115::int8, 11::int8, 'memberLevelDelete', '0,19,11', '{"title":"删除等级"}', 'biz:memberLevel:delete'),
  (121::int8, 12::int8, 'memberTagList',   '0,19,12', '{"title":"查看列表"}', 'biz:memberTag:list'),
  (122::int8, 12::int8, 'memberTagView',   '0,19,12', '{"title":"查看详情"}', 'biz:memberTag:view'),
  (123::int8, 12::int8, 'memberTagAdd',    '0,19,12', '{"title":"新增标签"}', 'biz:memberTag:add'),
  (124::int8, 12::int8, 'memberTagEdit',   '0,19,12', '{"title":"编辑标签"}', 'biz:memberTag:edit'),
  (125::int8, 12::int8, 'memberTagDelete', '0,19,12', '{"title":"删除标签"}', 'biz:memberTag:delete'),
  (106::int8, 10::int8, 'memberBalanceAdjust', '0,17,10', '{"title":"余额调整"}', 'biz:memberBalance:adjust'),
  (107::int8, 10::int8, 'memberBalanceLog',    '0,17,10', '{"title":"余额流水"}', 'biz:memberBalance:log'),
  (108::int8, 10::int8, 'memberPointAdjust',   '0,17,10', '{"title":"积分调整"}', 'biz:memberPoint:adjust'),
  (109::int8, 10::int8, 'memberPointLog',      '0,17,10', '{"title":"积分流水"}', 'biz:memberPoint:log'),
  (110::int8, 10::int8, 'memberTagRel',        '0,17,10', '{"title":"会员打标签"}', 'biz:member:tag')
) AS v(id, parent_id, name, tree_path, meta, perm)
WHERE NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.id = v.id);

INSERT INTO sys_menu (id, parent_id, name, type, path, component, redirect, tree_path, meta, perm, tenant_id, create_by, create_time, update_by, update_time, deleted)
SELECT 18, 0, 'serviceGoods', 2, '/service-goods', 'Layout', '/service-goods/service', '0', '{"title":"服务商品管理","icon":"shop","rank":20,"showLink":true}', NULL, 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.id = 18);

INSERT INTO sys_menu (id, parent_id, name, type, path, component, redirect, tree_path, meta, perm, tenant_id, create_by, create_time, update_by, update_time, deleted)
SELECT v.id, v.parent_id, v.name, v.type, v.path, v.component, NULL, v.tree_path, v.meta, NULL, 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
FROM (VALUES
  (14::int8, 18::int8, 'serviceItem',      1, 'service',         'biz/service/index',         '0,18', '{"title":"服务项目","icon":"scissors","rank":1,"showLink":true}'),
  (16::int8, 18::int8, 'goods',            1, 'goods',           'biz/goods/index',           '0,18', '{"title":"商品管理","icon":"shopping-bag","rank":2,"showLink":true}'),
  (13::int8, 19::int8, 'serviceCategory', 1, 'service-category', 'biz/service-category/index', '0,19', '{"title":"服务分类","icon":"folder-tree","rank":3,"showLink":true}'),
  (15::int8, 19::int8, 'goodsCategory',   1, 'goods-category',  'biz/goods-category/index',  '0,19', '{"title":"商品分类","icon":"folder-tree","rank":4,"showLink":true}')
) AS v(id, parent_id, name, type, path, component, tree_path, meta)
WHERE NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.id = v.id);

INSERT INTO sys_menu (id, parent_id, name, type, path, component, redirect, tree_path, meta, perm, tenant_id, create_by, create_time, update_by, update_time, deleted)
SELECT v.id, v.parent_id, v.name, 4, NULL, NULL, NULL, v.tree_path, v.meta, v.perm, 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
FROM (VALUES
  (141::int8, 14::int8, 'serviceItemList',   '0,18,14', '{"title":"查看列表"}', 'biz:serviceItem:list'),
  (142::int8, 14::int8, 'serviceItemView',   '0,18,14', '{"title":"查看详情"}', 'biz:serviceItem:view'),
  (143::int8, 14::int8, 'serviceItemAdd',    '0,18,14', '{"title":"新增项目"}', 'biz:serviceItem:add'),
  (144::int8, 14::int8, 'serviceItemEdit',   '0,18,14', '{"title":"编辑项目"}', 'biz:serviceItem:edit'),
  (145::int8, 14::int8, 'serviceItemDelete', '0,18,14', '{"title":"删除项目"}', 'biz:serviceItem:delete'),
  (161::int8, 16::int8, 'goodsList',   '0,18,16', '{"title":"查看列表"}', 'biz:goods:list'),
  (162::int8, 16::int8, 'goodsView',   '0,18,16', '{"title":"查看详情"}', 'biz:goods:view'),
  (163::int8, 16::int8, 'goodsAdd',    '0,18,16', '{"title":"新增商品"}', 'biz:goods:add'),
  (164::int8, 16::int8, 'goodsEdit',   '0,18,16', '{"title":"编辑商品"}', 'biz:goods:edit'),
  (165::int8, 16::int8, 'goodsDelete', '0,18,16', '{"title":"删除商品"}', 'biz:goods:delete'),
  (131::int8, 13::int8, 'serviceCategoryList',   '0,19,13', '{"title":"查看列表"}', 'biz:serviceCategory:list'),
  (132::int8, 13::int8, 'serviceCategoryView',   '0,19,13', '{"title":"查看详情"}', 'biz:serviceCategory:view'),
  (133::int8, 13::int8, 'serviceCategoryAdd',    '0,19,13', '{"title":"新增分类"}', 'biz:serviceCategory:add'),
  (134::int8, 13::int8, 'serviceCategoryEdit',   '0,19,13', '{"title":"编辑分类"}', 'biz:serviceCategory:edit'),
  (135::int8, 13::int8, 'serviceCategoryDelete', '0,19,13', '{"title":"删除分类"}', 'biz:serviceCategory:delete'),
  (151::int8, 15::int8, 'goodsCategoryList',   '0,19,15', '{"title":"查看列表"}', 'biz:goodsCategory:list'),
  (152::int8, 15::int8, 'goodsCategoryView',   '0,19,15', '{"title":"查看详情"}', 'biz:goodsCategory:view'),
  (153::int8, 15::int8, 'goodsCategoryAdd',    '0,19,15', '{"title":"新增分类"}', 'biz:goodsCategory:add'),
  (154::int8, 15::int8, 'goodsCategoryEdit',   '0,19,15', '{"title":"编辑分类"}', 'biz:goodsCategory:edit'),
  (155::int8, 15::int8, 'goodsCategoryDelete', '0,19,15', '{"title":"删除分类"}', 'biz:goodsCategory:delete')
) AS v(id, parent_id, name, tree_path, meta, perm)
WHERE NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.id = v.id);

INSERT INTO sys_dict_type (id, name, code, status, remark, group_code, tenant_id, create_by, create_time, update_by, update_time, deleted)
SELECT 7, '支付方式', 'pay_method', 1, '收银/充值支付方式', 'system', 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE code = 'pay_method' AND tenant_id = 1);

INSERT INTO sys_dict (id, type_code, name, value, sort, status, defaulted, remark, tenant_id)
SELECT v.id, 'pay_method', v.name, v.value, v.sort, 1, 0, NULL, 1
FROM (VALUES
  (81::int8, '现金',       '1', 1),
  (82::int8, '微信',       '2', 2),
  (83::int8, '支付宝',     '3', 3),
  (84::int8, '银行卡',     '4', 4),
  (85::int8, '会员余额',   '5', 5),
  (86::int8, '赠送余额',   '6', 6),
  (87::int8, '积分抵扣',   '7', 7),
  (88::int8, '其他',       '8', 8),
  (89::int8, '抖音团购',   '9', 9)
) AS v(id, name, value, sort)
WHERE NOT EXISTS (SELECT 1 FROM sys_dict d WHERE d.type_code = 'pay_method' AND d.value = v.value AND d.tenant_id = 1);

INSERT INTO sys_dict_type (id, name, code, status, remark, group_code, tenant_id, create_by, create_time, update_by, update_time, deleted)
SELECT 8, '订单状态', 'order_status', 1, '收银订单状态', 'system', 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE code = 'order_status' AND tenant_id = 1);

INSERT INTO sys_dict (id, type_code, name, value, sort, status, defaulted, remark, tenant_id)
SELECT v.id, 'order_status', v.name, v.value, v.sort, 1, 0, NULL, 1
FROM (VALUES
  (91::int8, '挂单',       '0', 1),
  (92::int8, '已支付',     '1', 2),
  (93::int8, '部分退款',   '2', 3),
  (94::int8, '已退款',     '3', 4),
  (95::int8, '已取消',     '4', 5)
) AS v(id, name, value, sort)
WHERE NOT EXISTS (SELECT 1 FROM sys_dict d WHERE d.type_code = 'order_status' AND d.value = v.value AND d.tenant_id = 1);

INSERT INTO sys_menu (id, parent_id, name, type, path, component, redirect, tree_path, meta, perm, tenant_id, create_by, create_time, update_by, update_time, deleted)
SELECT v.id, v.parent_id, v.name, v.type, v.path, v.component, NULL, v.tree_path, v.meta, NULL, 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
FROM (VALUES
  (20::int8, 0::int8,  'tradeCenter',     2, '/trade',           'Layout',                 '0',    '{"title":"收银中心","icon":"shopping-cart","rank":5,"showLink":true}'),
  (166::int8, 20::int8,'cashier',         1, 'cashier',           'biz/cashier/index',      '0,20', '{"title":"收银开单","icon":"receipt","rank":1,"showLink":true}'),
  (168::int8, 17::int8,'rechargeRecord',  1, 'recharge',          'biz/recharge/index',     '0,17', '{"title":"充值记录","icon":"wallet","rank":2,"showLink":true}'),
  (169::int8, 19::int8,'rechargeActivity',1, 'recharge-activity', 'biz/recharge-activity/index', '0,19', '{"title":"充值活动","icon":"ticket","rank":5,"showLink":true}')
) AS v(id, parent_id, name, type, path, component, tree_path, meta)
WHERE NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.id = v.id);

INSERT INTO sys_menu (id, parent_id, name, type, path, component, redirect, tree_path, meta, perm, tenant_id, create_by, create_time, update_by, update_time, deleted)
SELECT v.id, v.parent_id, v.name, 4, NULL, NULL, NULL, v.tree_path, v.meta, v.perm, 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
FROM (VALUES
  (181::int8, 166::int8, 'orderList',   '0,20,166', '{"title":"查看订单"}', 'biz:order:list'),
  (182::int8, 166::int8, 'orderView',   '0,20,166', '{"title":"查看详情"}', 'biz:order:view'),
  (183::int8, 166::int8, 'orderAdd',    '0,20,166', '{"title":"开单挂单"}', 'biz:order:add'),
  (184::int8, 166::int8, 'orderPay',    '0,20,166', '{"title":"订单结算"}', 'biz:order:pay'),
  (185::int8, 166::int8, 'orderCancel', '0,20,166', '{"title":"取消订单"}', 'biz:order:cancel'),
  (200::int8, 166::int8, 'orderRefund', '0,20,166', '{"title":"订单退款"}', 'biz:order:refund'),
  (186::int8, 168::int8, 'rechargeList', '0,17,168', '{"title":"查看记录"}', 'biz:recharge:list'),
  (187::int8, 168::int8, 'rechargeView', '0,17,168', '{"title":"查看详情"}', 'biz:recharge:view'),
  (188::int8, 168::int8, 'rechargeAdd',  '0,17,168', '{"title":"会员充值"}', 'biz:recharge:add'),
  (189::int8, 169::int8, 'rechargeActivityList',   '0,19,169', '{"title":"查看列表"}', 'biz:rechargeActivity:list'),
  (190::int8, 169::int8, 'rechargeActivityView',   '0,19,169', '{"title":"查看详情"}', 'biz:rechargeActivity:view'),
  (191::int8, 169::int8, 'rechargeActivityAdd',    '0,19,169', '{"title":"新增活动"}', 'biz:rechargeActivity:add'),
  (192::int8, 169::int8, 'rechargeActivityEdit',   '0,19,169', '{"title":"编辑活动"}', 'biz:rechargeActivity:edit'),
  (193::int8, 169::int8, 'rechargeActivityDelete', '0,19,169', '{"title":"删除活动"}', 'biz:rechargeActivity:delete')
) AS v(id, parent_id, name, tree_path, meta, perm)
WHERE NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.id = v.id);

INSERT INTO sys_menu (id,parent_id,name,type,tree_path,meta,perm,tenant_id,create_by,create_time,update_by,update_time,deleted)
SELECT 217,166,'orderStaffEdit',4,'0,20,166','{"title":"更正订单人员"}','biz:order:staff-edit',1,0,CURRENT_TIMESTAMP,0,CURRENT_TIMESTAMP,0
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE perm='biz:order:staff-edit' AND deleted=0);

INSERT INTO sys_dict_type (id, name, code, status, remark, group_code, tenant_id, create_by, create_time, update_by, update_time, deleted)
SELECT 9, '支付渠道', 'pay_channel', 1, '租户支付配置渠道', 'system', 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE code = 'pay_channel' AND tenant_id = 1);

INSERT INTO sys_dict (id, type_code, name, value, sort, status, defaulted, remark, tenant_id)
SELECT v.id, 'pay_channel', v.name, v.value, v.sort, 1, 0, NULL, 1
FROM (VALUES
  (131::int8, '微信支付', 'wxpay',       1),
  (132::int8, '支付宝',   'alipay',      2),
  (133::int8, '收钱吧',   'shouqianba',  3),
  (134::int8, '扫呗',     'saibe',       4),
  (135::int8, '富掌柜',   'fuzhangui',   5),
  (136::int8, '手动录入', 'manual',      6)
) AS v(id, name, value, sort)
WHERE NOT EXISTS (SELECT 1 FROM sys_dict d WHERE d.type_code = 'pay_channel' AND d.value = v.value AND d.tenant_id = 1);

INSERT INTO sys_dict_type (id, name, code, status, remark, group_code, tenant_id, create_by, create_time, update_by, update_time, deleted)
SELECT 10, '支付结算模式', 'pay_settle_type', 1, '租户支付结算模式', 'system', 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE code = 'pay_settle_type' AND tenant_id = 1);

INSERT INTO sys_dict (id, type_code, name, value, sort, status, defaulted, remark, tenant_id)
SELECT v.id, 'pay_settle_type', v.name, v.value, v.sort, 1, 0, NULL, 1
FROM (VALUES
  (141::int8, '商户直连',   'self_merchant',  1),
  (142::int8, '聚合拉单',   'aggregate_pull', 2),
  (143::int8, '手动录入',   'manual',         3)
) AS v(id, name, value, sort)
WHERE NOT EXISTS (SELECT 1 FROM sys_dict d WHERE d.type_code = 'pay_settle_type' AND d.value = v.value AND d.tenant_id = 1);

INSERT INTO sys_dict_type (id, name, code, status, remark, group_code, tenant_id, create_by, create_time, update_by, update_time, deleted)
SELECT 11, '支付配置状态', 'pay_config_status', 1, '租户支付配置验证状态', 'system', 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM sys_dict_type WHERE code = 'pay_config_status' AND tenant_id = 1);

INSERT INTO sys_dict (id, type_code, name, value, sort, status, defaulted, remark, tenant_id)
SELECT v.id, 'pay_config_status', v.name, v.value, v.sort, 1, 0, NULL, 1
FROM (VALUES
  (151::int8, '待验证',   'pending', 1),
  (152::int8, '验证通过', 'active',  2),
  (153::int8, '验证失败', 'invalid', 3)
) AS v(id, name, value, sort)
WHERE NOT EXISTS (SELECT 1 FROM sys_dict d WHERE d.type_code = 'pay_config_status' AND d.value = v.value AND d.tenant_id = 1);

INSERT INTO sys_menu (id, parent_id, name, type, path, component, redirect, tree_path, meta, perm, tenant_id, create_by, create_time, update_by, update_time, deleted)
SELECT v.id, v.parent_id, v.name, v.type, v.path, v.component, NULL, v.tree_path, v.meta, NULL, 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
FROM (VALUES
  (170::int8, 19::int8, 'payConfig', 1, 'pay-config', 'biz/pay-config/index', '0,19', '{"title":"支付配置","icon":"credit-card","rank":6,"showLink":true}')
) AS v(id, parent_id, name, type, path, component, tree_path, meta)
WHERE NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.id = v.id);

INSERT INTO sys_menu (id, parent_id, name, type, path, component, redirect, tree_path, meta, perm, tenant_id, create_by, create_time, update_by, update_time, deleted)
SELECT v.id, v.parent_id, v.name, 4, NULL, NULL, NULL, v.tree_path, v.meta, v.perm, 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
FROM (VALUES
  (194::int8, 170::int8, 'payConfigList',   '0,19,170', '{"title":"查看列表"}',   'biz:pay:config:list'),
  (195::int8, 170::int8, 'payConfigView',   '0,19,170', '{"title":"查看详情"}',   'biz:pay:config:view'),
  (196::int8, 170::int8, 'payConfigAdd',    '0,19,170', '{"title":"新增配置"}',   'biz:pay:config:add'),
  (197::int8, 170::int8, 'payConfigEdit',   '0,19,170', '{"title":"编辑配置"}',   'biz:pay:config:edit'),
  (198::int8, 170::int8, 'payConfigDelete', '0,19,170', '{"title":"删除配置"}',   'biz:pay:config:delete'),
  (199::int8, 170::int8, 'payConfigVerify', '0,19,170', '{"title":"验参自检"}',   'biz:pay:config:verify')
) AS v(id, parent_id, name, tree_path, meta, perm)
WHERE NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.id = v.id);

INSERT INTO sys_menu (id,parent_id,name,type,path,component,tree_path,meta,perm,tenant_id,create_by,create_time,deleted)
SELECT v.id,v.parent_id,v.name,v.type,v.path,v.component,v.tree_path,v.meta,v.perm,1,0,CURRENT_TIMESTAMP,0
FROM (VALUES
 (201::int8,19::int8,'memberSettings',1,'member-settings','biz/member-settings/index','0,19','{"title":"会员设置","icon":"settings","rank":1,"showLink":true}',NULL),
 (202::int8,201::int8,'memberSettingsList',4,NULL,NULL,'0,19,201','{"title":"查看会员设置"}','biz:memberSettings:list'),
 (203::int8,201::int8,'memberSettingsEdit',4,NULL,NULL,'0,19,201','{"title":"修改会员设置"}','biz:memberSettings:edit')
) v(id,parent_id,name,type,path,component,tree_path,meta,perm)
WHERE NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.id=v.id);

INSERT INTO sys_dict(id,type_code,name,value,sort,status,defaulted,tenant_id)
SELECT v.id,'point_change_type',v.name,v.value,v.id::int4,1,0,1
FROM (VALUES (70::int8,'退款奖励回收','10'),(71::int8,'奖励抵扣待追回','11')) v(id,name,value)
WHERE NOT EXISTS(SELECT 1 FROM sys_dict d WHERE d.type_code='point_change_type' AND d.value=v.value AND d.tenant_id=1);

INSERT INTO sys_menu(id,parent_id,name,type,path,component,tree_path,meta,perm,tenant_id,create_by,create_time,deleted)
SELECT v.id,v.parent_id,v.name,v.type,v.path,v.component,v.tree_path,v.meta,v.perm,1,0,CURRENT_TIMESTAMP,0 FROM (VALUES
 (210::int8,0::int8,'financeCenter',2,'/finance','Layout','0','{"title":"经营财务","icon":"wallet","rank":30,"showLink":true}',NULL),
 (211::int8,210::int8,'finance',1,'daily','biz/finance/index','0,210','{"title":"财务日结","icon":"receipt","rank":1,"showLink":true}',NULL),
 (212::int8,210::int8,'reports',1,'reports','biz/reports/index','0,210','{"title":"经营报表","icon":"clipboard-list","rank":2,"showLink":true}',NULL),
 (213::int8,211::int8,'financeList',4,NULL,NULL,'0,210,211','{"title":"查看财务"}','biz:finance:list'),
 (214::int8,211::int8,'financeSettle',4,NULL,NULL,'0,210,211','{"title":"确认日结"}','biz:finance:settle'),
 (215::int8,211::int8,'financeExport',4,NULL,NULL,'0,210,211','{"title":"导出财务"}','biz:finance:export'),
 (216::int8,212::int8,'reportList',4,NULL,NULL,'0,210,212','{"title":"查看经营报表"}','biz:report:list')
) v(id,parent_id,name,type,path,component,tree_path,meta,perm)
WHERE NOT EXISTS(SELECT 1 FROM sys_menu m WHERE m.id=v.id);

INSERT INTO sys_menu(id,parent_id,name,type,tree_path,meta,perm,tenant_id,create_by,create_time,deleted)
SELECT 240,168,'rechargeRefund',4,'0,17,168','{"title":"充值退卡与撤销"}','biz:recharge:refund',1,0,CURRENT_TIMESTAMP,0
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id=240 OR perm='biz:recharge:refund');

INSERT INTO sys_menu(id,parent_id,name,type,path,component,tree_path,meta,perm,tenant_id,create_by,create_time,deleted)
SELECT v.id,v.parent_id,v.name,v.type,v.path,v.component,v.tree_path,v.meta,v.perm,1,0,CURRENT_TIMESTAMP,0 FROM (VALUES
 (230::int8,210::int8,'commissions',1,'commissions','biz/commissions/index','0,210','{"title":"员工绩效","icon":"users","rank":4,"showLink":true}',NULL),
 (231::int8,230::int8,'commissionList',4,NULL,NULL,'0,210,230','{"title":"查看绩效"}','biz:commission:list'),
 (232::int8,230::int8,'commissionRule',4,NULL,NULL,'0,210,230','{"title":"配置绩效规则"}','biz:commission:rule'),
 (233::int8,230::int8,'commissionConfirm',4,NULL,NULL,'0,210,230','{"title":"确认提成"}','biz:commission:confirm'),
 (234::int8,230::int8,'commissionSettle',4,NULL,NULL,'0,210,230','{"title":"提成月结"}','biz:commission:settle')
) v(id,parent_id,name,type,path,component,tree_path,meta,perm)
WHERE NOT EXISTS(SELECT 1 FROM sys_menu m WHERE m.id=v.id OR (v.perm IS NOT NULL AND m.perm=v.perm));

INSERT INTO sys_menu(id,parent_id,name,type,path,component,tree_path,meta,perm,tenant_id,create_by,create_time,deleted)
SELECT v.id,v.parent_id,v.name,v.type,v.path,v.component,v.tree_path,v.meta,v.perm,1,0,CURRENT_TIMESTAMP,0
FROM (VALUES
 (251::int8,211::int8,'reconcileView',4,NULL,NULL,'0,210,211','{"title":"查看支付对账"}','biz:pay:reconcile:view'),
 (252::int8,211::int8,'reconcileImport',4,NULL,NULL,'0,210,211','{"title":"导入支付账单"}','biz:pay:reconcile:import'),
 (253::int8,211::int8,'reconcileConfirm',4,NULL,NULL,'0,210,211','{"title":"确认支付费用"}','biz:pay:reconcile:confirm')
) v(id,parent_id,name,type,path,component,tree_path,meta,perm)
WHERE NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.id=v.id OR (v.perm IS NOT NULL AND m.perm=v.perm));

-- @development-begin
-- 保留开发租户ID，补齐主数据、三种角色及管理员；正式租户由开通服务创建。
INSERT INTO sys_tenant(id,name,code,status,create_by,create_time,deleted)
SELECT 2084880957290426370,'开发测试租户','demo',1,0,CURRENT_TIMESTAMP,0
WHERE NOT EXISTS(SELECT 1 FROM sys_tenant WHERE id=2084880957290426370);
INSERT INTO sys_role(id,name,code,sort,status,data_scope,order_staff_type,tenant_id,create_by,create_time,deleted)
SELECT v.id,v.name,v.code,v.sort,1,v.data_scope,v.order_staff_type,2084880957290426370,0,CURRENT_TIMESTAMP,0
FROM (VALUES (4::int8,'租户管理员','TENANT_ADMIN',1,1,'NONE'),
             (5::int8,'店长','STORE_MANAGER',2,1,'NONE'),
             (6::int8,'员工','STORE_STAFF',3,4,'STAFF')) v(id,name,code,sort,data_scope,order_staff_type)
WHERE NOT EXISTS(SELECT 1 FROM sys_role r WHERE r.tenant_id=2084880957290426370 AND r.code=v.code);
INSERT INTO sys_user(id,username,password,nickname,status,tenant_id,create_by,create_time,deleted)
SELECT 2,'admin','$2a$10$.7xCqrZUsXDKA62/s91pXOKTX5tVEQlw1zFeFjpwHYHXkHAH.M87K','开发租户管理员',1,2084880957290426370,0,CURRENT_TIMESTAMP,0
WHERE NOT EXISTS(SELECT 1 FROM sys_user WHERE tenant_id=2084880957290426370 AND username='admin');
INSERT INTO sys_user_role(user_id,role_id)
SELECT u.id,r.id FROM sys_user u JOIN sys_role r ON r.tenant_id=u.tenant_id
WHERE u.tenant_id=2084880957290426370 AND u.username='admin' AND r.code='TENANT_ADMIN'
ON CONFLICT DO NOTHING;
INSERT INTO salon_store(id,name,code,status,tenant_id,create_by,create_time,deleted)
SELECT 1001,'开发测试门店','DEMO',1,2084880957290426370,0,CURRENT_TIMESTAMP,0
WHERE NOT EXISTS(SELECT 1 FROM salon_store WHERE id=1001);
INSERT INTO salon_store_user(id,store_id,user_id,tenant_id,create_by,create_time,deleted)
SELECT 1001,1001,2,2084880957290426370,0,CURRENT_TIMESTAMP,0
WHERE NOT EXISTS(SELECT 1 FROM salon_store_user WHERE tenant_id=2084880957290426370 AND store_id=1001 AND user_id=2 AND deleted=0);

INSERT INTO sys_role (id, name, code, sort, status, data_scope, tenant_id, create_by, create_time, update_by, update_time, deleted)
SELECT 2, '店长', 'STORE_MANAGER', 2, 1, 1, 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM sys_role WHERE code = 'STORE_MANAGER' AND tenant_id = 1);

INSERT INTO sys_role (id, name, code, sort, status, data_scope, order_staff_type, tenant_id, create_by, create_time, update_by, update_time, deleted)
SELECT 3, '店员', 'STORE_STAFF', 3, 1, 4, 'STAFF', 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM sys_role WHERE code = 'STORE_STAFF' AND tenant_id = 1);

INSERT INTO salon_store (id, name, code, phone, address, business_hours, open_time, close_time, status, sort, tenant_id, create_by, create_time, update_by, update_time, deleted)
SELECT 1000, '总店', 'HQ', '15061952394', NULL, '09:00-21:00', '09:00', '21:00', 1, 1, 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM salon_store WHERE id = 1000);

INSERT INTO salon_store_user (id, store_id, user_id, tenant_id, create_by, create_time, update_by, update_time, deleted)
SELECT 1000, 1000, 1, 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
WHERE NOT EXISTS (SELECT 1 FROM salon_store_user WHERE store_id = 1000 AND user_id = 1 AND tenant_id = 1 AND deleted = 0);

INSERT INTO salon_member_level
    (id, tenant_id, name, level_no, card_template, level_type, service_discount,
     goods_discount, point_rate, recharge_gift_rate, upgrade_threshold,
     sort, status, create_by, create_time, update_by, update_time, deleted)
SELECT v.id, 2084880957290426370, v.name, v.level_no, v.card_template, v.level_type,
       v.service_discount, v.goods_discount, v.point_rate, 0.00, v.upgrade_threshold,
       v.level_no, 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
FROM (VALUES
  (1005::int8, '普通会员', 0, 'lilac', 'REGULAR', 1.00, 1.00, 1.00, NULL::numeric),
  (1006::int8, '银卡会员', 1, 'silver', 'REGULAR', 0.98, 1.00, 1.00, 1000::numeric),
  (1007::int8, '金卡会员', 2, 'gold', 'REGULAR', 0.95, 0.99, 1.10, 3000::numeric),
  (1008::int8, '钻石会员', 3, 'plum', 'REGULAR', 0.93, 0.98, 1.20, 8000::numeric),
  (1011::int8, '尊享会员', 4, 'black-gold', 'REGULAR', 0.90, 0.97, 1.30, 15000::numeric),
  (1012::int8, '新客体验会员', 100, 'lilac', 'ACTIVITY', 0.98, 1.00, 1.00, NULL::numeric)
) AS v(id, name, level_no, card_template, level_type, service_discount, goods_discount, point_rate, upgrade_threshold)
WHERE NOT EXISTS (
    SELECT 1 FROM salon_member_level l WHERE l.id = v.id
       OR (l.tenant_id = 2084880957290426370 AND l.deleted = 0 AND (l.name = v.name OR l.level_no = v.level_no))
);

INSERT INTO salon_member_tag (id, tenant_id, name, color, sort, status, create_by, create_time, update_by, update_time, deleted)
SELECT v.id, 2084880957290426370, v.name, v.color, v.sort, 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
FROM (VALUES
  (2007::int8, '高价值客户', 'red',    1),
  (2008::int8, '烫染客户',   'purple', 2),
  (2009::int8, '流失风险',   'gray',   3),
  (2010::int8, '新会员',     'blue',   4),
  (2011::int8, '老客户',     'green',  5),
  (2012::int8, '生日客户',   'pink',   6)
) AS v(id, name, color, sort)
WHERE NOT EXISTS (SELECT 1 FROM salon_member_tag t WHERE t.id = v.id);

INSERT INTO sys_dict_type (id, name, code, status, remark, group_code, tenant_id, create_by, create_time, update_by, update_time, deleted)
SELECT d.id + 1000, d.name, d.code, d.status, d.remark, d.group_code, 2084880957290426370, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
FROM sys_dict_type d
WHERE d.tenant_id = 1 AND d.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM sys_dict_type t WHERE t.code = d.code AND t.tenant_id = 2084880957290426370);

INSERT INTO sys_dict (id, type_code, name, value, sort, status, defaulted, remark, tenant_id)
SELECT d.id + 1000, d.type_code, d.name, d.value, d.sort, d.status, d.defaulted, d.remark, 2084880957290426370
FROM sys_dict d
WHERE d.tenant_id = 1
  AND NOT EXISTS (SELECT 1 FROM sys_dict t WHERE t.type_code = d.type_code AND t.value = d.value AND t.tenant_id = 2084880957290426370);

INSERT INTO salon_service_category (id, tenant_id, name, sort, status, create_by, create_time, update_by, update_time, deleted)
SELECT v.id, 1, v.name, v.sort, 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
FROM (VALUES
  (3001::int8, '剪发', 1),
  (3002::int8, '烫发', 2),
  (3003::int8, '染发', 3),
  (3004::int8, '护理', 4),
  (3005::int8, '洗护', 5),
  (3006::int8, '造型', 6)
) AS v(id, name, sort)
WHERE NOT EXISTS (SELECT 1 FROM salon_service_category c WHERE c.id = v.id);

INSERT INTO salon_goods_category (id, tenant_id, name, sort, status, create_by, create_time, update_by, update_time, deleted)
SELECT v.id, 1, v.name, v.sort, 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
FROM (VALUES
  (4001::int8, '洗护用品', 1),
  (4002::int8, '造型用品', 2),
  (4003::int8, '染护产品', 3),
  (4004::int8, '日用周边', 4)
) AS v(id, name, sort)
WHERE NOT EXISTS (SELECT 1 FROM salon_goods_category c WHERE c.id = v.id);

INSERT INTO salon_service (id, tenant_id, name, category_id, standard_price, member_price, duration, discountable, commissionable, sort, status, create_by, create_time, update_by, update_time, deleted)
SELECT v.id, 1, v.name, v.category_id, v.standard_price, v.member_price, v.duration, 1, 1, v.sort, 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
FROM (VALUES
  (5001::int8, '男士洗剪吹', 3001::int8, 45.00, 40.00, 40, 1),
  (5002::int8, '女士洗剪吹', 3001::int8, 68.00, 60.00, 50, 2),
  (5003::int8, '冷烫',       3002::int8, 188.00, 168.00, 120, 3)
) AS v(id, name, category_id, standard_price, member_price, duration, sort)
WHERE NOT EXISTS (SELECT 1 FROM salon_service s WHERE s.id = v.id);

INSERT INTO salon_goods (id, tenant_id, name, category_id, barcode, sale_price, cost_price, stock_quantity, discountable, commissionable, sort, status, create_by, create_time, update_by, update_time, deleted)
SELECT v.id, 1, v.name, v.category_id, v.barcode, v.sale_price, v.cost_price, v.stock_quantity, 1, 1, v.sort, 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
FROM (VALUES
  (6001::int8, '丝蓓绮洗发水 500ml', 4001::int8, '6901234567890', 58.00, 32.00, 50, 1),
  (6002::int8, '发蜡 100g',           4002::int8, '6901234567891', 38.00, 18.00, 80, 2)
) AS v(id, name, category_id, barcode, sale_price, cost_price, stock_quantity, sort)
WHERE NOT EXISTS (SELECT 1 FROM salon_goods g WHERE g.id = v.id);

INSERT INTO salon_service_category (id, tenant_id, name, sort, status, create_by, create_time, update_by, update_time, deleted)
SELECT v.id, 2084880957290426370, v.name, v.sort, 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
FROM (VALUES
  (3007::int8, '剪发', 1),
  (3008::int8, '烫发', 2),
  (3009::int8, '染发', 3),
  (3010::int8, '护理', 4),
  (3011::int8, '洗护', 5),
  (3012::int8, '造型', 6)
) AS v(id, name, sort)
WHERE NOT EXISTS (SELECT 1 FROM salon_service_category c WHERE c.id = v.id);

INSERT INTO salon_goods_category (id, tenant_id, name, sort, status, create_by, create_time, update_by, update_time, deleted)
SELECT v.id, 2084880957290426370, v.name, v.sort, 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
FROM (VALUES
  (4005::int8, '洗护用品', 1),
  (4006::int8, '造型用品', 2),
  (4007::int8, '染护产品', 3),
  (4008::int8, '日用周边', 4)
) AS v(id, name, sort)
WHERE NOT EXISTS (SELECT 1 FROM salon_goods_category c WHERE c.id = v.id);

INSERT INTO sys_dict_type (id, name, code, status, remark, group_code, tenant_id, create_by, create_time, update_by, update_time, deleted)
SELECT d.id + 1000, d.name, d.code, d.status, d.remark, d.group_code, 2084880957290426370, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
FROM sys_dict_type d
WHERE d.tenant_id = 1 AND d.deleted = 0 AND d.code IN ('pay_method', 'order_status')
  AND NOT EXISTS (SELECT 1 FROM sys_dict_type t WHERE t.code = d.code AND t.tenant_id = 2084880957290426370);

INSERT INTO sys_dict (id, type_code, name, value, sort, status, defaulted, remark, tenant_id)
SELECT d.id + 1000, d.type_code, d.name, d.value, d.sort, d.status, d.defaulted, d.remark, 2084880957290426370
FROM sys_dict d
WHERE d.tenant_id = 1 AND d.type_code IN ('pay_method', 'order_status')
  AND NOT EXISTS (SELECT 1 FROM sys_dict t WHERE t.type_code = d.type_code AND t.value = d.value AND t.tenant_id = 2084880957290426370);

INSERT INTO salon_recharge_activity (id, tenant_id, name, threshold_amount, gift_amount, sort, status, create_by, create_time, update_by, update_time, deleted)
SELECT v.id, 1, v.name, v.threshold_amount, v.gift_amount, v.sort, 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
FROM (VALUES
  (7001::int8, '充500送50',   500.00,  50.00, 1),
  (7002::int8, '充1000送120', 1000.00, 120.00, 2)
) AS v(id, name, threshold_amount, gift_amount, sort)
WHERE NOT EXISTS (SELECT 1 FROM salon_recharge_activity a WHERE a.id = v.id);

INSERT INTO salon_recharge_activity (id, tenant_id, name, threshold_amount, gift_amount, sort, status, create_by, create_time, update_by, update_time, deleted)
SELECT v.id, 2084880957290426370, v.name, v.threshold_amount, v.gift_amount, v.sort, 1, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
FROM (VALUES
  (7003::int8, '充500送50',   500.00,  50.00, 1),
  (7004::int8, '充1000送120', 1000.00, 120.00, 2)
) AS v(id, name, threshold_amount, gift_amount, sort)
WHERE NOT EXISTS (SELECT 1 FROM salon_recharge_activity a WHERE a.id = v.id);

INSERT INTO sys_dict_type (id, name, code, status, remark, group_code, tenant_id, create_by, create_time, update_by, update_time, deleted)
SELECT d.id + 1000, d.name, d.code, d.status, d.remark, d.group_code, 2084880957290426370, 0, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, 0
FROM sys_dict_type d
WHERE d.tenant_id = 1 AND d.deleted = 0 AND d.code IN ('pay_channel', 'pay_settle_type', 'pay_config_status')
  AND NOT EXISTS (SELECT 1 FROM sys_dict_type t WHERE t.code = d.code AND t.tenant_id = 2084880957290426370);

INSERT INTO sys_dict (id, type_code, name, value, sort, status, defaulted, remark, tenant_id)
SELECT d.id + 1000, d.type_code, d.name, d.value, d.sort, d.status, d.defaulted, d.remark, 2084880957290426370
FROM sys_dict d
WHERE d.tenant_id = 1 AND d.type_code IN ('pay_channel', 'pay_settle_type', 'pay_config_status')
  AND NOT EXISTS (SELECT 1 FROM sys_dict t WHERE t.type_code = d.type_code AND t.value = d.value AND t.tenant_id = 2084880957290426370);

INSERT INTO sys_dict(id,type_code,name,value,sort,status,defaulted,tenant_id)
SELECT d.id+1000,d.type_code,d.name,d.value,d.sort,d.status,d.defaulted,2084880957290426370
FROM sys_dict d WHERE d.tenant_id=1 AND d.type_code='point_change_type' AND d.value IN ('10','11')
AND NOT EXISTS(SELECT 1 FROM sys_dict t WHERE t.tenant_id=2084880957290426370 AND t.type_code=d.type_code AND t.value=d.value);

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

UPDATE salon_recharge_order o
SET activity_version_no = a.version_no
FROM salon_recharge_activity a
WHERE o.activity_id = a.id AND o.activity_version_no IS NULL;
-- @development-end

INSERT INTO sys_menu(id,parent_id,name,type,path,component,tree_path,meta,perm,tenant_id,create_by,create_time,deleted)
SELECT 261,0,'myWork',1,'/my-work','biz/my-work/index','0','{"title":"我的业绩","icon":"scissors","rank":0,"showLink":true}',NULL,1,0,CURRENT_TIMESTAMP,0
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id=261 AND name='myWork' AND deleted=0);

INSERT INTO sys_menu(id,parent_id,name,type,tree_path,meta,perm,tenant_id,create_by,create_time,deleted)
SELECT 262,261,'myWorkList',4,'0,261','{"title":"查看本人服务与提成"}','biz:myWork:list',1,0,CURRENT_TIMESTAMP,0
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id=262 AND perm='biz:myWork:list' AND deleted=0);

INSERT INTO sys_menu(id,parent_id,name,type,path,component,tree_path,meta,perm,tenant_id,create_by,create_time,deleted)
SELECT v.*,1,0,CURRENT_TIMESTAMP,0 FROM (VALUES
 (270::bigint,20::bigint,'douyinVoucher',1,'douyin','biz/douyin/index','0,20','{"title":"抖音团购核销","icon":"ticket","rank":3,"showLink":true}',NULL),
 (271,270,'douyinList',4,NULL,NULL,'0,20,270','{"title":"查看核销台账"}','biz:douyin:list'),
 (272,270,'douyinVerify',4,NULL,NULL,'0,20,270','{"title":"验券与核销"}','biz:douyin:verify'),
 (273,270,'douyinCancel',4,NULL,NULL,'0,20,270','{"title":"撤销核销"}','biz:douyin:cancel'),
 (274,270,'douyinBind',4,NULL,NULL,'0,20,270','{"title":"绑定服务套餐"}','biz:douyin:bind'),
 (275,270,'douyinSettle',4,NULL,NULL,'0,20,270','{"title":"核对团购到账"}','biz:douyin:settle')
) v(id,parent_id,name,type,path,component,tree_path,meta,perm)
WHERE NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.id=v.id AND m.name=v.name AND m.deleted=0);

INSERT INTO sys_menu(id,parent_id,name,type,path,component,tree_path,meta,perm,tenant_id,create_by,create_time,deleted)
SELECT v.*,1,0,CURRENT_TIMESTAMP,0 FROM (VALUES
 (280::bigint,20::bigint,'agenda',1,'agenda','biz/agenda/index','0,20','{"title":"预约接待","icon":"calendar","rank":4,"showLink":true}',NULL),
 (284,20,'roster',1,'roster','biz/roster/index','0,20','{"title":"员工排班","icon":"calendar","rank":5,"showLink":true}',NULL),
 (285,284,'rosterList',4,NULL,NULL,'0,20,284','{"title":"查看班表"}','biz:roster:list'),
 (281,280,'agendaList',4,NULL,NULL,'0,20,280','{"title":"查看日程"}','biz:agenda:list'),
 (282,284,'agendaShift',4,NULL,NULL,'0,20,284','{"title":"管理班次"}','biz:agenda:shift'),
 (283,280,'agendaBook',4,NULL,NULL,'0,20,280','{"title":"预约与通知"}','biz:agenda:book')
) v(id,parent_id,name,type,path,component,tree_path,meta,perm)
WHERE NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.id=v.id AND m.name=v.name AND m.deleted=0);

INSERT INTO sys_menu(id,parent_id,name,type,path,component,tree_path,meta,perm,tenant_id,create_by,create_time,deleted)
SELECT v.*,1,0,CURRENT_TIMESTAMP,0 FROM (VALUES
 (290::bigint,210::bigint,'monthCost',1,'month-cost','biz/month-cost/index','0,210','{"title":"工资与成本","icon":"wallet","rank":6,"showLink":true}',NULL),
 (291,290,'monthCostList',4,NULL,NULL,'0,210,290','{"title":"查看月度工资与成本"}','biz:cost:list'),
 (292,290,'monthCostManage',4,NULL,NULL,'0,210,290','{"title":"管理工资与成本"}','biz:cost:manage')
) v(id,parent_id,name,type,path,component,tree_path,meta,perm)
WHERE NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.id=v.id AND m.name=v.name AND m.deleted=0);

INSERT INTO sys_menu(id,parent_id,name,type,tree_path,meta,perm,tenant_id,create_by,create_time,deleted)
SELECT 293,290,'monthCostReview',4,'0,210,290','{"title":"复核月度关账"}','biz:cost:review',1,0,CURRENT_TIMESTAMP,0
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id=293 AND perm='biz:cost:review' AND deleted=0);

-- @preset-role-menus-begin
-- 由 scripts/sync_init_data.py 按 PresetRoleMenus 生成；所有菜单插入完成后才授权。
-- 只补充缺失授权，不覆盖已有角色的人工配置；新建租户由相同 Java 模板初始化。
WITH RECURSIVE selected(role_id, menu_id) AS (
    SELECT r.id, m.id FROM sys_role r CROSS JOIN sys_menu m
    WHERE r.deleted = 0 AND m.deleted = 0 AND (
        (r.code = 'ROOT' AND r.tenant_id = 1)
        OR (r.code = 'TENANT_ADMIN' AND (
            m.perm LIKE 'biz:%' OR m.perm LIKE 'system:user:%'
            OR m.perm LIKE 'system:role:%' OR m.perm LIKE 'system:dept:%'))
        OR (r.code = 'STORE_MANAGER' AND m.perm IN (
          'system:user:list',
          'system:user:view',
          'system:user:add',
          'system:user:edit',
          'system:user:delete',
          'system:user:password',
          'system:user:status',
          'system:dept:list',
          'system:dept:view',
          'system:dept:add',
          'system:dept:edit',
          'biz:store:list',
          'biz:store:view',
          'biz:store:edit',
          'biz:member:list',
          'biz:member:view',
          'biz:member:add',
          'biz:member:edit',
          'biz:member:delete',
          'biz:member:tag',
          'biz:memberBalance:adjust',
          'biz:memberBalance:log',
          'biz:memberPoint:adjust',
          'biz:memberPoint:log',
          'biz:memberLevel:list',
          'biz:memberLevel:view',
          'biz:memberLevel:add',
          'biz:memberLevel:edit',
          'biz:memberLevel:delete',
          'biz:memberTag:list',
          'biz:memberTag:view',
          'biz:memberTag:add',
          'biz:memberTag:edit',
          'biz:memberTag:delete',
          'biz:serviceCategory:list',
          'biz:serviceCategory:view',
          'biz:serviceCategory:add',
          'biz:serviceCategory:edit',
          'biz:serviceCategory:delete',
          'biz:serviceItem:list',
          'biz:serviceItem:view',
          'biz:serviceItem:add',
          'biz:serviceItem:edit',
          'biz:serviceItem:delete',
          'biz:goodsCategory:list',
          'biz:goodsCategory:view',
          'biz:goodsCategory:add',
          'biz:goodsCategory:edit',
          'biz:goodsCategory:delete',
          'biz:goods:list',
          'biz:goods:view',
          'biz:goods:add',
          'biz:goods:edit',
          'biz:goods:delete',
          'biz:order:list',
          'biz:order:view',
          'biz:order:add',
          'biz:order:pay',
          'biz:order:cancel',
          'biz:order:refund',
          'biz:order:staff-edit',
          'biz:recharge:list',
          'biz:recharge:view',
          'biz:recharge:add',
          'biz:recharge:refund',
          'biz:rechargeActivity:list',
          'biz:rechargeActivity:view',
          'biz:rechargeActivity:add',
          'biz:rechargeActivity:edit',
          'biz:rechargeActivity:delete',
          'biz:memberSettings:list',
          'biz:finance:list',
          'biz:finance:settle',
          'biz:finance:export',
          'biz:report:list',
          'biz:pay:reconcile:view',
          'biz:pay:reconcile:import',
          'biz:pay:reconcile:confirm',
          'biz:douyin:list',
          'biz:douyin:verify',
          'biz:roster:list',
          'biz:agenda:list',
          'biz:agenda:book',
          'biz:myWork:list',
          'biz:commission:list',
          'biz:commission:confirm',
          'biz:douyin:cancel',
          'biz:douyin:settle',
          'biz:douyin:bind',
          'biz:agenda:shift'))
        OR (r.code = 'STORE_STAFF' AND m.perm IN (
          'biz:store:list',
          'biz:store:view',
          'biz:member:list',
          'biz:member:view',
          'biz:member:add',
          'biz:member:edit',
          'biz:member:tag',
          'biz:memberBalance:log',
          'biz:memberPoint:log',
          'biz:serviceCategory:list',
          'biz:serviceCategory:view',
          'biz:serviceItem:list',
          'biz:serviceItem:view',
          'biz:goodsCategory:list',
          'biz:goodsCategory:view',
          'biz:goods:list',
          'biz:goods:view',
          'biz:order:list',
          'biz:order:view',
          'biz:order:add',
          'biz:order:pay',
          'biz:recharge:list',
          'biz:recharge:view',
          'biz:douyin:list',
          'biz:douyin:verify',
          'biz:roster:list',
          'biz:agenda:list',
          'biz:agenda:book',
          'biz:myWork:list',
          'biz:commission:list'))
    )
    UNION
    SELECT s.role_id, parent.id FROM selected s
    JOIN sys_menu child ON child.id = s.menu_id
    JOIN sys_menu parent ON parent.id = child.parent_id AND parent.deleted = 0
)
INSERT INTO sys_role_menu(role_id, menu_id, type)
SELECT role_id, menu_id, 1 FROM selected
ON CONFLICT (role_id, menu_id, type) DO NOTHING;
-- @preset-role-menus-end

COMMIT;
