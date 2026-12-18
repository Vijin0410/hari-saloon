package com.wangjin.salon.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.wangjin.common.mybatis.config.MybatisPlusConfig;
import com.wangjin.common.security.context.LoginUser;
import com.wangjin.common.security.context.UserContext;
import com.wangjin.salon.service.config.PayProperties;
import com.wangjin.salon.service.config.TransactionTemplateConfig;
import com.wangjin.salon.service.converter.OrderRefundConverter;
import com.wangjin.salon.service.model.entity.SalonRechargeOrder;
import com.wangjin.salon.service.model.entity.SalonTenantPayConfig;
import com.wangjin.salon.service.model.form.OrderRefundForm;
import com.wangjin.salon.service.model.vo.OrderRefundVO;
import com.wangjin.salon.service.pay.*;
import com.wangjin.salon.service.service.*;
import com.wangjin.salon.service.service.impl.MemberAssetServiceImpl;
import com.wangjin.salon.service.service.impl.MemberBalanceBatchServiceImpl;
import com.wangjin.salon.service.service.impl.OrderRefundServiceImpl;
import com.wangjin.salon.system.service.SysTenantService;
import com.wangjin.salon.system.util.TenantContextRunner;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.*;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.*;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.UUID;
import javax.sql.DataSource;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** 消费退款资金幂等回归：真实 PostgreSQL 随机 schema，校验事务提交、逐行结果和原单补偿。 */
public class OrderRefundFundingIntegrationTest {
    private static AnnotationConfigApplicationContext context;
    private static String schema;
    private static String url;
    private static JdbcTemplate jdbc;
    private static final PayChannel WX = mock(PayChannel.class);
    private static final PayChannel ALI = mock(PayChannel.class);
    private static final RefundPointService POINTS = mock(RefundPointService.class);
    private static final CommissionService COMMISSIONS = mock(CommissionService.class);
    private static final SalonStorePermissionService PERMISSION = mock(SalonStorePermissionService.class);
    private OrderRefundService refunds;
    private OrderRefundConfirmExecutor confirm;

    @Configuration
    @Import({MybatisPlusConfig.class, TransactionTemplateConfig.class, MemberAssetServiceImpl.class,
            MemberBalanceBatchServiceImpl.class, OrderRefundServiceImpl.class, OrderRefundConfirmExecutor.class,
            RefundQueryCompensateService.class})
    @MapperScan("com.wangjin.salon.service.mapper")
    static class Config {
        @Bean DataSource dataSource() { return new DriverManagerDataSource(url, System.getenv("SALON_TEST_DB_USER"), System.getenv("SALON_TEST_DB_PASSWORD")); }
        @Bean SqlSessionFactory sqlSessionFactory(DataSource dataSource, GlobalConfig globalConfig, MybatisPlusInterceptor interceptor) throws Exception {
            MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
            factory.setDataSource(dataSource); factory.setGlobalConfig(globalConfig); factory.setPlugins(interceptor);
            var configuration = new MybatisConfiguration();
            configuration.setMapUnderscoreToCamelCase(true); factory.setConfiguration(configuration);
            factory.setMapperLocations(new PathMatchingResourcePatternResolver().getResources("classpath*:/mapper/**/*.xml"));
            return factory.getObject();
        }
        @Bean PlatformTransactionManager transactionManager(DataSource dataSource) { return new DataSourceTransactionManager(dataSource); }
        @Bean MemberSettingsService memberSettingsService() { return mock(MemberSettingsService.class); }
        @Bean SalonStorePermissionService permission() { return PERMISSION; }
        @Bean CommissionService commissionService() { return COMMISSIONS; }
        @Bean RefundPointService refundPointService() { return POINTS; }
        @Bean SysTenantService tenantService() { return mock(SysTenantService.class); }
        @Bean TenantPayConfigService payConfig() {
            TenantPayConfigService result = mock(TenantPayConfigService.class);
            when(result.requireActiveConfig(anyString())).thenReturn(new SalonTenantPayConfig()); return result;
        }
        @Bean PayChannel wxpay() { return WX; }
        @Bean PayChannel alipay() { return ALI; }
        @Bean OrderRefundConverter converter() { return Mappers.getMapper(OrderRefundConverter.class); }
        @Bean PayProperties payProperties() { PayProperties result = new PayProperties(); result.setNotifyBaseUrl("https://merchant.example.test"); return result; }
    }

