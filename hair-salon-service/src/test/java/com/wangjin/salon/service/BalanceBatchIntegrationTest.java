package com.wangjin.salon.service;

import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.wangjin.common.mybatis.config.MybatisPlusConfig;
import com.wangjin.common.security.context.LoginUser;
import com.wangjin.common.security.context.UserContext;
import com.wangjin.salon.service.mapper.SalonBalanceAllocationMapper;
import com.wangjin.salon.service.mapper.SalonMemberBalanceBatchMapper;
import com.wangjin.salon.service.model.entity.SalonBalanceAllocation;
import com.wangjin.salon.service.model.entity.SalonMemberBalanceBatch;
import com.wangjin.salon.service.model.entity.SalonMemberBalance;
import com.wangjin.salon.service.model.entity.SalonOrder;
import com.wangjin.salon.service.model.entity.SalonOrderItem;
import com.wangjin.salon.service.model.entity.SalonRechargeOrder;
import com.wangjin.salon.service.service.MemberBalanceBatchService;
import com.wangjin.salon.service.service.MemberSettingsService;
import com.wangjin.salon.service.service.MoneyAllocation;
import com.wangjin.salon.service.service.impl.MemberAssetServiceImpl;
import com.wangjin.salon.service.service.impl.MemberBalanceBatchServiceImpl;
import com.wangjin.salon.service.service.impl.MemberSettingsServiceImpl;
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
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * 储值批次真实 PostgreSQL 回归。每次使用随机 schema，结束后删除，不接触开发库其他 schema。
 */
public class BalanceBatchIntegrationTest {
    private static AnnotationConfigApplicationContext context;
    private static String schema;
    private static String url;
    private static JdbcTemplate jdbc;
    private MemberBalanceBatchService batches;
    private SalonMemberBalanceBatchMapper batchMapper;
    private SalonBalanceAllocationMapper allocationMapper;

    @Configuration
    @Import({MybatisPlusConfig.class, MemberAssetServiceImpl.class, MemberBalanceBatchServiceImpl.class})
    @MapperScan("com.wangjin.salon.service.mapper")
    static class Config {
        @Bean DataSource dataSource() {
            return new DriverManagerDataSource(url, System.getenv("SALON_TEST_DB_USER"),
                    System.getenv("SALON_TEST_DB_PASSWORD"));
        }
        @Bean SqlSessionFactory sqlSessionFactory(DataSource dataSource, GlobalConfig globalConfig,
                                                   MybatisPlusInterceptor interceptor) throws Exception {
            MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
            factory.setDataSource(dataSource); factory.setGlobalConfig(globalConfig); factory.setPlugins(interceptor);
            var configuration = new com.baomidou.mybatisplus.core.MybatisConfiguration();
            configuration.setMapUnderscoreToCamelCase(true); factory.setConfiguration(configuration);
            factory.setMapperLocations(new PathMatchingResourcePatternResolver()
                    .getResources("classpath*:/mapper/**/*.xml"));
            return factory.getObject();
        }
        @Bean PlatformTransactionManager transactionManager(DataSource dataSource) {
            return new DataSourceTransactionManager(dataSource);
        }
        @Bean MemberSettingsService memberSettingsService() { return mock(MemberSettingsService.class); }
    }

