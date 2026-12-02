package com.wangjin.salon.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wangjin.common.mybatis.config.MybatisPlusConfig;
import com.wangjin.common.security.context.LoginUser;
import com.wangjin.common.security.context.UserContext;
import com.wangjin.salon.service.config.PayProperties;
import com.wangjin.salon.service.converter.*;
import com.wangjin.salon.service.model.form.*;
import com.wangjin.salon.service.model.query.*;
import com.wangjin.salon.service.model.vo.*;
import com.wangjin.salon.service.service.*;
import com.wangjin.salon.service.service.impl.*;
import jakarta.validation.Validation;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.*;
import org.mapstruct.factory.Mappers;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.*;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.nio.file.*;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/** 真实PG随机schema：订单保存/修改/分页/详情/支付、积分、财报和提成金额回归。 */
public class OrderPricingIntegrationTest {
    private static AnnotationConfigApplicationContext context;
    private static JdbcTemplate jdbc;
    private static String schema, url;
    private OrderService orders;

    @Configuration
    @EnableTransactionManagement
    @Import({MybatisPlusConfig.class, OrderServiceImpl.class, MemberAssetServiceImpl.class,
            MemberBalanceBatchServiceImpl.class, MemberLevelServiceImpl.class,
            OrderStaffServiceImpl.class, CommissionServiceImpl.class, FinanceServiceImpl.class,
            SalonStorePermissionService.class})
    @MapperScan({"com.wangjin.salon.service.mapper", "com.wangjin.salon.system.mapper"})
    static class Config {
        @Bean DataSource dataSource() { return new DriverManagerDataSource(url, System.getenv("SALON_TEST_DB_USER"), System.getenv("SALON_TEST_DB_PASSWORD")); }
        @Bean SqlSessionFactory sqlSessionFactory(DataSource ds, GlobalConfig global, MybatisPlusInterceptor interceptor) throws Exception {
            MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
            factory.setDataSource(ds); factory.setGlobalConfig(global); factory.setPlugins(interceptor);
            MybatisConfiguration configuration = new MybatisConfiguration(); configuration.setMapUnderscoreToCamelCase(true);
            factory.setConfiguration(configuration);
            factory.setMapperLocations(new PathMatchingResourcePatternResolver().getResources("classpath*:/mapper/**/*.xml"));
            return factory.getObject();
        }
        @Bean PlatformTransactionManager transactionManager(DataSource ds) { return new DataSourceTransactionManager(ds); }
        @Bean ObjectMapper objectMapper() { return new ObjectMapper().findAndRegisterModules(); }
        @Bean PayProperties payProperties() { return new PayProperties(); }
        @Bean TenantPayConfigService payConfig() { return mock(TenantPayConfigService.class); }
        @Bean OrderRefundService refunds() { return mock(OrderRefundService.class); }
        @Bean MemberSettingsService settings() {
            MemberSettingsService service = mock(MemberSettingsService.class);
            when(service.pointsEnabled(anyLong())).thenReturn(true); when(service.pointsEnabled()).thenReturn(true);
            return service;
        }
        @Bean CommissionConverter commissionConverter() { return Mappers.getMapper(CommissionConverter.class); }
        @Bean MemberLevelConverter levelConverter() { return Mappers.getMapper(MemberLevelConverter.class); }
        @Bean OrderStaffChangeConverter staffConverter() { return Mappers.getMapper(OrderStaffChangeConverter.class); }
    }

    @BeforeClass public static void start() throws Exception {
        Assume.assumeNotNull(System.getenv("SALON_TEST_DB_URL"));
        schema = "order_pricing_test_" + UUID.randomUUID().toString().replace("-", "");
        String base = System.getenv("SALON_TEST_DB_URL");
        url = base + (base.contains("?") ? "&" : "?") + "currentSchema=" + schema;
        try (Connection c = connect(); Statement s = c.createStatement()) {
            s.execute("CREATE SCHEMA " + schema); s.execute("SET search_path TO " + schema);
            s.execute(Files.readString(Path.of("../hair-salon-boot/src/main/resources/schema.sql")));
            String comments = Files.readString(Path.of("../sql/migrate-order-pricing-meaning.sql"));
            s.execute(comments); s.execute(comments);
        }
        context = new AnnotationConfigApplicationContext(Config.class);
        jdbc = new JdbcTemplate(context.getBean(DataSource.class));
    }
    private static Connection connect() throws SQLException {
        return DriverManager.getConnection(System.getenv("SALON_TEST_DB_URL"), System.getenv("SALON_TEST_DB_USER"), System.getenv("SALON_TEST_DB_PASSWORD"));
    }
    @AfterClass public static void stop() throws Exception {
        if (context != null) context.close();
        if (schema != null) try (Connection c = connect(); Statement s = c.createStatement()) { s.execute("DROP SCHEMA " + schema + " CASCADE"); }
        UserContext.clear();
    }
    private static void login(long tenant) { UserContext.set(LoginUser.builder().userId(5L).tenantId(tenant).roles(Set.of("TENANT_ADMIN")).build()); }

