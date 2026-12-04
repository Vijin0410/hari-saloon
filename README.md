# hair-salon

理发店管理系统（单体多模块），依赖外部底层包 `wj-framework`。

文档入口：[当前文档索引](docs/README.md) · [实施状态与待办](docs/hair-salon-implementation-plan.md) · [交易验收说明](docs/business-verification.md) · [已完成工作摘要](docs/archive/completed-work-2026.md)。

## 模块

```text
hair-salon/
├── hair-salon-boot      # 启动模块（唯一 main）
├── hair-salon-system    # 用户 / 角色 / 菜单 / 部门 / 字典
├── hair-salon-auth      # 登录 / 当前用户
└── hair-salon-service   # 业务（会员、门店、充值消费等）
```

| 模块 | 职责 |
|------|------|
| **boot** | 启动、yml、打包、schema/data |
| **system** | 系统管理：用户/角色/菜单/部门/字典 + Redis 缓存 |
| **auth** | 认证接口（登录灌入 roles/perms） |
| **service** | 业务功能（不是微服务，只是业务模块名） |

命名说明：业务模块用 `service`，避免 `biz`；也不同于整个「管理端应用」常叫的 admin。

## 前置

1. JDK 17+
2. 本地已 `mvn install` 安装 `wj-framework`（`1.0.0-SNAPSHOT`）

```bash
cd ../wj-framework
mvn clean install -DskipTests
```

## 环境依赖

| 组件 | 说明 |
|------|------|
| JDK 17+ | 编译运行 |
| PostgreSQL | 库名 `hair_salon`（需先创建） |
| Redis | localhost:6379，密码见 yml |
| MinIO | 对象存储；本地 Docker 见 `../wj-framework/docs/minio-deploy.md`（API 9000 / 控制台 9001） |
| wj-framework | 本地 `mvn install`（含 `common-minio`） |

## 启动

```bash
# 1. 创建数据库（仅一次）
# CREATE DATABASE hair_salon;

# 2. 初始化系统数据（完整结构与默认系统数据，无需补跑历史迁移）
psql -X -v ON_ERROR_STOP=1 -U postgres -d hair_salon -f hair-salon-boot/src/main/resources/schema.sql
psql -X -v ON_ERROR_STOP=1 -U postgres -d hair_salon -f hair-salon-boot/src/main/resources/init_data.sql

# 3. 编译
cd hair-salon
mvn clean package -DskipTests

# 4. 运行
java -jar hair-salon-boot/target/hair-salon-boot-1.0.0-SNAPSHOT.jar
```

或 IDE 运行 `com.wangjin.salon.HairSalonApplication`。

主配置文件为 `hair-salon-boot/src/main/resources/application.yml`
项目使用多环境配置，PostgreSQL与Redis 配置位于 application-{active}.yml（active 为 home 或 company）。
启动时通过 spring.profiles.active 指定环境
接口文档访问：http://localhost:8080/doc.html

## 默认账号

| 用户名 | 密码 |
|--------|------|
| admin（系统租户 default） | 使用部署时约定的系统管理员强密码；脚本仅存 BCrypt 哈希 |

系统管理员与新建用户首次登录均须改密。开通租户管理员/新增用户未指定密码时，初始密码为 `default_password`（可通过 `wj.salon.default-password` 覆盖）。重复运行种子不会重置已有用户的密码。

## 系统管理 API（P0）

| 模块 | 前缀 | 说明 |
|------|------|------|
| 文件 | `/api/v1/files` | MinIO 上传/删除/公有 URL/预签名；需登录；表存 `objectKey` |
| 租户 | `/api/v1/tenants` | 租户主数据 CRUD/下拉（全局表，无行级租户过滤） |
| 用户 | `/api/v1/users` | 分页/CRUD/改密/启停/`/me`；分页支持 `@QueryDict` |
| 角色 | `/api/v1/roles` | 分页/CRUD/分配菜单 `/menus/{roleId}/{type}` |
| 菜单 | `/api/v1/menus` | 树/下拉/路由 `/routes`/CRUD |
| 部门 | `/api/v1/dept` | 树/下拉/CRUD |
| 字典 | `/api/v1/dict` | 字典项 + 类型 CRUD；`/options?typeCode=` |

字典翻译：VO 字段标 `@Dict(dictCode="gender")`，Controller 方法标 `@QueryDict`，返回附加 `xxx_text` / `xxx_name`（实现在 `wj-framework` common-web）。

## 多租户与数据权限

| 能力 | 实现 |
|------|------|
| 租户主数据 | 表 `sys_tenant`，接口 `/api/v1/tenants`；默认租户 id=1 / code=`default` |
| 租户隔离 | MP `TenantLine` 自动拼 `tenant_id`；`sys_tenant` 在 ignore-tables |
| 数据权限 | Mapper 方法标 `@DataPermission`；按角色 `data_scope` 拼 WHERE |
| **管理员全量** | 角色编码 `ROOT` **或** `data_scope=1(ALL)` → **不加数据权限条件**（仍受租户隔离，即本店全量） |
| JWT | 写入 `tenantId` / `roles` / `dataScope` / `dataScopeDeptIds` |

