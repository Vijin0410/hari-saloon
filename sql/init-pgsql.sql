-- 手工初始化（库 hair_salon 已创建后执行）
-- 生产新库只需执行 boot 模块下的 schema / init_data（无需补跑历史迁移）：
--   psql -X -v ON_ERROR_STOP=1 -U postgres -d hair_salon -f hair-salon-boot/src/main/resources/schema.sql
--   psql -X -v ON_ERROR_STOP=1 -U postgres -d hair_salon -f hair-salon-boot/src/main/resources/init_data.sql
-- 开发空库改为 schema / data；data.sql 包含开发租户和业务示例。
--
-- 或启动时将 application.yml 中 spring.sql.init.mode 临时改为 always

-- 以下为精简入口提示，完整 DDL 以 schema.sql 为准。
SELECT 'Please run schema.sql and init_data.sql under hair-salon-boot/src/main/resources' AS tip;