    private List<Long> pendingIds(long storeId, Long memberId) {
        var query = new OrderPendingPageQuery(); query.setStoreId(storeId); query.setMemberId(memberId);
        return orders.getPendingPage(query).getRecords().stream().map(OrderPageVO::getId).toList();
    }

    @Test public void crossStorePendingSettlesIntoCurrentStoreWithCurrentStaffAndCommission() {
        jdbc.update("INSERT INTO salon_store(id,tenant_id,name) VALUES(3,1,'当前收银门店')");
        jdbc.update("INSERT INTO sys_user(id,tenant_id,username,password,nickname,status) VALUES(6,1,'current-staff','test','本店服务人员',1)");
        jdbc.update("INSERT INTO salon_store_user(id,tenant_id,store_id,user_id) VALUES(3,1,3,6)");
        jdbc.update("INSERT INTO salon_commission_rule(id,tenant_id,name,store_id,source_type,mode,basis,rate,assistant_share,refund_clawback,start_date,status,version_no) VALUES(3,1,'本店服务提成',3,'SERVICE','PERCENT','LABOR',0.3,0,1,?,'PUBLISHED',1)", LocalDate.now().minusDays(2));
        long id = orders.savePending(form(10L, line(1,30,"100",1)));
        var original = orders.getDetail(id);
        var destination = form(10L, line(1,30,"100",1)); destination.setStoreId(3L);
        orders.updatePending(id, destination);
        assertThrows(com.wangjin.common.exception.BizException.class, () -> orders.pay(id,payment("90",0)));
        destination.getItems().get(0).setStaffId(6L);
        orders.updatePending(id, destination); orders.pay(id,payment("90",0));
        var settled = orders.getDetail(id);
        assertEquals(Long.valueOf(3), settled.getStoreId()); assertEquals(Integer.valueOf(1),settled.getStatus());
        assertEquals(original.getOrderNo(), settled.getOrderNo()); assertEquals(original.getCreateTime(),settled.getCreateTime());
        assertEquals(Long.valueOf(6), settled.getItems().get(0).getStaffId());
        assertEquals(Long.valueOf(1), jdbc.queryForObject("SELECT store_id FROM salon_member WHERE id=10",Long.class));
        assertEquals(Long.valueOf(3), jdbc.queryForObject("SELECT store_id FROM salon_commission_record WHERE source_id=?",Long.class,id));
        amount("27",jdbc.queryForObject("SELECT commission_amount FROM salon_commission_record WHERE source_id=?",BigDecimal.class,id));
        var finance = context.getBean(FinanceService.class); var query = new FinanceQuery(); query.setStoreId(3L);
        amount("90",finance.report(query).getSummary().getConsumptionAmount());
        query.setStoreId(1L); amount("0",finance.report(query).getSummary().getConsumptionAmount());
    }

    @Test public void pendingTransferRequiresDestinationPermissionAndRefusesActiveScanOrSettledOrder() {
        jdbc.update("INSERT INTO salon_store(id,tenant_id,name) VALUES(3,1,'其他门店')");
        long id = orders.savePending(form(10L, line(1,30,"100",1)));
        var destination = form(10L, line(1,30,"100",1)); destination.setStoreId(3L);
        UserContext.set(LoginUser.builder().userId(5L).tenantId(1L).roles(Set.of("STAFF")).build());
        assertThrows(IllegalArgumentException.class, () -> orders.updatePending(id,destination));
        login(1);
        jdbc.update("INSERT INTO salon_pay_record(id,tenant_id,biz_type,biz_id,channel,settle_type,out_trade_no,amount,status) VALUES(100,1,2,?,'wxpay','direct','TRANSFER-SCAN',90,'pending')",id);
        assertThrows(com.wangjin.common.exception.BizException.class, () -> orders.updatePending(id,destination));
        assertEquals(Long.valueOf(1),orders.getDetail(id).getStoreId());
        jdbc.update("UPDATE salon_pay_record SET status='failed' WHERE id=100");
        orders.pay(id,payment("90",0));
        assertThrows(IllegalArgumentException.class, () -> orders.updatePending(id,destination));
        assertEquals(Long.valueOf(1),orders.getDetail(id).getStoreId());
    }