    @BeforeClass
    public static void start() throws Exception {
        Assume.assumeNotNull(System.getenv("SALON_TEST_DB_URL"));
        String baseUrl = System.getenv("SALON_TEST_DB_URL");
        schema = "balance_batch_test_" + UUID.randomUUID().toString().replace("-", "");
        url = baseUrl + (baseUrl.contains("?") ? "&" : "?") + "currentSchema=" + schema;
        try (Connection connection = DriverManager.getConnection(baseUrl, System.getenv("SALON_TEST_DB_USER"),
                System.getenv("SALON_TEST_DB_PASSWORD")); Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + schema);
            statement.execute("SET search_path TO " + schema);
            String schemaSql = Files.readString(Path.of("../hair-salon-boot/src/main/resources/schema.sql"));
            statement.execute(schemaSql.substring(0, schemaSql.lastIndexOf("-- PostgreSQL；存量库升级")));
            statement.execute(Files.readString(Path.of("../sql/migrate-refund-points-toggle.sql")));
            statement.execute(Files.readString(Path.of("../sql/migrate-balance-batches.sql")));
        }
        context = new AnnotationConfigApplicationContext(Config.class);
        jdbc = new JdbcTemplate(context.getBean(DataSource.class));
    }

    @AfterClass
    public static void stop() throws Exception {
        if (context != null) context.close();
        if (schema != null) try (Connection connection = DriverManager.getConnection(System.getenv("SALON_TEST_DB_URL"),
                System.getenv("SALON_TEST_DB_USER"), System.getenv("SALON_TEST_DB_PASSWORD")); Statement statement = connection.createStatement()) {
            statement.execute("DROP SCHEMA " + schema + " CASCADE");
        }
        UserContext.clear();
    }

    @Before
    public void prepare() {
        login();
        jdbc.execute("TRUNCATE salon_order_line_settlement, salon_balance_allocation, salon_member_balance_batch, " +
                "salon_recharge_order, salon_order_item, salon_order, salon_member_balance_log, salon_member_balance, salon_member");
        jdbc.update("INSERT INTO salon_member(id,name,store_id,tenant_id,status,points) VALUES(10,'批次会员',1,1,1,0)");
        jdbc.update("INSERT INTO salon_member_balance(id,member_id,tenant_id,principal_balance,gift_balance,frozen_balance,version) VALUES(11,10,1,0,0,0,0)");
        batches = context.getBean(MemberBalanceBatchService.class);
        batchMapper = context.getBean(SalonMemberBalanceBatchMapper.class);
        allocationMapper = context.getBean(SalonBalanceAllocationMapper.class);
    }

    @Test
    public void rechargeConsumeRefundAndNetValueRemainBalanced() {
        createRecharge(1000, 200, null, 1000L);
        createOrder(2000L, 600, 3000L, SalonOrderItem.TYPE_SERVICE);
        batches.consumeOrder(10L, 2000L, money("600"), money("0"));
        SalonMemberBalanceBatch batch = oneBatch();
        assertMoney("500", batch.getPrincipalRemaining()); assertMoney("100", batch.getGiftRemaining());
        batches.confirmNetValue(1000L, money("994"));
        batches.refund(10L, 2000L, 3000L, money("300"));
        batch = oneBatch();
        assertMoney("750", batch.getPrincipalRemaining()); assertMoney("150", batch.getGiftRemaining());
        assertMoney("745.50", batch.getNetValueRemaining());
        SalonBalanceAllocation refund = allocationMapper.selectList(null).stream().filter(row -> "REFUND".equals(row.getDirection())).findFirst().orElseThrow();
        assertEquals(Long.valueOf(3001L), refund.getOrderItemId());
        assertMoney("248.50", refund.getNetValueAmount());
    }

    @Test
    public void frozenPrincipalCanBeUsedAndUnlockDoesNotCreateNetValue() {
        createRecharge(1000, 200, "{\"freezeMode\":\"DAYS\",\"freezeDays\":1}", 1100L,
                LocalDateTime.now());
        createOrder(2100L, 1000, 3100L, SalonOrderItem.TYPE_SERVICE);
        batches.consumeOrder(10L, 2100L, money("1000"), money("0"));
        batches.confirmNetValue(1100L, money("994"));
        assertMoney("0", oneBatch().getNetValueRemaining());
        assertEquals(1, batches.processDue(10L, LocalDateTime.now().plusDays(2)));
        assertMoney("200", oneBatch().getGiftRemaining()); assertMoney("0", oneBatch().getFrozenGiftRemaining());
        assertMoney("0", oneBatch().getNetValueRemaining());
    }

    @Test
    public void expiredGiftDoesNotExpirePrincipal() {
        createRecharge(100, 50, "{\"giftValidDays\":1}", 1200L, LocalDateTime.now().minusDays(3));
        SalonMemberBalanceBatch batch = oneBatch();
        assertEquals(1, batches.processDue(10L, LocalDateTime.now()));
        batch = oneBatch(); assertMoney("100", batch.getPrincipalRemaining()); assertMoney("0", batch.getGiftRemaining());
    }

    @Test
    public void giftOnlyServiceAndPrincipalOnlyGoodsRespectSnapshot() {
        createRecharge(100, 50, "{\"allowedItemTypes\":[1],\"giftIndependentUse\":1}", 1300L);
        createOrder(2200L, 100, 3200L, SalonOrderItem.TYPE_SERVICE, SalonOrderItem.TYPE_GOODS);
        batches.consumeOrder(10L, 2200L, money("100"), money("0"));
        List<SalonBalanceAllocation> allocations = allocationMapper.selectList(null).stream()
                .filter(row -> "CONSUME".equals(row.getDirection())).toList();
        assertMoney("16.67", allocations.stream().filter(a -> Long.valueOf(3201L).equals(a.getOrderItemId())).map(SalonBalanceAllocation::getGiftAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
        assertMoney("0", allocations.stream().filter(a -> Long.valueOf(3202L).equals(a.getOrderItemId())).map(SalonBalanceAllocation::getGiftAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    @Test
    public void centsAndConcurrentClaimsAreDeterministic() throws Exception {
        assertEquals(List.of(money("0.34"), money("0.33"), money("0.33")), MoneyAllocation.split(money("1"), List.of(money("1"), money("1"), money("1"))));
        createRecharge(100, 0, null, 1400L);
        createOrder(2300L, 60, 3300L, SalonOrderItem.TYPE_SERVICE);
        createOrder(2301L, 60, 3310L, SalonOrderItem.TYPE_SERVICE);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        List<Callable<Boolean>> tasks = List.of(() -> claim(2300L, 3301L), () -> claim(2301L, 3311L));
        List<Future<Boolean>> results = executor.invokeAll(tasks); executor.shutdown();
        int success = 0; for (Future<Boolean> result : results) if (result.get()) success++;
        assertEquals(1, success); assertMoney("40", oneBatch().getPrincipalRemaining());
    }

    @Test
    public void manualAdjustmentCreatesBatch() {
        batches.adjust(10L, 1, money("25"), "盘点补本金");
        SalonMemberBalanceBatch batch = batchMapper.selectList(null).stream().findFirst().orElseThrow();
        assertEquals("MANUAL", batch.getSourceType()); assertMoney("25", batch.getPrincipalRemaining());
        assertEquals("PENDING", batch.getFeeStatus()); assertEquals(null, batch.getNetValueRemaining());
    }

    private boolean claim(Long orderId, Long itemId) {
        login();
        try { batches.consume(10L, orderId, itemId, money("60")); return true; }
        catch (RuntimeException ignored) { return false; }
    }

    private void login() { UserContext.set(LoginUser.builder().userId(5L).tenantId(1L).roles(Set.of("TENANT_ADMIN")).build()); }

    private void createRecharge(int principal, int gift, String snapshot, Long id) { createRecharge(principal, gift, snapshot, id, LocalDateTime.now()); }
    private void createRecharge(int principal, int gift, String snapshot, Long id, LocalDateTime paid) {
        SalonRechargeOrder order = new SalonRechargeOrder(); order.setId(id); order.setMemberId(10L); order.setStoreId(1L); order.setStatus(SalonRechargeOrder.STATUS_PAID);
        order.setRechargeNo("R" + id); order.setPrincipalAmount(money(String.valueOf(principal))); order.setGiftAmount(money(String.valueOf(gift)));
        order.setGiftFrozen(snapshot != null && snapshot.contains("freezeMode") ? 1 : 0); order.setActivitySnapshot(snapshot); order.setPayTime(paid);
        batches.createRechargeBatch(order);
    }

    private void createOrder(Long orderId, int amount, Long itemBase, int... types) {
        jdbc.update("INSERT INTO salon_order(id,tenant_id,store_id,order_no,member_id,payable_amount,received_amount,status) VALUES(?,1,1,?,10,?,?,1)", orderId, "O" + orderId, amount, amount);
        BigDecimal each = money(String.valueOf(amount / types.length));
        for (int i = 0; i < types.length; i++) {
            long itemId = itemBase + i + 1;
            jdbc.update("INSERT INTO salon_order_item(id,tenant_id,order_id,item_type,item_id,item_name,unit_price,price,quantity,discount_rate,subtotal) VALUES(?,1,?,?,?,?,?,?,1,1,?)",
                    itemId, orderId, types[i], itemId, types[i] == 1 ? "服务" : "商品", each, each, each);
        }
    }

    private SalonMemberBalanceBatch oneBatch() { return batchMapper.selectList(null).stream().findFirst().orElseThrow(); }
    private static BigDecimal money(String value) { return new BigDecimal(value).setScale(2); }
    private static void assertMoney(String expected, BigDecimal actual) { assertEquals(0, money(expected).compareTo(actual)); }
}
