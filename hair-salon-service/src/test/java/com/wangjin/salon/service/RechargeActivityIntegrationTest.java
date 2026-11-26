package com.wangjin.salon.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.wangjin.common.mybatis.config.MybatisPlusConfig;
import com.wangjin.common.security.context.LoginUser;
import com.wangjin.common.security.context.UserContext;
import com.wangjin.salon.service.converter.RechargeActivityConverterImpl;
import com.wangjin.salon.service.mapper.SalonRechargeActivityVersionMapper;
import com.wangjin.salon.service.model.entity.SalonRechargeActivity;
import com.wangjin.salon.service.model.entity.SalonRechargeActivityVersion;
import com.wangjin.salon.service.model.form.RechargeActivityForm;
import com.wangjin.salon.service.service.RechargeActivityService;
import com.wangjin.salon.service.service.SalonStorePermissionService;
import com.wangjin.salon.service.service.impl.RechargeActivityServiceImpl;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.Set;
import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertThrows;

/**
 * 充值活动版本与门店范围的真实 PostgreSQL 回归。
 * <p>
 * 每次使用临时 schema，测试结束后清理；没有数据库环境变量时跳过，不能当作已通过。
 */
public class RechargeActivityIntegrationTest {

    private static AnnotationConfigApplicationContext context;
    private static JdbcTemplate jdbc;
    private static String schema;
    private static String url;

    private RechargeActivityService service;
    private SalonRechargeActivityVersionMapper versionMapper;

    @Configuration
    @Import({MybatisPlusConfig.class, RechargeActivityServiceImpl.class,
            RechargeActivityConverterImpl.class, SalonStorePermissionService.class})
    @MapperScan("com.wangjin.salon.service.mapper")
    static class Config {
        @Bean
        DataSource dataSource() {
            return new DriverManagerDataSource(url, System.getenv("SALON_TEST_DB_USER"),
                    System.getenv("SALON_TEST_DB_PASSWORD"));
        }

        @Bean
        SqlSessionFactory sqlSessionFactory(DataSource dataSource, GlobalConfig globalConfig,
                                            MybatisPlusInterceptor interceptor) throws Exception {
            MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
            factory.setDataSource(dataSource);
            factory.setGlobalConfig(globalConfig);
            factory.setPlugins(interceptor);
            MybatisConfiguration configuration = new MybatisConfiguration();
            configuration.setMapUnderscoreToCamelCase(true);
            factory.setConfiguration(configuration);
            factory.setMapperLocations(new PathMatchingResourcePatternResolver()
                    .getResources("classpath*:/mapper/**/*.xml"));
            return factory.getObject();
        }

        @Bean
        PlatformTransactionManager transactionManager(DataSource dataSource) {
            return new DataSourceTransactionManager(dataSource);
        }
    }