    @Test public void cashierPendingSeparatesWalkinsAndSelectedMembersAcrossStoresAndTenants() {
        jdbc.update("INSERT INTO salon_store(id,tenant_id,name) VALUES(3,1,'分店')");
        long guest = orders.savePending(form(null, line(1,30,"60",1)));
        long member = orders.savePending(form(10L, line(1,30,"60",1)));
        var otherStore = form(null, line(1,30,"60",1)); otherStore.setStoreId(3L);
        long guestInOtherStore = orders.savePending(otherStore);
        otherStore.setMemberId(10L); long memberInOtherStore = orders.savePending(otherStore);
        jdbc.update("UPDATE salon_order SET create_time=CURRENT_TIMESTAMP-INTERVAL '2 days' WHERE id IN (?,?)", member, memberInOtherStore);
        jdbc.update("INSERT INTO salon_order(id,tenant_id,store_id,order_no,member_id,status) VALUES(900,2,2,'OTHER-TENANT',10,0)");
        assertEquals(List.of(guest), pendingIds(1, null));
        assertEquals(List.of(guestInOtherStore), pendingIds(3, null));
        assertEquals(Set.of(member, memberInOtherStore), new HashSet<>(pendingIds(1, 10L)));
        assertEquals(Set.of(member, memberInOtherStore), new HashSet<>(pendingIds(3, 10L)));
        assertNull(orders.getDetail(member).getGuestPendingExpireTime());
        assertNotNull(orders.getDetail(guest).getGuestPendingExpireTime());
    }

    @Test public void selectedMemberCrossStorePendingStillHonorsStorePermissions() {
        jdbc.update("INSERT INTO salon_store(id,tenant_id,name) VALUES(3,1,'无权限分店')");
        long local = orders.savePending(form(10L, line(1,30,"60",1)));
        var otherStore = form(10L, line(1,30,"60",1)); otherStore.setStoreId(3L);
        long other = orders.savePending(otherStore);
        jdbc.update("UPDATE salon_order SET create_by=6 WHERE id=?", other);
        UserContext.set(LoginUser.builder().userId(5L).tenantId(1L).roles(Set.of("STAFF")).build());
        assertEquals(List.of(local), pendingIds(1, 10L));
        assertThrows(IllegalArgumentException.class, () -> pendingIds(3, null));
        var unscoped = new OrderPendingPageQuery();
        assertThrows(IllegalArgumentException.class, () -> orders.getPendingPage(unscoped));
    }

    @Test public void expiredWalkinIsHiddenAndCannotBeEditedOrPaidWhileMemberPendingRemains() {
        long guest = orders.savePending(form(null, line(1,30,"60",1)));
        long member = orders.savePending(form(10L, line(1,30,"60",1)));
        jdbc.update("UPDATE salon_order SET create_time=CURRENT_TIMESTAMP-INTERVAL '3 hours 1 second' WHERE id IN (?,?)", guest, member);
        assertTrue(pendingIds(1, null).isEmpty());
        assertEquals(List.of(member), pendingIds(1, 10L));
        assertThrows(com.wangjin.common.exception.BizException.class, () -> orders.updatePending(guest, form(10L, line(1,30,"60",1))));
        assertThrows(com.wangjin.common.exception.BizException.class, () -> orders.pay(guest, payment("60",0)));
        assertThrows(com.wangjin.common.exception.BizException.class, () -> orders.prepayScan(guest, payment("60",0)));
        assertEquals(Integer.valueOf(0), jdbc.queryForObject("SELECT status FROM salon_order WHERE id=?", Integer.class, guest));
        assertEquals(Long.valueOf(10), jdbc.queryForObject("SELECT member_id FROM salon_order WHERE id=?", Long.class, member));
    }

    @Test public void changingWalkinKeepsOriginalOrderNumberAndExpiryAndRemovingMemberClearsAssociation() {
        long id = orders.savePending(form(null, line(1,30,"60",1)));
        jdbc.update("UPDATE salon_order SET create_time=CURRENT_TIMESTAMP-INTERVAL '2 hours' WHERE id=?", id);
        var original = orders.getDetail(id);
        orders.updatePending(id, form(null, line(1,30,"70",1)));
        var changed = orders.getDetail(id);
        assertEquals(original.getOrderNo(), changed.getOrderNo());
        assertEquals(original.getCreateTime(), changed.getCreateTime());
        assertEquals(original.getGuestPendingExpireTime(), changed.getGuestPendingExpireTime());
        orders.updatePending(id, form(10L, line(1,30,"70",1)));
        assertTrue(pendingIds(1, null).isEmpty()); assertEquals(List.of(id), pendingIds(1, 10L));
        orders.updatePending(id, form(null, line(1,30,"70",1)));
        assertNull(orders.getDetail(id).getMemberId()); assertEquals(List.of(id), pendingIds(1, null));
        orders.pay(id, payment("70",0));
        assertEquals(Integer.valueOf(1), orders.getDetail(id).getStatus());
    }

