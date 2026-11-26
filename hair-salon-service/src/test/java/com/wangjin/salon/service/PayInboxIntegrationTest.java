package com.wangjin.salon.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wangjin.common.mybatis.config.MybatisPlusConfig;
import com.wangjin.common.security.context.LoginUser;
import com.wangjin.common.security.context.UserContext;
import com.wangjin.salon.service.model.entity.SalonPayRecord;
import com.wangjin.salon.service.pay.OrderPayConfirmExecutor;
import com.wangjin.salon.service.pay.PayConfirmDispatcher;
import com.wangjin.salon.service.pay.PayConfirmParams;
import com.wangjin.salon.service.pay.PayInboxExecutor;
import com.wangjin.salon.service.pay.PayInboxService;
import com.wangjin.salon.service.pay.RechargePayConfirmExecutor;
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
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.mock;

/**
 * 真实 PostgreSQL Inbox/任务/事务回归，仅业务确认器使用数据库状态更新桩。
 * <p>
 * 随机临时 schema 与业务库隔离；确认器领域规则由对应充值、批次、订单测试覆盖。
 */
public class PayInboxIntegrationTest {
    private static final LocalDateTime PAID_AT = LocalDateTime.of(2026, 11, 20, 10, 0);
    private static String baseUrl;
    private static String user;
    private static String password;
    private static String schema;
    private static String testUrl;
    private static AnnotationConfigApplicationContext context;
    private static JdbcTemplate jdbc;
    private static RechargePayConfirmExecutor rechargeMock;
    private static OrderPayConfirmExecutor orderMock;

    private PayInboxService inbox;
    private PayInboxExecutor executor;
    private PayConfirmDispatcher dispatcher;
    private AtomicBoolean failNextConfirmation;

    @Configuration
    @Import({MybatisPlusConfig.class, PayInboxService.class, PayInboxExecutor.class, PayConfirmDispatcher.class})
    @MapperScan("com.wangjin.salon.service.mapper")
    static class Config {
        @Bean
        DataSource dataSource() {
            return new DriverManagerDataSource(testUrl, user, password);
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

        @Bean
        ObjectMapper objectMapper() {
            return new ObjectMapper().findAndRegisterModules();
        }

        @Bean
        RechargePayConfirmExecutor rechargePayConfirmExecutor() {
            rechargeMock = mock(RechargePayConfirmExecutor.class);
            return rechargeMock;
        }

        @Bean
        OrderPayConfirmExecutor orderPayConfirmExecutor() {
            orderMock = mock(OrderPayConfirmExecutor.class);
            return orderMock;
        }
    }

    @BeforeClass
    public static void start() throws Exception {
        baseUrl = System.getenv("SALON_TEST_DB_URL");
        user = System.getenv("SALON_TEST_DB_USER");
        password = System.getenv("SALON_TEST_DB_PASSWORD");
        Assume.assumeTrue("未配置 SALON_TEST_DB_*，跳过真实 PostgreSQL 回归", hasText(baseUrl) && hasText(user));
        if (!baseUrl.contains("127.0.0.1") && !baseUrl.contains("localhost")) {
            throw new IllegalStateException("只允许本机 PostgreSQL");
        }
        schema = "pay_inbox_test_" + UUID.randomUUID().toString().replace("-", "");
        testUrl = baseUrl + (baseUrl.contains("?") ? "&" : "?") + "currentSchema=" + schema;
        try (Connection connection = DriverManager.getConnection(baseUrl, user, password);
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + schema);
            statement.execute("SET search_path TO " + schema);
            statement.execute(Files.readString(Path.of("../hair-salon-boot/src/main/resources/schema.sql")));
            String migration = Files.readString(Path.of("../sql/migrate-stored-value-recon.sql"));
            statement.execute(migration);
            statement.execute(migration);
            // 测试专用业务效果表：必须与支付确认同事务，仅用于证明回滚和恰好一次入账。
            statement.execute("CREATE TABLE inbox_business_effect (pay_record_id bigint PRIMARY KEY, credited_amount numeric(12,2) NOT NULL)");
        }
        context = new AnnotationConfigApplicationContext(Config.class);
        jdbc = new JdbcTemplate(context.getBean(DataSource.class));
    }

    @AfterClass
    public static void stop() throws Exception {
        if (context != null) context.close();
        if (schema != null && hasText(baseUrl)) {
            try (Connection connection = DriverManager.getConnection(baseUrl, user, password);
                 Statement statement = connection.createStatement()) {
                statement.execute("DROP SCHEMA " + schema + " CASCADE");
            }
        }
        UserContext.clear();
    }