    @BeforeClass
    public static void start() throws Exception {
        Assume.assumeNotNull(System.getenv("SALON_TEST_DB_URL"));
        String baseUrl = System.getenv("SALON_TEST_DB_URL");
        schema = "recharge_activity_test_" + UUID.randomUUID().toString().replace("-", "");
        url = baseUrl + (baseUrl.contains("?") ? "&" : "?") + "currentSchema=" + schema;
        try (Connection connection = DriverManager.getConnection(baseUrl,
                System.getenv("SALON_TEST_DB_USER"), System.getenv("SALON_TEST_DB_PASSWORD"));
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + schema);
            statement.execute("SET search_path TO " + schema);
            statement.execute(Files.readString(Path.of("../hair-salon-boot/src/main/resources/schema.sql")));
            statement.execute(Files.readString(Path.of("../sql/migrate-activity-versioning.sql")));
        }
        context = new AnnotationConfigApplicationContext(Config.class);
        jdbc = new JdbcTemplate(context.getBean(DataSource.class));
    }

    @AfterClass
    public static void stop() throws Exception {
        if (context != null) {
            context.close();
        }
        if (schema != null) {
            try (Connection connection = DriverManager.getConnection(System.getenv("SALON_TEST_DB_URL"),
                    System.getenv("SALON_TEST_DB_USER"), System.getenv("SALON_TEST_DB_PASSWORD"));
                 Statement statement = connection.createStatement()) {
                statement.execute("DROP SCHEMA " + schema + " CASCADE");
            }
        }
        UserContext.clear();
    }

    @Before
    public void seed() {
        login(1L, "TENANT_ADMIN");
        jdbc.execute("TRUNCATE salon_recharge_activity_version,salon_recharge_activity,salon_store_user,salon_store,salon_recharge_order");
        jdbc.update("INSERT INTO salon_store(id,tenant_id,name,create_by) VALUES(1,1,'授权店',99),(2,1,'其他店',99),(3,2,'其他租户店',99)");
        jdbc.update("INSERT INTO salon_store_user(id,tenant_id,store_id,user_id) VALUES(1,1,1,5)");
        service = context.getBean(RechargeActivityService.class);
        versionMapper = context.getBean(SalonRechargeActivityVersionMapper.class);
    }

    @Test
    public void draftPublishCreatesVersionSnapshotAndDisableLeavesRechargeSnapshotUntouched() {
        Long id = service.save(fixed("固定活动", "100", 1L));
        SalonRechargeActivity draft = service.getById(id);
        assertEquals(SalonRechargeActivity.PUBLISH_STATUS_DRAFT, draft.getPublishStatus());
        assertEquals(Integer.valueOf(1), draft.getVersionNo());

        assertTrue(service.publish(id));
        SalonRechargeActivity published = service.getById(id);
        assertEquals(SalonRechargeActivity.PUBLISH_STATUS_PUBLISHED, published.getPublishStatus());
        assertNotNull(published.getVersionNo());
        SalonRechargeActivityVersion version = versionMapper.selectOne(
                Wrappers.<SalonRechargeActivityVersion>lambdaQuery()
                        .eq(SalonRechargeActivityVersion::getActivityId, id)
                        .eq(SalonRechargeActivityVersion::getVersionNo, published.getVersionNo()));
        assertNotNull(version);
        String versionSnapshot = version.getRuleSnapshot();
        assertNotNull(versionSnapshot);
        assertTrue(versionSnapshot.contains("\"giftMode\":\"FIXED\""));
        assertTrue(service.publish(id));
        assertEquals(1L, jdbc.queryForObject(
                "SELECT count(*) FROM salon_recharge_activity_version WHERE activity_id=?", Long.class, id).longValue());
        assertEquals(published.getVersionNo(), service.getById(id).getVersionNo());

        jdbc.update("INSERT INTO salon_recharge_order(id,tenant_id,store_id,recharge_no,member_id,activity_id,"
                        + "activity_version_no,activity_snapshot,principal_amount,gift_amount,gift_source,pay_method,status) "
                        + "VALUES(70001,1,1,'RC70001',90001,?,?,?,100,10,1,1,1)",
                id, published.getVersionNo(), versionSnapshot);
        service.disable(id);
        SalonRechargeActivity disabled = service.getById(id);
        assertEquals(SalonRechargeActivity.PUBLISH_STATUS_DISABLED, disabled.getPublishStatus());
        assertEquals(published.getVersionNo(), disabled.getVersionNo());
        assertEquals(versionSnapshot, jdbc.queryForObject(
                "SELECT rule_snapshot FROM salon_recharge_activity_version WHERE activity_id=? AND version_no=?",
                String.class, id, published.getVersionNo()));
        assertEquals(versionSnapshot, jdbc.queryForObject(
                "SELECT activity_snapshot FROM salon_recharge_order WHERE id=70001", String.class));
    }

    @Test
    public void publishedActivityCannotBeUpdated() {
        Long id = service.save(fixed("不可修改", "200", 1L));
        service.publish(id);
        RechargeActivityForm changed = fixed("尝试修改", "200", 1L);
        assertThrows(RuntimeException.class, () -> service.update(id, changed));
        assertEquals("不可修改", service.getById(id).getName());
    }

    @Test
    public void sameThresholdAndOverlappingStoreIsRejectedOnPublish() {
        Long first = service.save(fixed("第一档", "300", 1L));
        service.publish(first);
        Long second = service.save(fixed("重复门槛", "300", 1L));
        assertThrows(RuntimeException.class, () -> service.publish(second));
        assertEquals(SalonRechargeActivity.PUBLISH_STATUS_DRAFT, service.getById(second).getPublishStatus());
    }

    @Test
    public void fixedAndRateGiftFieldsCannotBeMixed() {
        RechargeActivityForm fixedWithRate = fixed("固定混比例", "400", 1L);
        fixedWithRate.setGiftRate(new BigDecimal("0.10"));
        assertThrows(RuntimeException.class, () -> service.save(fixedWithRate));

        RechargeActivityForm rateWithFixed = fixed("比例混固定", "500", 1L);
        rateWithFixed.setGiftMode("RATE");
        rateWithFixed.setGiftAmount(new BigDecimal("10"));
        rateWithFixed.setGiftRate(new BigDecimal("0.10"));
        assertThrows(RuntimeException.class, () -> service.save(rateWithFixed));
    }

    @Test
    public void specifiedStoreScopeControlsMatching() {
        Long id = service.save(fixed("仅授权店", "600", 1L));
        service.publish(id);
        assertNotNull(service.matchBest(new BigDecimal("600"), 1L));
        assertNull(service.matchBest(new BigDecimal("600"), 2L));
    }

    @Test
    public void storeManagerCannotConfigureActivityOutsideOwnStoreScope() {
        login(1L, "STORE_MANAGER");
        RechargeActivityForm form = fixed("越权门店", "700", 2L);
        assertThrows(RuntimeException.class, () -> service.save(form));
        assertEquals(0L, jdbc.queryForObject("SELECT count(*) FROM salon_recharge_activity", Long.class).longValue());
    }

    @Test
    public void storeManagerCannotTakeOverOrOperateAnExistingOutOfScopeActivity() {
        RechargeActivityForm tenantWide = fixed("租户通用", "800", 1L);
        tenantWide.setAllowedStoreIds(null);
        Long tenantWideId = service.save(tenantWide);
        Long otherStoreId = service.save(fixed("其他门店活动", "900", 2L));
        RechargeActivityForm bothStores = fixed("混合门店活动", "1000", 1L);
        bothStores.setAllowedStoreIds("[1,2]");
        Long bothStoresId = service.save(bothStores);

        login(1L, "STORE_MANAGER");
        for (Long id : new Long[]{tenantWideId, otherStoreId, bothStoresId}) {
            RechargeActivityForm takeover = fixed("试图改为授权店", "1100", 1L);
            assertThrows(RuntimeException.class, () -> service.getForm(id));
            assertThrows(RuntimeException.class, () -> service.update(id, takeover));
            assertThrows(RuntimeException.class, () -> service.publish(id));
            assertThrows(RuntimeException.class, () -> service.disable(id));
            assertThrows(RuntimeException.class, () -> service.delete(id.toString()));
        }
        assertEquals(3L, jdbc.queryForObject(
                "SELECT count(*) FROM salon_recharge_activity WHERE deleted=0 AND publish_status='DRAFT'", Long.class).longValue());

        Long permittedId = service.save(fixed("仅自己门店", "1200", 1L));
        assertNotNull(service.getForm(permittedId));
        assertTrue(service.publish(permittedId));
        assertTrue(service.disable(permittedId));
    }

    private RechargeActivityForm fixed(String name, String threshold, Long storeId) {
        RechargeActivityForm form = new RechargeActivityForm();
        form.setName(name);
        form.setThresholdAmount(new BigDecimal(threshold));
        form.setGiftMode("FIXED");
        form.setGiftAmount(new BigDecimal("10"));
        form.setFreezeMode("NONE");
        form.setStatus(0);
        form.setSort(1);
        form.setAllowedStoreIds("[" + storeId + "]");
        return form;
    }

    private static void login(long tenantId, String role) {
        UserContext.set(LoginUser.builder().userId(5L).tenantId(tenantId).roles(Set.of(role)).build());
    }
}