    @SuppressWarnings("unchecked")
    @Test public void expirationArchivesOnlyUnpaidExpiredWalkinsAndIsIdempotentAndTenantScoped() {
        long expired = orders.savePending(form(null, line(1,30,"60",1)));
        long waiting = orders.savePending(form(null, line(1,30,"60",1)));
        long paidRecord = orders.savePending(form(null, line(1,30,"60",1)));
        long failed = orders.savePending(form(null, line(1,30,"60",1)));
        long member = orders.savePending(form(10L, line(1,30,"60",1)));
        long paid = orders.savePending(form(null, line(1,30,"60",1))); orders.pay(paid,payment("60",0));
        jdbc.update("UPDATE salon_order SET create_time=CURRENT_TIMESTAMP-INTERVAL '4 hours'");
        long fresh = orders.savePending(form(null, line(1,30,"60",1)));
        jdbc.update("INSERT INTO salon_pay_record(id,tenant_id,biz_type,biz_id,channel,settle_type,out_trade_no,amount,status) VALUES(100,1,2,?,'wxpay','direct','WAITING',60,'pending'),(101,1,2,?,'wxpay','direct','PAID-RECORD',60,'paid'),(102,1,2,?,'wxpay','direct','FAILED',60,'failed')", waiting, paidRecord, failed);
        jdbc.update("INSERT INTO salon_order(id,tenant_id,store_id,order_no,status,create_time) VALUES(900,2,2,'OTHER-TENANT-EXPIRED',0,CURRENT_TIMESTAMP-INTERVAL '4 hours')");
        var tenantService = mock(com.wangjin.salon.system.service.SysTenantService.class);
        var chain = mock(com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper.class, RETURNS_SELF);
        when(chain.eq(any(), any())).thenReturn(chain);
        var tenant = new com.wangjin.salon.system.model.entity.SysTenant(); tenant.setId(1L);
        when(tenantService.lambdaQuery()).thenReturn(chain); when(chain.list()).thenReturn(List.of(tenant));
        var expiry = new OrderPendingExpireServiceImpl(context.getBean(com.wangjin.salon.service.mapper.SalonOrderMapper.class), tenantService, context.getBean(PlatformTransactionManager.class));
        assertEquals(2, expiry.expireDueOrders()); assertEquals(0, expiry.expireDueOrders());
        for (long id : List.of(expired, failed)) {
            var row = jdbc.queryForMap("SELECT status,deleted,remark FROM salon_order WHERE id=?", id);
            assertEquals(4, row.get("status")); assertEquals(0, row.get("deleted"));
            assertTrue(row.get("remark").toString().contains("自动过期"));
        }
        for (long id : List.of(waiting, paidRecord, member, fresh, 900L))
            assertEquals(Integer.valueOf(0), jdbc.queryForObject("SELECT status FROM salon_order WHERE id=?", Integer.class,id));
        assertEquals(Integer.valueOf(1), jdbc.queryForObject("SELECT status FROM salon_order WHERE id=?", Integer.class,paid));
        jdbc.update("UPDATE salon_pay_record SET status='failed' WHERE id=100");
        assertEquals(1, expiry.expireDueOrders());
        assertEquals(Integer.valueOf(4), jdbc.queryForObject("SELECT status FROM salon_order WHERE id=?", Integer.class,waiting));
        jdbc.update("INSERT INTO salon_order(id,tenant_id,store_id,order_no,status,create_time) SELECT n,1,1,'BATCH-'||n,0,CURRENT_TIMESTAMP-INTERVAL '4 hours' FROM generate_series(200,404) n");
        jdbc.update("UPDATE salon_order SET remark=REPEAT('x',255) WHERE id=200");
        assertEquals(205, expiry.expireDueOrders()); assertEquals(0, expiry.expireDueOrders());
        assertEquals("x".repeat(255), jdbc.queryForObject("SELECT remark FROM salon_order WHERE id=200",String.class));
    }