    @BeforeClass public static void start() throws Exception {
        Assume.assumeNotNull(System.getenv("SALON_TEST_DB_URL"));
        String baseUrl = System.getenv("SALON_TEST_DB_URL");
        schema = "order_refund_funding_test_" + UUID.randomUUID().toString().replace("-", "");
        url = baseUrl + (baseUrl.contains("?") ? "&" : "?") + "currentSchema=" + schema;
        try (Connection connection = DriverManager.getConnection(baseUrl, System.getenv("SALON_TEST_DB_USER"), System.getenv("SALON_TEST_DB_PASSWORD")); Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + schema); statement.execute("SET search_path TO " + schema);
            String sql = Files.readString(Path.of("../hair-salon-boot/src/main/resources/schema.sql"));
            statement.execute(sql.substring(0, sql.lastIndexOf("-- PostgreSQL；存量库升级")));
            for (String file : new String[]{"migrate-refund-points-toggle.sql", "migrate-activity-versioning.sql", "migrate-balance-batches.sql", "migrate-p7-commission.sql", "migrate-stored-value-recon.sql"}) {
                statement.execute(Files.readString(Path.of("../sql/" + file)));
            }
        }
        context = new AnnotationConfigApplicationContext(Config.class);
        jdbc = new JdbcTemplate(context.getBean(DataSource.class));
    }

    @AfterClass public static void stop() throws Exception {
        if (context != null) context.close();
        if (schema != null) try (Connection connection = DriverManager.getConnection(System.getenv("SALON_TEST_DB_URL"), System.getenv("SALON_TEST_DB_USER"), System.getenv("SALON_TEST_DB_PASSWORD")); Statement statement = connection.createStatement()) {
            statement.execute("DROP SCHEMA " + schema + " CASCADE");
        }
        UserContext.clear();
    }

    @Before public void prepare() {
        UserContext.set(LoginUser.builder().userId(5L).tenantId(1L).roles(Set.of("TENANT_ADMIN")).build());
        reset(WX, ALI, POINTS, COMMISSIONS, PERMISSION);
        when(WX.channel()).thenReturn("wxpay"); when(ALI.channel()).thenReturn("alipay");
        jdbc.execute("TRUNCATE salon_recharge_refund,salon_order_line_settlement,salon_balance_allocation,salon_member_balance_batch,salon_refund_payment,salon_refund_order,salon_order_payment,salon_pay_record,salon_recharge_order,salon_order_item,salon_order,salon_member_balance_log,salon_member_balance,salon_member,salon_tenant_pay_config");
        jdbc.update("INSERT INTO salon_member(id,name,store_id,tenant_id,status,points) VALUES(10,'退款会员',1,1,1,0)");
        jdbc.update("INSERT INTO salon_member_balance(id,member_id,tenant_id,principal_balance,gift_balance,frozen_balance,version) VALUES(11,10,1,0,0,0,0)");
        jdbc.update("INSERT INTO salon_order(id,tenant_id,store_id,order_no,member_id,payable_amount,received_amount,status) VALUES(200,1,1,'O200',10,100,100,1)");
        jdbc.update("INSERT INTO salon_order_item(id,tenant_id,order_id,item_type,item_id,item_name,unit_price,price,quantity,discount_rate,subtotal) VALUES(201,1,200,1,1,'剪发',100,100,1,1,100)");
        jdbc.update("INSERT INTO salon_order_payment(id,tenant_id,order_id,pay_method,amount) VALUES(301,1,200,5,40),(302,1,200,2,30),(303,1,200,3,30)");
        jdbc.update("INSERT INTO salon_pay_record(id,tenant_id,biz_type,biz_id,channel,settle_type,out_trade_no,amount,status) VALUES(401,1,2,200,'wxpay','self_merchant','WX-O200',30,'paid'),(402,1,2,200,'alipay','self_merchant','ALI-O200',30,'paid')");
        jdbc.update("INSERT INTO salon_tenant_pay_config(id,tenant_id,channel,settle_type,enabled,status) VALUES(501,1,'wxpay','self_merchant',1,'active'),(502,1,'alipay','self_merchant',1,'active')");
        SalonRechargeOrder recharge = new SalonRechargeOrder(); recharge.setId(100L); recharge.setMemberId(10L); recharge.setStoreId(1L); recharge.setStatus(1);
        recharge.setPrincipalAmount(money("100")); recharge.setGiftAmount(money("0")); recharge.setGiftFrozen(0); recharge.setPayTime(LocalDateTime.now());
        MemberBalanceBatchService batches = context.getBean(MemberBalanceBatchService.class);
        batches.createRechargeBatch(recharge); batches.consume(10L, 200L, 201L, money("40"));
        refunds = context.getBean(OrderRefundService.class); confirm = context.getBean(OrderRefundConfirmExecutor.class);
    }

    @Test public void mixedChannelSuccessAndFailureKeepQuotaAndRetryOriginalOnly() {
        when(WX.refund(any(), any())).thenReturn(success("WX-R"));
        when(ALI.refund(any(), any())).thenReturn(failed()).thenReturn(success("ALI-R"));
        OrderRefundVO first = refunds.apply(200L, form());
        assertEquals(Integer.valueOf(0), first.getStatus()); assertMoney("60", balance());
        assertEquals("success", state("wxpay")); assertEquals("failed", state("alipay"));
        assertFalse(confirm.confirm(first.getId())); verify(POINTS, never()).confirm(any(), any());
        assertThrows(RuntimeException.class, () -> refunds.apply(200L, form()));
        OrderRefundVO completed = refunds.retry(first.getId());
        assertEquals(Integer.valueOf(1), jdbc.queryForObject("SELECT status FROM salon_refund_order WHERE id=?", Integer.class, first.getId()));
        assertEquals(first.getId(), completed.getId()); assertEquals(first.getRefundNo(), completed.getRefundNo());
        assertEquals(Integer.valueOf(1), completed.getStatus()); assertMoney("100", balance());
        verify(WX, times(1)).refund(any(), any());
        ArgumentCaptor<RefundCommand> commands = ArgumentCaptor.forClass(RefundCommand.class);
        verify(ALI, times(2)).refund(commands.capture(), any());
        assertEquals(commands.getAllValues().get(0).outRefundNo(), commands.getAllValues().get(1).outRefundNo());
        assertFalse(confirm.confirm(first.getId())); verify(POINTS, times(1)).confirm(any(), any()); verify(COMMISSIONS, times(1)).reverseRefund(first.getId());
    }

    @Test public void timeoutPersistsRequestBeforeHttpAndNoLoginQueryCompletesIt() {
        when(WX.refund(any(), any())).thenAnswer(call -> {
            assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
            assertFalse(TransactionSynchronizationManager.isSynchronizationActive());
            assertEquals(Integer.valueOf(1), jdbc.queryForObject("SELECT count(*) FROM salon_refund_order", Integer.class));
            assertEquals(Integer.valueOf(3), jdbc.queryForObject("SELECT count(*) FROM salon_refund_payment", Integer.class));
            throw new IllegalStateException("模拟受理后网络超时");
        });
        when(ALI.refund(any(), any())).thenReturn(success("ALI-R"));
        OrderRefundVO first = refunds.apply(200L, form());
        assertEquals(Integer.valueOf(0), first.getStatus()); assertEquals("processing", state("wxpay")); assertMoney("60", balance());
        when(WX.queryRefundStatus(eq(first.getRefundNo()), any())).thenReturn(success("WX-QUERY"));
        ageRows(); clearInvocations(PERMISSION); UserContext.clear();
        TenantContextRunner.run(1L, () -> { context.getBean(RefundQueryCompensateService.class).compensateTenant(); });
        assertEquals(Integer.valueOf(1), jdbc.queryForObject("SELECT status FROM salon_refund_order", Integer.class));
        assertMoney("100", balance()); verify(WX, times(1)).refund(any(), any()); verifyNoInteractions(PERMISSION);
    }

    @Test public void callbackSuccessCannotBeOverwrittenByLateProcessingResponse() {
        when(WX.refund(any(), any())).thenAnswer(call -> {
            Long paymentId = jdbc.queryForObject("SELECT id FROM salon_refund_payment WHERE channel='wxpay'", Long.class);
            Long refundId = jdbc.queryForObject("SELECT refund_id FROM salon_refund_payment WHERE id=?", Long.class, paymentId);
            confirm.recordPaymentResult(paymentId, success("WX-CALLBACK"), null);
            assertFalse(confirm.confirm(refundId));
            return processing();
        });
        when(ALI.refund(any(), any())).thenReturn(processing());
        OrderRefundVO first = refunds.apply(200L, form());
        assertEquals("success", state("wxpay")); assertEquals("processing", state("alipay")); assertMoney("60", balance());
        Long aliId = jdbc.queryForObject("SELECT id FROM salon_refund_payment WHERE channel='alipay'", Long.class);
        confirm.recordPaymentResult(aliId, success("ALI-CALLBACK"), null);
        assertTrue(confirm.confirm(first.getId())); assertMoney("100", balance());
        confirm.recordPaymentResult(aliId, failed(), "迟到失败"); assertEquals("success", state("alipay"));
    }

    @Test public void allFailedStayReservedAndNotFoundCompensatesWithOriginalNumber() {
        when(WX.refund(any(), any())).thenReturn(failed()).thenReturn(success("WX-RETRY"));
        when(ALI.refund(any(), any())).thenReturn(failed()).thenReturn(success("ALI-RETRY"));
        OrderRefundVO first = refunds.apply(200L, form());
        assertEquals(Integer.valueOf(0), first.getStatus()); assertThrows(RuntimeException.class, () -> refunds.apply(200L, form()));
        ageRows(); context.getBean(RefundQueryCompensateService.class).compensateTenant();
        assertEquals(Integer.valueOf(1), jdbc.queryForObject("SELECT status FROM salon_refund_order", Integer.class));
        assertMoney("100", balance()); assertEquals(Integer.valueOf(1), jdbc.queryForObject("SELECT count(*) FROM salon_refund_order", Integer.class));
    }

    @Test public void queryNotFoundResendsOriginalAndLocalFailureKeepsChannelSuccess() {
        when(WX.refund(any(), any())).thenReturn(processing()).thenReturn(success("WX-RETRY"));
        when(ALI.refund(any(), any())).thenReturn(success("ALI-R"));
        OrderRefundVO first = refunds.apply(200L, form());
        when(WX.queryRefundStatus(eq(first.getRefundNo()), any())).thenThrow(new IllegalStateException("RESOURCE_NOT_EXISTS"));
        doThrow(new IllegalStateException("模拟本地积分确认异常")).when(POINTS).confirm(any(), any());
        ageRows(); context.getBean(RefundQueryCompensateService.class).compensateTenant();
        assertEquals("success", state("wxpay")); assertEquals("success", state("alipay"));
        assertEquals(Integer.valueOf(0), jdbc.queryForObject("SELECT status FROM salon_refund_order", Integer.class)); assertMoney("60", balance());
        doNothing().when(POINTS).confirm(any(), any());
        context.getBean(RefundQueryCompensateService.class).compensateTenant();
        assertEquals(Integer.valueOf(1), jdbc.queryForObject("SELECT status FROM salon_refund_order", Integer.class)); assertMoney("100", balance());
        ArgumentCaptor<RefundCommand> commands = ArgumentCaptor.forClass(RefundCommand.class); verify(WX, times(2)).refund(commands.capture(), any());
        assertEquals(commands.getAllValues().get(0).outRefundNo(), commands.getAllValues().get(1).outRefundNo());
    }

    @Test public void reversedOrReservedBatchIsRejectedBeforePersistingOrCallingChannels() {
        jdbc.update("UPDATE salon_member_balance_batch SET status='REVERSED'");
        assertThrows(RuntimeException.class, () -> refunds.apply(200L, form()));
        jdbc.update("UPDATE salon_member_balance_batch SET status='ACTIVE'");
        jdbc.update("INSERT INTO salon_recharge_refund(id,tenant_id,recharge_order_id,batch_id,member_id,store_id,refund_no,refund_type,principal_amount,gift_amount,frozen_amount,status,reason) SELECT 600,1,100,id,10,1,'RR600','RETURN_CARD',60,0,0,'REQUESTED','已申请退卡' FROM salon_member_balance_batch");
        for (String status : new String[]{"REQUESTED", "PROCESSING", "FAILED"}) {
            jdbc.update("UPDATE salon_recharge_refund SET status=?", status);
            assertThrows(RuntimeException.class, () -> refunds.apply(200L, form()));
        }
        assertEquals(Integer.valueOf(0), jdbc.queryForObject("SELECT count(*) FROM salon_refund_order", Integer.class));
        verify(WX, never()).refund(any(), any()); verify(ALI, never()).refund(any(), any());
    }

    private OrderRefundForm form() { OrderRefundForm result = new OrderRefundForm(); result.setRefundAmount(money("100")); result.setReason("原构成退款"); return result; }
    private void ageRows() { jdbc.update("UPDATE salon_refund_payment SET update_time=CURRENT_TIMESTAMP - INTERVAL '3 minutes'"); }
    private String state(String channel) { return jdbc.queryForObject("SELECT channel_status FROM salon_refund_payment WHERE channel=?", String.class, channel); }
    private BigDecimal balance() { return jdbc.queryForObject("SELECT principal_balance FROM salon_member_balance WHERE member_id=10", BigDecimal.class); }
    private static ChannelRefundResult success(String number) { return new ChannelRefundResult(ChannelRefundResult.SUCCESS, number, "success"); }
    private static ChannelRefundResult failed() { return new ChannelRefundResult(ChannelRefundResult.FAILED, null, "failed"); }
    private static ChannelRefundResult processing() { return new ChannelRefundResult(ChannelRefundResult.PROCESSING, null, "processing"); }
    private static BigDecimal money(String value) { return new BigDecimal(value).setScale(2); }
    private static void assertMoney(String expected, BigDecimal actual) { assertEquals(0, money(expected).compareTo(actual)); }
}