    @Before
    public void seed() {
        login();
        jdbc.execute("TRUNCATE salon_pay_task,salon_pay_inbox,salon_pay_record,inbox_business_effect");
        jdbc.update("INSERT INTO salon_pay_record(id,tenant_id,biz_type,biz_id,channel,settle_type,out_trade_no,amount,status,merchant_account_id) "
                + "VALUES(41,1,1,31,'wxpay','self_merchant','R31-P',100,'pending','merchant-1'),"
                + "(42,1,2,32,'wxpay','self_merchant','O32-P',100,'pending','merchant-1')");
        inbox = context.getBean(PayInboxService.class);
        executor = context.getBean(PayInboxExecutor.class);
        dispatcher = context.getBean(PayConfirmDispatcher.class);
        reset(rechargeMock, orderMock);
        failNextConfirmation = new AtomicBoolean(false);
        doAnswer(call -> confirmBusiness(call.getArgument(0), call.getArgument(1)))
                .when(rechargeMock).confirm(any(SalonPayRecord.class), any(PayConfirmParams.class));
        doAnswer(call -> confirmBusiness(call.getArgument(0), call.getArgument(1)))
                .when(orderMock).confirm(any(SalonPayRecord.class), any(PayConfirmParams.class));
    }

    @Test
    public void acceptedInboxAndTaskCommitIndependentlyOfCallerRollback() {
        TransactionTemplate outer = new TransactionTemplate(context.getBean(PlatformTransactionManager.class));
        assertThrows(IllegalStateException.class, () -> outer.executeWithoutResult(status -> {
            assertNotNull(inbox.accept(supplied(41, "merchant-1"), params("tx-41", 10000)));
            throw new IllegalStateException("调用方事务回滚");
        }));
        assertEquals(1L, count("SELECT count(*) FROM salon_pay_inbox WHERE verify_status='VERIFIED' AND status='PENDING'"));
        assertEquals(1L, count("SELECT count(*) FROM salon_pay_task WHERE status='PENDING' AND retry_count=0"));
        assertEquals("pending", paymentStatus(41));
        assertEquals(0L, count("SELECT count(*) FROM inbox_business_effect"));
        verifyNoInteractions(rechargeMock, orderMock);
    }

    @Test
    public void businessFailureRollsBackCreditButLeavesAReplayableTask() {
        failNextConfirmation.set(true);
        assertThrows(IllegalStateException.class, () -> dispatcher.confirm(supplied(41, "merchant-1"), params("tx-41", 10000)));
        assertEquals("pending", paymentStatus(41));
        assertEquals(0L, count("SELECT count(*) FROM inbox_business_effect"));
        assertEquals(1L, count("SELECT count(*) FROM salon_pay_inbox WHERE status='PENDING'"));
        assertEquals(1L, count("SELECT count(*) FROM salon_pay_task WHERE status='PENDING' AND retry_count=1 AND next_retry_time IS NOT NULL AND last_error IS NOT NULL"));

        Long taskId = jdbc.queryForObject("SELECT id FROM salon_pay_task", Long.class);
        assertTrue(executor.execute(taskId));
        assertFalse(executor.execute(taskId));
        assertEquals("paid", paymentStatus(41));
        assertEquals(1L, count("SELECT count(*) FROM inbox_business_effect WHERE pay_record_id=41 AND credited_amount=100"));
        assertEquals(1L, count("SELECT count(*) FROM salon_pay_task WHERE status='DONE'"));
        assertEquals(1L, count("SELECT count(*) FROM salon_pay_inbox WHERE status='DONE'"));
        verify(rechargeMock, times(2)).confirm(any(SalonPayRecord.class), any(PayConfirmParams.class));
        verifyNoInteractions(orderMock);
    }