    @Test public void expirationBoundaryIsExactAndPendingPoolIsPaginated() {
        var cutoff = java.time.LocalDateTime.now().minusHours(3).withNano(0);
        jdbc.update("INSERT INTO salon_order(id,tenant_id,store_id,order_no,status,create_time) VALUES(100,1,1,'AT-BOUNDARY',0,?),(101,1,1,'AFTER-BOUNDARY',0,?)", cutoff, cutoff.plusSeconds(1));
        var query = new OrderPageQuery(); query.setStatus(0); query.setGuestOnly(true);
        query.setGuestPendingSince(cutoff); query.setAllStoreScope(true);
        var mapper = context.getBean(com.wangjin.salon.service.mapper.SalonOrderMapper.class);
        assertEquals(List.of(101L), mapper.getOrderPage(new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(1,10), query).getRecords().stream().map(OrderPageVO::getId).toList());
        jdbc.update("UPDATE salon_order SET status=4 WHERE id IN (100,101)");
        jdbc.update("INSERT INTO salon_order(id,tenant_id,store_id,order_no,status,create_time) SELECT n,1,1,'PAGED-'||n,0,CURRENT_TIMESTAMP FROM generate_series(200,224) n");
        var pending = new OrderPendingPageQuery(); pending.setStoreId(1L); pending.setPageSize(10);
        var first = orders.getPendingPage(pending); pending.setPageNum(2);
        var second = orders.getPendingPage(pending);
        assertEquals(25, first.getTotal()); assertEquals(10, first.getRecords().size());
        assertEquals(10, second.getRecords().size());
        var firstIds = first.getRecords().stream().map(OrderPageVO::getId).toList();
        assertTrue(second.getRecords().stream().noneMatch(row -> firstIds.contains(row.getId())));
    }

    @Test public void expirationSkipsRowsLockedByCheckoutAndChecksPaymentAfterLockRelease() throws Exception {
        long id = orders.savePending(form(null, line(1,30,"60",1)));
        jdbc.update("UPDATE salon_order SET create_time=CURRENT_TIMESTAMP-INTERVAL '4 hours' WHERE id=?", id);
        var mapper = context.getBean(com.wangjin.salon.service.mapper.SalonOrderMapper.class);
        var transactions = new org.springframework.transaction.support.TransactionTemplate(context.getBean(PlatformTransactionManager.class));
        var cutoff = java.time.LocalDateTime.now().minusHours(3);
        try (Connection checkout = DriverManager.getConnection(url, System.getenv("SALON_TEST_DB_USER"), System.getenv("SALON_TEST_DB_PASSWORD"))) {
            checkout.setAutoCommit(false);
            try (var statement = checkout.prepareStatement("SELECT id FROM salon_order WHERE id=? FOR UPDATE")) {
                statement.setLong(1,id); statement.executeQuery().close();
            }
            transactions.execute(status -> {
                assertTrue(mapper.lockExpiredGuestPending(cutoff, 0L).isEmpty());
                return null;
            });
            try (var statement = checkout.prepareStatement("INSERT INTO salon_pay_record(id,tenant_id,biz_type,biz_id,channel,settle_type,out_trade_no,amount,status) VALUES(100,1,2,?,'wxpay','direct','CONCURRENT-PAY',60,'pending')")) {
                statement.setLong(1,id); statement.executeUpdate();
            }
            checkout.commit();
        }
        transactions.execute(status -> {
            assertEquals(List.of(id), mapper.lockExpiredGuestPending(cutoff,0L).stream().map(com.wangjin.salon.service.model.entity.SalonOrder::getId).toList());
            assertEquals(0, mapper.expireGuestPending(List.of(id),cutoff));
            return null;
        });
        assertEquals(Integer.valueOf(0), jdbc.queryForObject("SELECT status FROM salon_order WHERE id=?",Integer.class,id));
    }