配置：`wj.mybatis.tenant-enabled` / `data-permission-enabled` / `ignore-tables`。

示例（用户分页已标注）：

```java
@DataPermission(deptColumn = "dept_id", userColumn = "create_by", tableAlias = "u")
Page<UserBO> getUserPage(...);
```

业务表需继承 `BaseTenantEntity` 并有 `tenant_id` 列；列表要按部门/本人过滤时再加 `@DataPermission`。

## 接口示例

```bash
# 登录（JWT 含 roles / permissions）
curl -s -X POST http://localhost:8080/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"<系统管理员初始密码>"}'

# 当前用户
curl -s http://localhost:8080/auth/me \
  -H "Authorization: Bearer <token>"

# 用户分页（带字典翻译）
curl -s "http://localhost:8080/api/v1/users/page?pageNum=1&pageSize=10" \
  -H "Authorization: Bearer <token>"

# 字典下拉
curl -s "http://localhost:8080/api/v1/dict/options?typeCode=gender" \
  -H "Authorization: Bearer <token>"

# 业务 ping
curl -s http://localhost:8080/api/ping \
  -H "Authorization: Bearer <token>"
```

## SQL

- `hair-salon-boot/src/main/resources/schema.sql`：当前版本完整结构，包含后续 ALTER、索引、约束与中文注释。
- `init_data.sql`：生产新部署的默认系统数据，仅含系统租户、ROOT 管理员、全部菜单/按钮、通用字典和会员等级/标签开通模板；不创建示例营业门店或开发租户。
- `data.sql`：开发环境汇总种子，包含上述系统数据和明确标记的开发租户、门店及示例业务资料；生产环境不执行。
- `sql/update.sql`：2026-12-04 起，已有测试库所需新增增量 SQL 的统一入口；按日期追加结构/数据升级，每段说明用途、影响及前置条件，不再为每项需求新建迁移文件。
- 新建正式租户由代码创建管理员、租户管理员/店长/员工角色及对应菜单，可选创建初始门店、复制会员等级/标签和勾选的字典。服务/商品、分类及充值活动由租户按经营需要维护。
- `spring.sql.init.mode=never` 保留手工部署；如临时启用 `always`，默认也读取 `init_data.sql` 且遇错终止。

生产新库只需执行：

```bash
psql -X -v ON_ERROR_STOP=1 -U postgres -d hair_salon -f hair-salon-boot/src/main/resources/schema.sql
psql -X -v ON_ERROR_STOP=1 -U postgres -d hair_salon -f hair-salon-boot/src/main/resources/init_data.sql
```

开发空库使用 `schema.sql → data.sql`。已有环境从 `sql/update.sql` 中按日期、前置条件执行尚未应用的区块；已提交的历史 `sql/migrate-*.sql` 保留追溯，缺失旧基础结构时仍须先补齐适用的历史迁移。初始化文件不重置已有密码或覆盖人工授权，不用重新灌种子替代存量升级。

本轮待执行的收银金额字段注释与订单提成资格快照已合并到 `sql/update.sql` 的 `2026-12-04` 区块，原两个独立脚本已移除。现有测试库具备其前置结构时，可执行：

```bash
psql -X -v ON_ERROR_STOP=1 --single-transaction -U postgres -d hair_salon -f sql/update.sql
```

每次新增需测试库执行的 SQL 都追加到该文件，中文注释须含 `YYYY-MM-DD` 日期；已交付区块不覆盖，修正另加日期区块。整理脚本不等于已经更新测试库，实际执行状态另行记录。

后续开发必须同步汇总：DDL/ALTER 写入 `schema.sql`，菜单、字典等种子写入 `data.sql`；开发专用数据放在 `-- @development-begin` / `-- @development-end` 内。角色默认权限维护 `PresetRoleMenus.java`，按权限标识选择并自动补齐父目录，随后生成生产种子：

```bash
python scripts/sync_init_data.py
python scripts/sync_init_data.py --check
```

`init_data.sql` 为生成文件，应提交到仓库供部署直接执行。维护 `sql/update.sql` 不能替代上述完整文件同步；没有种子变更时，校验 `data.sql/init_data.sql` 一致即可。`BootstrapDataIntegrationTest` 验证空库初始化、重复执行、开发数据归属、三类角色菜单和真实租户开通；设置 `SALON_TEST_DB_URL/USER/PASSWORD` 后运行 `mvn -pl hair-salon-service -am test`，只操作随机临时 schema。

## 依赖关系

```text
hair-salon-boot
  ├── hair-salon-auth
  │     └── hair-salon-system
  │           └── wj-starter-boot（wj-framework）
  └── hair-salon-service
        └── hair-salon-system
```
