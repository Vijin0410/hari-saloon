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
import com.wangjin.salon.service.converter.RechargeRefundConverter;
import com.wangjin.salon.service.model.entity.SalonRechargeOrder;
import com.wangjin.salon.service.model.entity.SalonTenantPayConfig;
import com.wangjin.salon.service.model.form.RechargeRefundForm;
import com.wangjin.salon.service.model.vo.RechargeRefundVO;
import com.wangjin.salon.service.pay.ChannelRefundResult;
import com.wangjin.salon.service.pay.PayChannel;
import com.wangjin.salon.service.pay.RefundCommand;
import com.wangjin.salon.service.service.*;
import com.wangjin.salon.service.service.impl.MemberAssetServiceImpl;
import com.wangjin.salon.service.service.impl.MemberBalanceBatchServiceImpl;
import com.wangjin.salon.service.service.impl.RechargeRefundServiceImpl;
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
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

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

/** 充值退卡真实 PostgreSQL 回归：随机 schema 隔离，渠道只替换外部调用。 */
public class RechargeRefundIntegrationTest {
    private static AnnotationConfigApplicationContext context;
    private static String schema;
    private static String url;
    private static JdbcTemplate jdbc;
    private static final PayChannel CHANNEL_STUB = mock(PayChannel.class);
    private static final CommissionService COMMISSIONS_STUB = mock(CommissionService.class);
    private static final SalonStorePermissionService PERMISSION_STUB = mock(SalonStorePermissionService.class);
    private RechargeRefundService refunds;
    private MemberBalanceBatchService batches;
    private PayChannel channel;
    private CommissionService commissions;
    private SalonStorePermissionService permission;