    @Before public void seed() {
        login(1); orders = context.getBean(OrderService.class);
        jdbc.execute("TRUNCATE salon_order,salon_order_item,salon_order_payment,salon_pay_record,salon_member,salon_member_level,salon_service,salon_goods,salon_store,salon_store_user,sys_user,salon_member_point_log,salon_commission_record,salon_commission_rule,salon_daily_settlement");
        jdbc.update("INSERT INTO salon_store(id,tenant_id,name) VALUES(1,1,'计价门店'),(2,2,'其他租户门店')");
        jdbc.update("INSERT INTO sys_user(id,tenant_id,username,password,nickname,status) VALUES(5,1,'pricing','test','服务人员',1)");
        jdbc.update("INSERT INTO salon_store_user(id,tenant_id,store_id,user_id) VALUES(1,1,1,5)");
        jdbc.update("INSERT INTO salon_member_level(id,tenant_id,name,level_no,service_discount,goods_discount,point_rate,status) VALUES(20,1,'九折',1,0.9,0.8,1.2,1)");
        jdbc.update("INSERT INTO salon_member(id,tenant_id,store_id,name,level_id,points,status) VALUES(10,1,1,'计价会员',20,2000,1)");
        jdbc.update("INSERT INTO salon_service(id,tenant_id,name,standard_price,member_price,discountable,status) VALUES(30,1,'剪发',60,NULL,1,1),(31,1,'不打折服务',100,NULL,0,1),(32,1,'已有会员价',100,90,1,1)");
        jdbc.update("INSERT INTO salon_goods(id,tenant_id,name,sale_price,stock_quantity,discountable,status) VALUES(40,1,'商品',20,100,1,1)");
        jdbc.update("INSERT INTO salon_member_point_log(id,tenant_id,member_id,store_id,change_type,before_points,change_points,after_points,remaining_points) VALUES(1,1,10,1,3,0,2000,2000,2000)");
        jdbc.update("INSERT INTO salon_commission_rule(id,tenant_id,name,store_id,source_type,mode,basis,rate,assistant_share,refund_clawback,start_date,status,version_no) VALUES(1,1,'服务提成',1,'SERVICE','PERCENT','LABOR',0.2,0,1,?,'PUBLISHED',1)", LocalDate.now().minusDays(2));
    }
    private static BigDecimal m(String amount) { return new BigDecimal(amount); }
    private static void amount(String expected, BigDecimal actual) { assertNotNull(actual); assertEquals(expected + " != " + actual, 0, m(expected).compareTo(actual)); }
    private OrderSaveForm.OrderItemForm line(int type, long item, String price, int qty) {
        var row = new OrderSaveForm.OrderItemForm(); row.setItemType(type); row.setItemId(item); row.setPrice(m(price)); row.setQuantity(qty); row.setStaffId(5L); return row;
    }
    private OrderSaveForm form(Long member, OrderSaveForm.OrderItemForm... lines) {
        OrderSaveForm form = new OrderSaveForm(); form.setStoreId(1L); form.setMemberId(member); form.setItems(List.of(lines)); return form;
    }
    private OrderPayForm payment(String money, int points) {
        var row = new OrderPayForm.OrderPaymentForm(); row.setPayMethod(1); row.setAmount(m(money));
        var pay = new OrderPayForm(); pay.setUsePoints(points); pay.setCashReceived(m(money)); pay.setPayments(m(money).signum() == 0 ? List.of() : List.of(row)); return pay;
    }
    private OrderDetailVO assertPricing(long id, String gross, String discount, String due) {
        OrderDetailVO detail = orders.getDetail(id);
        assertFalse(Boolean.TRUE.equals(detail.getPricingAuditPending()));
        amount(gross, detail.getItemAmount()); amount(discount, detail.getDiscountAmount()); amount(due, detail.getPayableAmount());
        var query = new OrderPageQuery(); query.setPageSize(100);
        OrderPageVO page = orders.getPage(query).getRecords().stream().filter(row -> row.getId() == id).findFirst().orElseThrow();
        assertEquals(detail.getItemAmount(), page.getItemAmount()); assertEquals(detail.getDiscountAmount(), page.getDiscountAmount()); assertEquals(detail.getPricingAuditPending(), page.getPricingAuditPending());
        return detail;
    }
    private void assertStored(long id, String gross, String discount, String due) {
        Map<String,Object> stored = jdbc.queryForMap("SELECT item_amount,discount_amount,payable_amount FROM salon_order WHERE id=?", id);
        amount(gross, (BigDecimal)stored.get("item_amount")); amount(discount,(BigDecimal)stored.get("discount_amount")); amount(due,(BigDecimal)stored.get("payable_amount"));
        assertPricing(id, gross, discount, due);
    }

