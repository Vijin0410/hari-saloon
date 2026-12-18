package com.wangjin.salon.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.wangjin.common.minio.service.MinioService;
import com.wangjin.common.mybatis.config.MybatisProperties;
import com.wangjin.common.mybatis.handler.MyMetaObjectHandler;
import com.wangjin.common.mybatis.handler.WjTenantLineHandler;
import com.wangjin.common.redis.service.RedisService;
import com.wangjin.common.security.context.LoginUser;
import com.wangjin.common.security.context.TenantContext;
import com.wangjin.common.security.context.UserContext;
import com.wangjin.salon.service.converter.*;
import com.wangjin.salon.service.service.impl.*;
import com.wangjin.salon.system.cache.SystemCacheService;
import com.wangjin.salon.system.config.SalonProperties;
import com.wangjin.salon.system.constant.PresetRoleMenus;
import com.wangjin.salon.system.constant.RoleCodes;
import com.wangjin.salon.system.converter.*;
import com.wangjin.salon.system.mapper.SysMenuMapper;
import com.wangjin.salon.system.model.bo.InitialStoreInfo;
import com.wangjin.salon.system.model.entity.SysMenu;
import com.wangjin.salon.system.model.form.TenantForm;
import com.wangjin.salon.system.model.form.UserForm;
import com.wangjin.salon.system.service.*;
import com.wangjin.salon.system.service.impl.*;
import com.wangjin.salon.system.util.TenantContextRunner;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.*;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.*;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import javax.sql.DataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.util.*;
import java.util.stream.Collectors;
import java.util.regex.Pattern;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/** 空库部署和租户开通真实 PostgreSQL 回归；外部缓存/文件服务用桩，数据库仅写临时 schema。 */
public class BootstrapDataIntegrationTest {
    private static AnnotationConfigApplicationContext context;
    private static JdbcTemplate jdbc;
    private static String schema;
    private static String url;
    private static final Path RESOURCES = Path.of("../hair-salon-boot/src/main/resources");