    @Test
    public void concurrentDuplicateNotificationsCreditOnce() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Callable<Boolean> confirm = () -> {
            login();
            ready.countDown();
            try {
                if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("并发测试未启动");
                return dispatcher.confirm(supplied(41, "merchant-1"), params("tx-41", 10000));
            } finally {
                UserContext.clear();
            }
        };
        try {
            Future<Boolean> first = pool.submit(confirm);
            Future<Boolean> second = pool.submit(confirm);
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            int confirmations = (first.get(30, TimeUnit.SECONDS) ? 1 : 0) + (second.get(30, TimeUnit.SECONDS) ? 1 : 0);
            assertEquals(1, confirmations);
        } finally {
            start.countDown();
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        }
        assertEquals(1L, count("SELECT count(*) FROM salon_pay_inbox"));
        assertEquals(1L, count("SELECT count(*) FROM salon_pay_task WHERE status='DONE'"));
        assertEquals(1L, count("SELECT count(*) FROM inbox_business_effect"));
        assertEquals("paid", paymentStatus(41));
        verify(rechargeMock, times(1)).confirm(any(SalonPayRecord.class), any(PayConfirmParams.class));
    }

    @Test
    public void amountMismatchNeverReachesBusinessConfirmation() {
        assertThrows(RuntimeException.class, () -> dispatcher.confirm(supplied(41, "merchant-1"), params("tx-invalid-amount", 9999)));
        assertEquals("pending", paymentStatus(41));
        assertEquals(1L, count("SELECT count(*) FROM salon_pay_inbox WHERE status='PENDING'"));
        assertEquals(1L, count("SELECT count(*) FROM salon_pay_task WHERE status='PENDING' AND retry_count=1"));
        assertEquals(0L, count("SELECT count(*) FROM inbox_business_effect"));
        verifyNoInteractions(rechargeMock, orderMock);
    }

    @Test
    public void merchantMismatchNeverReachesBusinessConfirmation() {
        assertThrows(RuntimeException.class, () -> dispatcher.confirm(supplied(41, "other-merchant"), params("tx-invalid-merchant", 10000)));
        assertEquals("pending", paymentStatus(41));
        assertEquals(0L, count("SELECT count(*) FROM inbox_business_effect"));
        assertEquals(1L, count("SELECT count(*) FROM salon_pay_task WHERE status='PENDING' AND retry_count=1"));
        verifyNoInteractions(rechargeMock, orderMock);
    }

    @Test
    public void changedDuplicateAndMissingMerchantCannotReplaceOriginalEvidence() {
        Long taskId = inbox.accept(supplied(41, "merchant-1"), params("tx-41", 10000));
        assertThrows(RuntimeException.class, () -> inbox.accept(supplied(41, "merchant-1"), params("tx-41", 10001)));
        assertThrows(RuntimeException.class, () -> inbox.accept(supplied(41, "other-merchant"), params("tx-41", 10000)));
        assertThrows(RuntimeException.class, () -> inbox.accept(supplied(42, null), params("tx-42", 10000)));
        assertEquals(1L, count("SELECT count(*) FROM salon_pay_inbox WHERE merchant_account_id='merchant-1'"));
        assertEquals(1L, count("SELECT count(*) FROM salon_pay_task"));
        assertTrue(executor.execute(taskId));
        assertEquals("paid", paymentStatus(41));
        assertEquals("pending", paymentStatus(42));
    }

    @Test
    public void orderPaymentsUseTheOrderExecutorAndRemainIdempotent() {
        assertTrue(dispatcher.confirm(supplied(42, "merchant-1"), params("tx-42", 10000)));
        assertFalse(dispatcher.confirm(supplied(42, "merchant-1"), params("tx-42", 10000)));
        assertEquals("paid", paymentStatus(42));
        assertEquals(1L, count("SELECT count(*) FROM inbox_business_effect WHERE pay_record_id=42"));
        verify(orderMock, times(1)).confirm(any(SalonPayRecord.class), any(PayConfirmParams.class));
        verifyNoInteractions(rechargeMock);
    }

    private boolean confirmBusiness(SalonPayRecord payment, PayConfirmParams params) {
        int claimed = jdbc.update("UPDATE salon_pay_record SET status='paid',transaction_id=?,merchant_account_id=?,paid_at=? WHERE id=? AND status='pending'",
                params.transactionId(), payment.getMerchantAccountId(), params.paidAt(), payment.getId());
        if (claimed == 0) return false;
        jdbc.update("INSERT INTO inbox_business_effect(pay_record_id,credited_amount) VALUES(?,?)", payment.getId(), payment.getAmount());
        if (failNextConfirmation.getAndSet(false)) throw new IllegalStateException("模拟入账写入后的业务失败");
        return true;
    }

    private static SalonPayRecord supplied(long id, String merchant) {
        SalonPayRecord record = new SalonPayRecord();
        record.setId(id);
        record.setMerchantAccountId(merchant);
        return record;
    }

    private static PayConfirmParams params(String transactionId, int amountFen) {
        return new PayConfirmParams(transactionId, PAID_AT, amountFen, amountFen,
                SalonPayRecord.SOURCE_REALTIME_CALLBACK, "{\"verified\":true}");
    }

    private static void login() {
        UserContext.set(LoginUser.builder().userId(5L).tenantId(1L).roles(Set.of("TENANT_ADMIN")).build());
    }

    private static String paymentStatus(long id) {
        return jdbc.queryForObject("SELECT status FROM salon_pay_record WHERE id=?", String.class, id);
    }

    private static long count(String sql) {
        return jdbc.queryForObject(sql, Long.class);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