    @Configuration
    @Import({MybatisPlusConfig.class, TransactionTemplateConfig.class, MemberAssetServiceImpl.class,
            MemberBalanceBatchServiceImpl.class, RechargeRefundServiceImpl.class})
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
        @Bean SalonStorePermissionService permission() { return PERMISSION_STUB; }
        @Bean CommissionService commissionService() { return COMMISSIONS_STUB; }
        @Bean TenantPayConfigService payConfig() { return mock(TenantPayConfigService.class); }
        @Bean PayChannel payChannel() { return CHANNEL_STUB; }
        @Bean RechargeRefundConverter converter() { return Mappers.getMapper(RechargeRefundConverter.class); }
        @Bean PayProperties payProperties() { PayProperties properties = new PayProperties(); properties.setNotifyBaseUrl("https://merchant.example.test"); return properties; }
    }

    @BeforeClass public static void start() throws Exception {
        Assume.assumeNotNull(System.getenv("SALON_TEST_DB_URL"));
        String baseUrl = System.getenv("SALON_TEST_DB_URL");
        schema = "recharge_refund_test_" + UUID.randomUUID().toString().replace("-", "");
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
        jdbc.execute("TRUNCATE salon_recharge_refund,salon_order_line_settlement,salon_balance_allocation,salon_member_balance_batch,salon_pay_record,salon_recharge_order,salon_order_item,salon_order,salon_member_balance_log,salon_member_balance,salon_member");
        jdbc.update("INSERT INTO salon_member(id,name,store_id,tenant_id,status,points,total_recharge_amount) VALUES(10,'退卡会员',1,1,1,0,100)");
        jdbc.update("INSERT INTO salon_member_balance(id,member_id,tenant_id,principal_balance,gift_balance,frozen_balance,version) VALUES(11,10,1,0,0,0,0)");
        refunds = context.getBean(RechargeRefundService.class); batches = context.getBean(MemberBalanceBatchService.class);
        channel = CHANNEL_STUB; commissions = COMMISSIONS_STUB; permission = PERMISSION_STUB;
        reset(channel, commissions, permission);
        when(channel.channel()).thenReturn("wxpay");
        when(context.getBean(TenantPayConfigService.class).requireActiveConfig(anyString())).thenReturn(new SalonTenantPayConfig());
    }

    @Test public void offlineConfirmationIsIdempotentAndOriginalRechargeFindsCompletedRefund() {
        createRecharge(false, true);
        RechargeRefundVO requested = refunds.apply(100L, form("RETURN_CARD"));
        assertEquals("REQUESTED", requested.getStatus()); assertBalance("100", "20", "20");
        assertEquals(0, refunds.compensateTenant());
        assertEquals("REQUESTED", refunds.detail(requested.getId()).getStatus());
        assertBalance("100", "20", "20");
        RechargeRefundVO success = refunds.confirmOffline(requested.getId(), "BANK-VOUCHER-001");
        refunds.confirmOffline(requested.getId(), "DUPLICATE-VOUCHER");
        assertEquals("SUCCESS", success.getStatus()); assertBalance("0", "0", "0");
        assertEquals("BANK-VOUCHER-001", refunds.detail(success.getId()).getEvidenceReference());
        assertEquals(success.getId(), refunds.listByRecharge(100L).get(0).getId());
        assertEquals("SUCCESS", refunds.listByRecharge(100L).get(0).getStatus());
        assertEquals(Integer.valueOf(1), jdbc.queryForObject("SELECT count(*) FROM salon_balance_allocation WHERE direction='REVERSAL'", Integer.class));
        verify(commissions, times(1)).reverseRecharge(success.getId()); verify(channel, never()).refund(any(), any());
    }

    @Test public void originalChannelRefundOnlyReversesRightsOnSuccessAndPreservesNotifyUrl() {
        createRecharge(true, false);
        when(channel.refund(any(), any())).thenReturn(new ChannelRefundResult(ChannelRefundResult.PROCESSING, "WX-RF", "processing"));
        RechargeRefundVO requested = refunds.apply(100L, form("REVERSAL"));
        assertEquals("PROCESSING", requested.getStatus()); assertBalance("100", "20", "0");
        ArgumentCaptor<RefundCommand> command = ArgumentCaptor.forClass(RefundCommand.class);
        verify(channel).refund(command.capture(), any());
        assertEquals("https://merchant.example.test/api/v1/pay/notify/wxpay-refund/1", command.getValue().notifyUrl());
        assertMoney("100", command.getValue().amount());
        assertTrue(refunds.handleVerifiedResult(requested.getRefundNo(), new ChannelRefundResult(ChannelRefundResult.SUCCESS, "WX-RF", "success")));
        assertTrue(refunds.handleVerifiedResult(requested.getRefundNo(), new ChannelRefundResult(ChannelRefundResult.SUCCESS, "WX-RF", "duplicate")));
        assertBalance("0", "0", "0"); verify(commissions, times(1)).reverseRecharge(requested.getId());
    }

    @Test public void backgroundCompensationWorksWithoutLoginAndWithoutStorePermission() {
        createRecharge(true, false);
        when(channel.refund(any(), any())).thenReturn(new ChannelRefundResult(ChannelRefundResult.PROCESSING, null, null));
        RechargeRefundVO requested = refunds.apply(100L, form("RETURN_CARD"));
        when(channel.queryRefundStatus(eq(requested.getRefundNo()), any())).thenReturn(new ChannelRefundResult(ChannelRefundResult.SUCCESS, "WX-QUERY", "query"));
        UserContext.clear(); clearInvocations(permission);
        assertEquals(Integer.valueOf(1), TenantContextRunner.run(1L, refunds::compensateTenant));
        assertBalance("0", "0", "0"); verifyNoInteractions(permission);
        assertEquals("SUCCESS", jdbc.queryForObject("SELECT status FROM salon_recharge_refund WHERE id=?", String.class, requested.getId()));
    }

    @Test public void pendingRefundReservesBatchAndRejectsConsumption() {
        createRecharge(false, false); refunds.apply(100L, form("RETURN_CARD"));
        jdbc.update("INSERT INTO salon_order(id,tenant_id,store_id,order_no,member_id,payable_amount,received_amount,status) VALUES(200,1,1,'O200',10,10,10,1)");
        jdbc.update("INSERT INTO salon_order_item(id,tenant_id,order_id,item_type,item_id,item_name,unit_price,price,quantity,discount_rate,subtotal) VALUES(201,1,200,1,1,'剪发',10,10,1,1,10)");
        assertThrows(RuntimeException.class, () -> batches.consume(10L, 200L, 201L, money("10")));
        assertBalance("100", "20", "0");
    }

    @Test public void zeroCashReturnCardWithdrawsRemainingGiftWithoutCallingChannel() {
        createRecharge(true, false);
        jdbc.update("UPDATE salon_member_balance_batch SET principal_remaining=0 WHERE recharge_order_id=100");
        jdbc.update("UPDATE salon_member_balance SET principal_balance=0 WHERE member_id=10");
        RechargeRefundVO success = refunds.apply(100L, form("RETURN_CARD"));
        assertEquals("SUCCESS", success.getStatus()); assertMoney("0", success.getPrincipalAmount());
        assertEquals("零现金权益撤回（无需资金退款）", success.getEvidenceReference());
        assertBalance("0", "0", "0"); verify(channel, never()).refund(any(), any());
    }

    @Test public void requestedCommittedBeforeHttpIsCompensatedWithoutLoginUsingOriginalNumber() {
        createRecharge(true, false);
        // 模拟 REQUESTED 已提交后进程中断，尚未切 PROCESSING 或调用渠道。
        jdbc.update("INSERT INTO salon_recharge_refund(id,tenant_id,recharge_order_id,batch_id,member_id,store_id,refund_no,refund_type,principal_amount,gift_amount,frozen_amount,pay_method,pay_record_id,channel,status,reason) " +
                "SELECT 150,1,100,id,10,1,'RR-COMMITTED','RETURN_CARD',principal_remaining,gift_remaining,frozen_gift_remaining,2,101,'wxpay','REQUESTED','提交后进程中断' FROM salon_member_balance_batch WHERE recharge_order_id=100");
        when(channel.refund(any(), any())).thenAnswer(call -> {
            assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
            assertFalse(TransactionSynchronizationManager.isSynchronizationActive());
            assertEquals("RR-COMMITTED", ((RefundCommand) call.getArgument(0)).outRefundNo());
            assertEquals(Integer.valueOf(1), jdbc.queryForObject("SELECT count(*) FROM salon_recharge_refund WHERE id=150", Integer.class));
            return new ChannelRefundResult(ChannelRefundResult.SUCCESS, "WX-COMPENSATED", "success");
        });
        UserContext.clear(); clearInvocations(permission);
        assertEquals(Integer.valueOf(1), TenantContextRunner.run(1L, refunds::compensateTenant));
        assertEquals("SUCCESS", jdbc.queryForObject("SELECT status FROM salon_recharge_refund WHERE id=150", String.class));
        assertBalance("0", "0", "0"); verifyNoInteractions(permission);
        assertEquals(Integer.valueOf(0), TenantContextRunner.run(1L, refunds::compensateTenant));
        verify(channel, times(1)).refund(any(), any()); verify(channel, never()).queryRefundStatus(anyString(), any());
        verify(commissions, times(1)).reverseRecharge(150L);
    }

    @Test public void alipayTimeoutAndUnsupportedQueryReplaysOriginalRequestWithoutLogin() {
        createRecharge(true, false);
        jdbc.update("UPDATE salon_recharge_order SET pay_method=3 WHERE id=100");
        jdbc.update("UPDATE salon_pay_record SET channel='alipay' WHERE id=101");
        when(channel.channel()).thenReturn("alipay");
        when(channel.refund(any(), any())).thenThrow(new IllegalStateException("模拟支付宝受理后超时"))
                .thenReturn(new ChannelRefundResult(ChannelRefundResult.SUCCESS, "ALI-COMPENSATED", "success"));
        when(channel.queryRefundStatus(anyString(), any())).thenThrow(new UnsupportedOperationException("支付宝不支持独立查退款"));
        RechargeRefundVO requested = refunds.apply(100L, form("RETURN_CARD"));
        assertEquals("PROCESSING", requested.getStatus()); assertBalance("100", "20", "0");
        UserContext.clear(); clearInvocations(permission);
        assertEquals(Integer.valueOf(1), TenantContextRunner.run(1L, refunds::compensateTenant));
        assertEquals("SUCCESS", jdbc.queryForObject("SELECT status FROM salon_recharge_refund WHERE id=?", String.class, requested.getId()));
        assertBalance("0", "0", "0"); verifyNoInteractions(permission);
        ArgumentCaptor<RefundCommand> commands = ArgumentCaptor.forClass(RefundCommand.class);
        verify(channel, times(2)).refund(commands.capture(), any());
        assertEquals(requested.getRefundNo(), commands.getAllValues().get(0).outRefundNo());
        assertEquals(requested.getRefundNo(), commands.getAllValues().get(1).outRefundNo());
        assertNull(commands.getAllValues().get(1).notifyUrl());
        verify(commissions, times(1)).reverseRecharge(requested.getId());
    }

    @Test public void wxpayNotFoundReplaysOriginalRequestWhileOtherQueryErrorsKeepProcessing() {
        createRecharge(true, false);
        when(channel.refund(any(), any())).thenReturn(new ChannelRefundResult(ChannelRefundResult.PROCESSING, null, "processing"))
                .thenReturn(new ChannelRefundResult(ChannelRefundResult.SUCCESS, "WX-REPLAY", "success"));
        RechargeRefundVO requested = refunds.apply(100L, form("RETURN_CARD"));
        when(channel.queryRefundStatus(eq(requested.getRefundNo()), any()))
                .thenThrow(new IllegalStateException("模拟网络超时"))
                .thenThrow(new IllegalStateException("RESOURCE_NOT_EXISTS"));
        UserContext.clear(); clearInvocations(permission);
        assertEquals(Integer.valueOf(0), TenantContextRunner.run(1L, refunds::compensateTenant));
        assertEquals("PROCESSING", jdbc.queryForObject("SELECT status FROM salon_recharge_refund WHERE id=?", String.class, requested.getId()));
        assertBalance("100", "20", "0"); verify(channel, times(1)).refund(any(), any());
        assertEquals(Integer.valueOf(1), TenantContextRunner.run(1L, refunds::compensateTenant));
        assertEquals("SUCCESS", jdbc.queryForObject("SELECT status FROM salon_recharge_refund WHERE id=?", String.class, requested.getId()));
        assertBalance("0", "0", "0"); verifyNoInteractions(permission);
        ArgumentCaptor<RefundCommand> commands = ArgumentCaptor.forClass(RefundCommand.class);
        verify(channel, times(2)).refund(commands.capture(), any());
        assertEquals(requested.getRefundNo(), commands.getAllValues().get(0).outRefundNo());
        assertEquals(requested.getRefundNo(), commands.getAllValues().get(1).outRefundNo());
        verify(commissions, times(1)).reverseRecharge(requested.getId());
    }

    @Test public void orchestrationRejectsOuterTransactionAndSynchronizationScopeBeforeCreatingRefund() {
        createRecharge(true, false);
        TransactionTemplate transaction = new TransactionTemplate(context.getBean(PlatformTransactionManager.class));
        assertThrows(RuntimeException.class, () -> transaction.execute(status -> refunds.apply(100L, form("RETURN_CARD"))));
        TransactionTemplate synchronization = new TransactionTemplate(context.getBean(PlatformTransactionManager.class));
        synchronization.setPropagationBehavior(TransactionDefinition.PROPAGATION_NOT_SUPPORTED);
        assertThrows(RuntimeException.class, () -> synchronization.execute(status -> refunds.apply(100L, form("RETURN_CARD"))));
        assertEquals(Integer.valueOf(0), jdbc.queryForObject("SELECT count(*) FROM salon_recharge_refund", Integer.class));
        verify(channel, never()).refund(any(), any());
    }

    private RechargeRefundForm form(String type) { RechargeRefundForm form = new RechargeRefundForm(); form.setRefundType(type); form.setReason("顾客确认退卡协议"); return form; }
    private void createRecharge(boolean online, boolean frozen) {
        jdbc.update("INSERT INTO salon_recharge_order(id,tenant_id,store_id,recharge_no,member_id,principal_amount,gift_amount,gift_source,gift_frozen,pay_method,status,pay_time) VALUES(100,1,1,'R100',10,100,20,1,?, ?,1,?)", frozen ? 1 : 0, online ? 2 : 1, LocalDateTime.now());
        SalonRechargeOrder order = new SalonRechargeOrder(); order.setId(100L); order.setMemberId(10L); order.setStoreId(1L); order.setRechargeNo("R100");
        order.setStatus(1); order.setPrincipalAmount(money("100")); order.setGiftAmount(money("20")); order.setGiftFrozen(frozen ? 1 : 0); order.setPayTime(LocalDateTime.now());
        if (frozen) order.setActivitySnapshot("{\"freezeMode\":\"DAYS\",\"freezeDays\":10}");
        batches.createRechargeBatch(order);
        if (online) jdbc.update("INSERT INTO salon_pay_record(id,tenant_id,biz_type,biz_id,channel,settle_type,out_trade_no,amount,status) VALUES(101,1,1,100,'wxpay','self_merchant','PAY-R100',100,'paid')");
    }
    private void assertBalance(String principal, String gift, String frozen) {
        assertMoney(principal, jdbc.queryForObject("SELECT principal_balance FROM salon_member_balance WHERE member_id=10", BigDecimal.class));
        assertMoney(gift, jdbc.queryForObject("SELECT gift_balance FROM salon_member_balance WHERE member_id=10", BigDecimal.class));
        assertMoney(frozen, jdbc.queryForObject("SELECT frozen_balance FROM salon_member_balance WHERE member_id=10", BigDecimal.class));
    }
    private static BigDecimal money(String value) { return new BigDecimal(value).setScale(2); }
    private static void assertMoney(String expected, BigDecimal actual) { assertEquals(0, money(expected).compareTo(actual)); }
}