    @Configuration
    @EnableTransactionManagement
    @Import({SysTenantServiceImpl.class, SysUserServiceImpl.class, SysRoleServiceImpl.class,
            SysRoleMenuServiceImpl.class, SysUserRoleServiceImpl.class, SysMenuServiceImpl.class,
            SysDictServiceImpl.class, SalonMemberPortImpl.class, SalonStorePortImpl.class,
            MemberLevelServiceImpl.class, MemberTagServiceImpl.class,
            TenantConverterImpl.class, UserConverterImpl.class, RoleConverterImpl.class,
            MenuConverterImpl.class, DictConverterImpl.class, MemberLevelConverterImpl.class, MemberTagConverterImpl.class})
    @MapperScan({"com.wangjin.salon.system.mapper", "com.wangjin.salon.service.mapper"})
    static class Config {
        @Bean DataSource dataSource() {
            return new DriverManagerDataSource(url, System.getenv("SALON_TEST_DB_USER"), System.getenv("SALON_TEST_DB_PASSWORD"));
        }
        @Bean SqlSessionFactory sqlSessionFactory(DataSource dataSource) throws Exception {
            MybatisProperties properties = new MybatisProperties();
            properties.setIgnoreTables(List.of("sys_tenant", "sys_user_role", "sys_role_menu", "sys_menu", "sys_dict", "sys_dict_type"));
            MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
            interceptor.addInnerInterceptor(new TenantLineInnerInterceptor(new WjTenantLineHandler(properties)));
            GlobalConfig global = new GlobalConfig();
            global.setMetaObjectHandler(new MyMetaObjectHandler());
            MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
            factory.setDataSource(dataSource);
            factory.setGlobalConfig(global);
            factory.setPlugins(interceptor);
            MybatisConfiguration configuration = new MybatisConfiguration();
            configuration.setMapUnderscoreToCamelCase(true);
            factory.setConfiguration(configuration);
            factory.setMapperLocations(new PathMatchingResourcePatternResolver().getResources("classpath*:/mapper/**/*.xml"));
            return factory.getObject();
        }
        @Bean PlatformTransactionManager transactionManager(DataSource dataSource) { return new DataSourceTransactionManager(dataSource); }
        @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }
        @Bean SalonProperties salonProperties() { return new SalonProperties(); }
        @Bean SysDeptService deptService() { return mock(SysDeptService.class); }
        @Bean SystemCacheService cacheService() { return mock(SystemCacheService.class); }
        @Bean RedisService redisService() { return mock(RedisService.class); }
        @Bean MinioService minioService() { return mock(MinioService.class); }
    }

    @BeforeClass public static void start() throws Exception {
        Assume.assumeNotNull(System.getenv("SALON_TEST_DB_URL"));
        String base = System.getenv("SALON_TEST_DB_URL");
        schema = "bootstrap_test_" + UUID.randomUUID().toString().replace("-", "");
        url = base + (base.contains("?") ? "&" : "?") + "currentSchema=" + schema;
        try (Connection c = DriverManager.getConnection(base, System.getenv("SALON_TEST_DB_USER"), System.getenv("SALON_TEST_DB_PASSWORD"));
             Statement s = c.createStatement()) {
            s.execute("CREATE SCHEMA " + schema);
            s.execute("SET search_path TO " + schema);
            s.execute(Files.readString(RESOURCES.resolve("schema.sql")));
        }
        context = new AnnotationConfigApplicationContext(Config.class);
        jdbc = new JdbcTemplate(context.getBean(DataSource.class));
    }

    @Before public void reset() throws Exception {
        UserContext.clear(); TenantContext.clear();
        List<String> tables = jdbc.queryForList("SELECT tablename FROM pg_tables WHERE schemaname=?", String.class, schema);
        jdbc.execute("TRUNCATE " + tables.stream().map(t -> schema + ".\"" + t + "\"").collect(Collectors.joining(",")));
        execute("init_data.sql");
        UserContext.set(LoginUser.builder().userId(1L).tenantId(1L).roles(Set.of("ROOT")).build());
    }

    @AfterClass public static void stop() throws Exception {
        UserContext.clear(); TenantContext.clear();
        if (context != null) context.close();
        if (schema != null) try (Connection c = DriverManager.getConnection(System.getenv("SALON_TEST_DB_URL"),
                System.getenv("SALON_TEST_DB_USER"), System.getenv("SALON_TEST_DB_PASSWORD")); Statement s = c.createStatement()) {
            s.execute("DROP SCHEMA " + schema + " CASCADE");
        }
    }

    @Test public void productionSeedContainsOnlySystemAndRootOwnsEveryMenu() {
        assertEquals(1, count("sys_tenant")); assertEquals(1, count("sys_user")); assertEquals(1, count("sys_role"));
        assertEquals(count("sys_menu"), count("sys_role_menu"));
        assertEquals(0, count("salon_store")); assertEquals(0, count("salon_service")); assertEquals(0, count("salon_recharge_activity"));
        assertEquals(6, count("salon_member_level")); assertEquals(6, count("salon_member_tag"));
        assertEquals(11, count("sys_dict_type")); assertEquals(58, count("sys_dict"));
        assertTrue(jdbc.queryForObject("SELECT password FROM sys_user WHERE id=1", String.class).startsWith("$2a$"));
        String suppliedPassword = System.getenv("SALON_TEST_SYSTEM_PASSWORD");
        if (suppliedPassword != null) {
            assertTrue(context.getBean(PasswordEncoder.class).matches(suppliedPassword,
                    jdbc.queryForObject("SELECT password FROM sys_user WHERE id=1", String.class)));
        }
        assertNull(jdbc.queryForObject("SELECT last_password_change_time FROM sys_user WHERE id=1", Timestamp.class));
        assertEquals(0, jdbc.queryForObject("SELECT points_enabled FROM sys_tenant WHERE id=1", Integer.class).intValue());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM sys_menu m WHERE m.parent_id<>0 AND NOT EXISTS(SELECT 1 FROM sys_menu p WHERE p.id=m.parent_id)", Integer.class).intValue());
    }

    @Test public void scriptsCanBeRepeatedWithoutResettingPasswordsOrDuplicatingData() throws Exception {
        String changed = context.getBean(PasswordEncoder.class).encode("changed-in-test");
        jdbc.update("UPDATE sys_user SET password=?,last_password_change_time=CURRENT_TIMESTAMP WHERE id=1", changed);
        execute("schema.sql"); execute("init_data.sql"); execute("init_data.sql");
        assertEquals(changed, jdbc.queryForObject("SELECT password FROM sys_user WHERE id=1", String.class));
        assertEquals(1, count("sys_user")); assertEquals(count("sys_menu"), count("sys_role_menu"));
        assertEquals(58, count("sys_dict"));
    }

    @Test public void tenantProvisionCreatesThreeRolesAndCompleteMenusAndCopiesTemplates() {
        TenantForm form = tenant("brand");
        form.setStore(new InitialStoreInfo("初始门店", "HQ", null, null));
        form.setSyncDictTypes(List.of("gender", "status", "pay_method"));
        context.getBean(SysTenantService.class).saveTenant(form);
        long tenantId = jdbc.queryForObject("SELECT id FROM sys_tenant WHERE code='brand'", Long.class);
        assertEquals(3, jdbc.queryForObject("SELECT count(*) FROM sys_role WHERE tenant_id=?", Integer.class, tenantId).intValue());
        List<SysMenu> menus = context.getBean(SysMenuMapper.class).selectList(null);
        for (RoleCodes code : List.of(RoleCodes.TENANT_ADMIN, RoleCodes.STORE_MANAGER, RoleCodes.STORE_STAFF)) {
            long roleId = jdbc.queryForObject("SELECT id FROM sys_role WHERE tenant_id=? AND code=?", Long.class, tenantId, code.getCode());
            Set<Long> actual = new HashSet<>(jdbc.queryForList("SELECT menu_id FROM sys_role_menu WHERE role_id=?", Long.class, roleId));
            assertEquals(new HashSet<>(PresetRoleMenus.resolve(code, menus)), actual);
            assertEquals(code == RoleCodes.STORE_STAFF ? 0 : 2, jdbc.queryForObject(
                    "SELECT count(*) FROM sys_role_menu rm JOIN sys_menu m ON rm.menu_id=m.id WHERE rm.role_id=? AND m.perm IN ('biz:douyin:bind','biz:douyin:settle')",
                    Integer.class, roleId).intValue());
        }
        String encoded = jdbc.queryForObject("SELECT password FROM sys_user WHERE tenant_id=?", String.class, tenantId);
        assertTrue(context.getBean(PasswordEncoder.class).matches("default_password", encoded));
        assertNull(jdbc.queryForObject("SELECT last_password_change_time FROM sys_user WHERE tenant_id=?", Timestamp.class, tenantId));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM salon_store_user su JOIN sys_user u ON u.id=su.user_id JOIN salon_store s ON s.id=su.store_id WHERE su.tenant_id=? AND u.tenant_id=su.tenant_id AND s.tenant_id=su.tenant_id", Integer.class, tenantId).intValue());
        assertEquals(6, jdbc.queryForObject("SELECT count(*) FROM salon_member_level WHERE tenant_id=?", Integer.class, tenantId).intValue());
        assertEquals(6, jdbc.queryForObject("SELECT count(*) FROM salon_member_tag WHERE tenant_id=?", Integer.class, tenantId).intValue());
        assertEquals(3, jdbc.queryForObject("SELECT count(*) FROM sys_dict_type WHERE tenant_id=?", Integer.class, tenantId).intValue());
        assertEquals("抖音团购", jdbc.queryForObject("SELECT name FROM sys_dict WHERE tenant_id=? AND type_code='pay_method' AND value='9'", String.class, tenantId));
        assertEquals(13, jdbc.queryForObject("SELECT count(*) FROM sys_dict WHERE tenant_id=?", Integer.class, tenantId).intValue());
        TenantContextRunner.run(tenantId, () -> {
            var auth = context.getBean(SysUserService.class).getUserAuthInfo("admin", tenantId);
            assertTrue(auth.getRoles().contains("TENANT_ADMIN"));
            assertTrue(auth.getPerms().contains("biz:order:pay"));
            assertTrue(auth.getPerms().contains("biz:commission:settle"));
            assertFalse(auth.getPerms().contains("system:tenant:add"));
            assertFalse(auth.getPerms().contains("system:menu:edit"));
            assertTrue(context.getBean(SysUserService.class).isPasswordResetRequired(auth.getLastPasswordChangeTime()));
        });
    }

    @Test public void optionalStoreCustomPasswordAndUserInitialPasswordAreRespected() {
        TenantForm form = tenant("nostore"); form.setAdminPassword("custom-password");
        context.getBean(SysTenantService.class).saveTenant(form);
        long tenantId = jdbc.queryForObject("SELECT id FROM sys_tenant WHERE code='nostore'", Long.class);
        assertEquals(0, count("salon_store"));
        assertTrue(context.getBean(PasswordEncoder.class).matches("custom-password",
                jdbc.queryForObject("SELECT password FROM sys_user WHERE tenant_id=?", String.class, tenantId)));
        TenantContextRunner.run(tenantId, () -> {
            UserForm user = new UserForm(); user.setUsername("employee"); user.setNickname("员工");
            user.setRoleIds(jdbc.queryForList("SELECT id FROM sys_role WHERE tenant_id=? AND code='STORE_STAFF'", Long.class, tenantId));
            context.getBean(SysUserService.class).saveUser(user);
        });
        assertTrue(context.getBean(PasswordEncoder.class).matches("default_password",
                jdbc.queryForObject("SELECT password FROM sys_user WHERE username='employee'", String.class)));
    }

    @Test public void developmentSeedHasNoOrphanTenantAndMatchesJavaRoleTemplate() throws Exception {
        execute("data.sql"); execute("data.sql");
        assertEquals(2, count("sys_tenant")); assertEquals(2, count("sys_user"));
        List<SysMenu> menus = context.getBean(SysMenuMapper.class).selectList(null);
        for (var role : jdbc.queryForList("SELECT id,code FROM sys_role")) {
            RoleCodes code = RoleCodes.valueOf((String)role.get("code"));
            assertEquals(new HashSet<>(PresetRoleMenus.resolve(code, menus)),
                    new HashSet<>(jdbc.queryForList("SELECT menu_id FROM sys_role_menu WHERE role_id=?", Long.class, role.get("id"))));
        }
        for (String table : List.of("sys_user", "sys_role", "salon_store", "salon_member_level", "salon_member_tag", "sys_dict", "sys_dict_type", "salon_service_category", "salon_goods_category", "salon_recharge_activity")) {
            assertEquals(table, 0, jdbc.queryForObject("SELECT count(*) FROM " + table + " d WHERE NOT EXISTS(SELECT 1 FROM sys_tenant t WHERE t.id=d.tenant_id)", Integer.class).intValue());
        }
    }

    @Test public void controllerPermissionsAreAllPresentInProductionSeed() throws Exception {
        Set<String> required = new TreeSet<>();
        Pattern authority = Pattern.compile("has(?:Any)?Authority\\(([^)]*)\\)");
        Pattern literal = Pattern.compile("'([^']+)'");
        for (String module : List.of("hair-salon-system", "hair-salon-service", "hair-salon-auth")) {
            try (var files = Files.walk(Path.of("../" + module + "/src/main/java"))) {
                for (Path file : files.filter(p -> p.toString().endsWith("Controller.java")).toList()) {
                    String source = Files.readString(file)
                            .replaceAll("(?s)/\\*.*?\\*/", "")
                            .replaceAll("(?m)//.*$", "");
                    var calls = authority.matcher(source);
                    while (calls.find()) {
                        var values = literal.matcher(calls.group(1));
                        while (values.find()) required.add(values.group(1));
                    }
                }
            }
        }
        assertFalse(required.isEmpty());
        required.removeAll(jdbc.queryForList("SELECT perm FROM sys_menu WHERE perm IS NOT NULL AND deleted=0", String.class));
        assertTrue("Controller权限缺少种子：" + required, required.isEmpty());
    }

    @Test public void mappedEntityColumnsAreAllPresentInConsolidatedSchema() {
        for (var table : TableInfoHelper.getTableInfos()) {
            if (!table.getEntityType().getName().startsWith("com.wangjin.salon.")) continue;
            Set<String> columns = new TreeSet<>();
            if (table.getKeyColumn() != null) columns.add(table.getKeyColumn());
            table.getFieldList().forEach(field -> columns.add(field.getColumn()));
            columns.removeAll(jdbc.queryForList("SELECT column_name FROM information_schema.columns WHERE table_schema=? AND table_name=?", String.class, schema, table.getTableName()));
            assertTrue(table.getTableName() + "缺少映射字段：" + columns, columns.isEmpty());
        }
    }

    private static void execute(String file) throws Exception {
        try (Connection c = context.getBean(DataSource.class).getConnection(); Statement s = c.createStatement()) {
            s.execute(Files.readString(RESOURCES.resolve(file)));
        }
    }
    private int count(String table) { return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class); }
    private TenantForm tenant(String code) {
        TenantForm form = new TenantForm(); form.setName("测试品牌" + code); form.setCode(code); return form;
    }
}