    @Test public void walkinMarkupDoesNotCreateNegativeMemberDiscount() {
        long id = orders.savePending(form(null, line(1,30,"100",1)));
        assertStored(id,"100","0","100"); orders.pay(id, payment("100",0));
        amount("100",orders.getDetail(id).getReceivedAmount());
    }
    @Test public void walkinMarkdownIsNotMemberDiscount() {
        long id = orders.savePending(form(null, line(1,31,"80",1)));
        assertStored(id,"80","0","80"); orders.pay(id,payment("80",0)); amount("80",orders.getDetail(id).getReceivedAmount());
    }
    @Test public void memberDiscountPreservesReceivableAndPayment() {
        long id = orders.savePending(form(10L, line(1,30,"100",1)));
        assertStored(id,"100","10","90"); orders.pay(id,payment("90",0)); amount("90",orders.getDetail(id).getReceivedAmount());
    }
    @Test public void markupWithPointsKeepsSettlementFinanceAndLaborBasis() throws Exception {
        long id = orders.savePending(form(10L, line(1,30,"100",1)));
        orders.pay(id,payment("80",1000));
        OrderDetailVO detail = orders.getDetail(id); amount("80",detail.getReceivedAmount()); amount("10",detail.getPointDeductAmount());
        amount("80",jdbc.queryForObject("SELECT SUM(amount) FROM salon_order_payment WHERE order_id=? AND pay_method != 7",BigDecimal.class,id));
        amount("90",jdbc.queryForObject("SELECT SUM(labor_basis) FROM salon_commission_record WHERE source_id=?",BigDecimal.class,id));
        amount("18",jdbc.queryForObject("SELECT SUM(commission_amount) FROM salon_commission_record WHERE source_id=?",BigDecimal.class,id));
        amount("80",jdbc.queryForObject("SELECT total_consume_amount FROM salon_member WHERE id=10",BigDecimal.class));
        assertEquals(Integer.valueOf(1096),jdbc.queryForObject("SELECT points FROM salon_member WHERE id=10",Integer.class));
        FinanceSummaryVO summary = context.getBean(FinanceService.class).report(new FinanceQuery()).getSummary();
        amount("80",summary.getConsumptionAmount()); amount("90",summary.getFaceAmount()); amount("80",summary.getGrossRevenue());
        String output = System.getenv("SALON_PRICING_FINGERPRINT_OUTPUT");
        if (output != null) {
            Map<String,Object> fingerprint = new TreeMap<>();
            fingerprint.put("lines", jdbc.queryForList("SELECT unit_price,price,quantity,discount_rate,subtotal FROM salon_order_item WHERE order_id=? ORDER BY id",id));
            fingerprint.put("payments", jdbc.queryForList("SELECT pay_method,amount FROM salon_order_payment WHERE order_id=? ORDER BY pay_method",id));
            fingerprint.put("settlement", jdbc.queryForList("SELECT payable_amount,point_deduct_points,point_deduct_amount,received_amount,change_amount FROM salon_order WHERE id=?",id));
            fingerprint.put("member", jdbc.queryForList("SELECT points,total_consume_amount FROM salon_member WHERE id=10"));
            fingerprint.put("commission", jdbc.queryForList("SELECT face_amount,labor_basis,commission_amount FROM salon_commission_record WHERE source_id=? ORDER BY staff_id",id));
            fingerprint.put("finance",List.of(summary.getConsumptionAmount(),summary.getFaceAmount(),summary.getGrossRevenue(),summary.getNetRevenue()));
            Files.writeString(Path.of(output), new ObjectMapper().writerWithDefaultPrettyPrinter().writeValueAsString(fingerprint));
        }
    }
    @Test public void serviceMemberPriceStillStacksWithLevelDiscount() {
        long id = orders.savePending(form(10L,line(1,32,"90",1)));
        assertStored(id,"90","9","81"); amount("90",orders.getDetail(id).getItems().get(0).getUnitPrice());
        orders.pay(id,payment("81",0)); amount("81",orders.getDetail(id).getReceivedAmount());
    }
    @Test public void perLineRoundingMultipleQuantitiesAndDiscountability() {
        long id = orders.savePending(form(10L,line(1,30,"0.05",3),line(2,40,"0.07",2),line(1,31,"0.11",2)));
        assertStored(id,"0.51","0.04","0.47"); orders.pay(id,payment("0.47",0));
        amount("0.47",orders.getDetail(id).getReceivedAmount()); assertEquals(Integer.valueOf(98),jdbc.queryForObject("SELECT stock_quantity FROM salon_goods WHERE id=40",Integer.class));
    }
    @Test public void pendingUpdateRebuildsOneConsistentSetOfLines() {
        long id = orders.savePending(form(null,line(1,30,"100",1)));
        orders.updatePending(id,form(10L,line(1,30,"80",2)));
        assertStored(id,"160","16","144"); assertEquals(1,orders.getDetail(id).getItems().size());
        orders.pay(id,payment("144",0));
    }
    @Test public void pendingScanPaymentStillBlocksChangingOrder() {
        long id = orders.savePending(form(null,line(1,30,"100",1)));
        jdbc.update("INSERT INTO salon_pay_record(id,tenant_id,biz_type,biz_id,order_id,channel,settle_type,out_trade_no,amount,status) VALUES(100,1,2,?,?,'wxpay','self_merchant','PRICING-SCAN',100,'pending')",id,id);
        assertThrows(RuntimeException.class,()->orders.updatePending(id,form(null,line(1,30,"80",1))));
        assertStored(id,"100","0","100");
    }
    @Test public void storePermissionIsCheckedBeforeReadingPricingData() {
        UserContext.set(LoginUser.builder().userId(8L).tenantId(1L).roles(Set.of("STAFF")).build());
        RuntimeException error = assertThrows(RuntimeException.class,()->orders.savePending(form(null,line(1,999,"100",1))));
        assertEquals("无权限在该门店开单",error.getMessage());
    }
    @Test public void duplicateAndMismatchedPaymentDoNotAlterMoney() {
        long id = orders.savePending(form(null,line(1,30,"100",1)));
        assertThrows(RuntimeException.class,()->orders.pay(id,payment("99",0)));
        assertEquals(Integer.valueOf(0),jdbc.queryForObject("SELECT status FROM salon_order WHERE id=?",Integer.class,id));
        orders.pay(id,payment("100",0)); assertThrows(RuntimeException.class,()->orders.pay(id,payment("100",0)));
        amount("100",orders.getDetail(id).getReceivedAmount()); assertEquals(Integer.valueOf(1),jdbc.queryForObject("SELECT COUNT(*) FROM salon_order_payment WHERE order_id=?",Integer.class,id));
    }
    @Test public void completeHistoricSnapshotsFixReadsWithoutRewritingEvidence() {
        long id = orders.savePending(form(null,line(1,30,"100",1))); orders.pay(id,payment("100",0));
        jdbc.update("UPDATE salon_order SET item_amount=60,discount_amount=-40 WHERE id=?",id);
        String before = jdbc.queryForObject("SELECT row_to_json(o)::text FROM salon_order o WHERE id=?",String.class,id);
        assertPricing(id,"100","0","100");
        assertEquals(before,jdbc.queryForObject("SELECT row_to_json(o)::text FROM salon_order o WHERE id=?",String.class,id));
    }
    @Test public void missingInvalidAndInconsistentHistoryIsFlagged() {
        for (String mutation : List.of("DELETE FROM salon_order_item WHERE order_id=?", "UPDATE salon_order_item SET discount_rate=-0.5 WHERE order_id=?", "UPDATE salon_order_item SET subtotal=99 WHERE order_id=?", "UPDATE salon_order SET payable_amount=99 WHERE id=?")) {
            long id = orders.savePending(form(null,line(1,30,"100",1))); jdbc.update(mutation,id);
            assertTrue(orders.getDetail(id).getPricingAuditPending());
            var query = new OrderPageQuery(); query.setPageSize(100);
            assertTrue(orders.getPage(query).getRecords().stream().filter(row->row.getId()==id).findFirst().orElseThrow().getPricingAuditPending());
        }
    }
    @Test public void tenantIsolationAppliesToHeaderAndSnapshotAggregation() {
        long id = orders.savePending(form(null,line(1,30,"100",1)));
        jdbc.update("INSERT INTO salon_order_item(id,tenant_id,order_id,item_type,item_id,item_name,unit_price,price,quantity,discount_rate,subtotal) VALUES(999,2,?,1,30,'他租户异常行',60,800,1,1,800)",id);
        assertPricing(id,"100","0","100"); login(2);
        assertThrows(RuntimeException.class,()->orders.getDetail(id)); assertTrue(orders.getPage(new OrderPageQuery()).getRecords().isEmpty());
    }
    @Test public void zeroHistoricDiscountStillMeansNoDiscountAndInvalidLevelIsRejected() {
        jdbc.update("UPDATE salon_member_level SET service_discount=0 WHERE id=20");
        long id = orders.savePending(form(10L,line(1,30,"100",1))); assertStored(id,"100","0","100");
        for(String invalid:List.of("-0.1","1.1")) {
            jdbc.update("UPDATE salon_member_level SET service_discount=? WHERE id=20",m(invalid));
            assertThrows(RuntimeException.class,()->orders.savePending(form(10L,line(1,30,"100",1))));
        }
    }
    @Test public void priceAndLevelValidationRejectExcessPrecisionOrInvalidRanges() {
        assertThrows(RuntimeException.class,()->orders.savePending(form(null,line(1,30,"1.005",1))));
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertFalse(validator.validate(form(null,line(1,30,"1.005",1))).isEmpty());
            MemberLevelForm level = new MemberLevelForm(); level.setName("测试"); level.setLevelNo(1); level.setCardTemplate("auto"); level.setLevelType("REGULAR");
            for (String invalid : List.of("-0.1","1.01","0.999")) {
                level.setServiceDiscount(m(invalid)); level.setGoodsDiscount(m(invalid)); assertEquals(2,validator.validate(level).size());
            }
            level.setServiceDiscount(m("0")); level.setGoodsDiscount(m("1")); assertTrue(validator.validate(level).isEmpty());
        }
    }
}
