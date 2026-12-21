package com.wangjin.salon.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.wangjin.common.mybatis.config.MybatisPlusConfig;
import com.wangjin.common.security.context.LoginUser;
import com.wangjin.common.security.context.UserContext;
import com.wangjin.salon.service.converter.CommissionConverterImpl;
import com.wangjin.salon.service.model.entity.SalonRechargeOrder;
import com.wangjin.salon.service.model.form.*;
import com.wangjin.salon.service.model.query.CommissionQuery;
import com.wangjin.salon.service.model.query.MyWorkQuery;
import com.wangjin.salon.service.model.vo.CommissionReportVO;
import com.wangjin.salon.service.service.*;
import com.wangjin.salon.service.service.impl.CommissionServiceImpl;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.*;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.*;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.nio.file.*;
import java.sql.*;
import java.time.*;
import java.util.*;
import javax.sql.DataSource;

import static org.junit.Assert.*;

/** 真实PG隔离schema：规则/计提/主助/充值/退款/月结/权限，业务结果均通过真实Service执行。 */
public class CommissionIntegrationTest {
    private static AnnotationConfigApplicationContext context;
    private static JdbcTemplate jdbc;
    private static String schema, url;
    private static final LocalDate DATE = LocalDate.of(2026, 10, 15);
    private CommissionService service;
    @Configuration
    @Import({MybatisPlusConfig.class, CommissionServiceImpl.class, CommissionConverterImpl.class, SalonStorePermissionService.class})
    @MapperScan({"com.wangjin.salon.service.mapper", "com.wangjin.salon.system.mapper"})
    static class Config {
        @Bean DataSource dataSource() { return new DriverManagerDataSource(url, System.getenv("SALON_TEST_DB_USER"), System.getenv("SALON_TEST_DB_PASSWORD")); }
        @Bean SqlSessionFactory sqlSessionFactory(DataSource ds, GlobalConfig global, MybatisPlusInterceptor interceptor) throws Exception {
            MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean(); factory.setDataSource(ds); factory.setGlobalConfig(global); factory.setPlugins(interceptor);
            MybatisConfiguration cfg = new MybatisConfiguration(); cfg.setMapUnderscoreToCamelCase(true); factory.setConfiguration(cfg);
            factory.setMapperLocations(new PathMatchingResourcePatternResolver().getResources("classpath*:/mapper/**/*.xml")); return factory.getObject();
        }
        @Bean PlatformTransactionManager transactionManager(DataSource ds) { return new DataSourceTransactionManager(ds); }
    }
    @BeforeClass public static void start() throws Exception {
        Assume.assumeNotNull(System.getenv("SALON_TEST_DB_URL")); schema = "commission_test_" + UUID.randomUUID().toString().replace("-", "");
        String base = System.getenv("SALON_TEST_DB_URL"); url = base + (base.contains("?") ? "&" : "?") + "currentSchema=" + schema;
        try (Connection c = connect(); Statement s = c.createStatement()) {
            s.execute("CREATE SCHEMA " + schema); s.execute("SET search_path TO " + schema);
            s.execute(Files.readString(Path.of("../hair-salon-boot/src/main/resources/schema.sql")));
            s.execute(Files.readString(Path.of("../sql/migrate-activity-versioning.sql")));
            s.execute(Files.readString(Path.of("../sql/migrate-balance-batches.sql")));
            s.execute(Files.readString(Path.of("../sql/migrate-p7-commission.sql"))); s.execute(Files.readString(Path.of("../sql/migrate-p7-commission.sql")));
        }
        context = new AnnotationConfigApplicationContext(Config.class); jdbc = new JdbcTemplate(context.getBean(DataSource.class));
    }
    @AfterClass public static void stop() throws Exception {
        if (context != null) context.close(); if (schema != null) try (Connection c = connect(); Statement s = c.createStatement()) { s.execute("DROP SCHEMA " + schema + " CASCADE"); } UserContext.clear();
    }
    private static Connection connect() throws Exception { return DriverManager.getConnection(System.getenv("SALON_TEST_DB_URL"), System.getenv("SALON_TEST_DB_USER"), System.getenv("SALON_TEST_DB_PASSWORD")); }
    private static void login(long tenant, String role) { UserContext.set(LoginUser.builder().userId(5L).tenantId(tenant).roles(Set.of(role)).build()); }
    @Before public void seed() {
        login(1, "TENANT_ADMIN"); service = context.getBean(CommissionService.class);
        jdbc.execute("TRUNCATE salon_commission_record,salon_commission_settlement,salon_commission_rule,salon_recharge_refund,salon_recharge_order,salon_order,salon_order_item,salon_refund_order,salon_store,salon_store_user,sys_user");
        jdbc.update("INSERT INTO salon_store(id,tenant_id,name,create_by) VALUES(1,1,'授权店',99),(2,1,'未授权店',99),(3,2,'其他租户',99)");
        jdbc.update("INSERT INTO salon_store_user(id,tenant_id,store_id,user_id) VALUES(1,1,1,5)");
        jdbc.update("INSERT INTO sys_user(id,tenant_id,username,password,nickname) VALUES(5,1,'main','test','主员工'),(6,1,'assistant','test','助理'),(7,2,'tenant2','test','其他租户'),(8,1,'third','test','新员工')");
    }
    private CommissionRuleForm rule(String type, String mode, String value, String assistant) {
        CommissionRuleForm form = new CommissionRuleForm(); form.setName(type + mode); form.setStoreId(1L); form.setSourceType(type); form.setMode(mode); form.setBasis("LABOR"); form.setAssistantShare(new BigDecimal(assistant)); form.setRefundClawback(1); form.setStartDate(DATE.minusDays(1));
        if (mode.equals("PERCENT")) form.setRate(new BigDecimal(value)); else form.setFixedAmount(new BigDecimal(value)); return form;
    }
    private void publish(CommissionRuleForm form) { service.publishRule(service.createRule(form)); }
    private void order(long id, int type, String subtotal, Long assistant) {
        jdbc.update("INSERT INTO salon_order(id,tenant_id,store_id,order_no,payable_amount,received_amount,status,paid_time) VALUES(?,1,1,?,?,?,1,?)", id, "SO"+id, new BigDecimal(subtotal), new BigDecimal(subtotal), DATE.atTime(10,0));
        jdbc.update("INSERT INTO salon_order_item(id,tenant_id,order_id,item_type,item_id,item_name,price,unit_price,quantity,subtotal,staff_id,assistant_id) VALUES(?,1,?,?,1,'项目',1,1,1,?,5,?)", id+1000, id, type, new BigDecimal(subtotal), assistant);
    }
    private CommissionReportVO report() { return service.report(new CommissionQuery()); }
    private void amount(String expected, BigDecimal value) { assertEquals(0, new BigDecimal(expected).compareTo(value)); }
    private void refund(long id, long orderId, String value) {
        jdbc.update("INSERT INTO salon_refund_order(id,tenant_id,store_id,refund_no,order_id,order_no,refund_amount,status,success_time) VALUES(?,1,1,?,?,?, ?,1,CURRENT_TIMESTAMP)", id, "RF" + id, orderId, "SO" + orderId, new BigDecimal(value));
        service.reverseRefund(id);
    }
    private void staffAmounts(long sourceId, long staffId, String commission, String face, String labor) {
        Map<String, Object> values = jdbc.queryForMap("SELECT COALESCE(SUM(commission_amount),0) AS commission, COALESCE(SUM(face_amount),0) AS face, COALESCE(SUM(labor_basis),0) AS labor FROM salon_commission_record WHERE source_id=? AND staff_id=?", sourceId, staffId);
        amount(commission, (BigDecimal) values.get("commission")); amount(face, (BigDecimal) values.get("face")); amount(labor, (BigDecimal) values.get("labor"));
    }
    @Test public void myWorkSeparatesParticipationFromAccountingAndNeverShowsOtherStaff() {
        publish(rule("SERVICE", "PERCENT", "0.2", "0.25"));
        order(100, 1, "100", 6L);
        order(101, 1, "120", null);
        order(102, 2, "30", null);
        order(103, 1, "90", null);
        order(104, 1, "50", null);
        jdbc.update("UPDATE salon_order_item SET commissionable=0,quantity=2 WHERE order_id=101");
        jdbc.update("UPDATE salon_order_item SET staff_id=6 WHERE order_id=103");
        jdbc.update("UPDATE salon_order SET store_id=2 WHERE id=104");
        for (long id=100; id<=104; id++) service.accrueOrder(id);
        var q = new MyWorkQuery();
        q.setStartDate(DATE); q.setEndDate(DATE); q.setPageSize(1);
        login(1, "STORE_STAFF");
        var result = service.myWork(q);
        assertEquals(3, result.getTotal());
        assertEquals(Long.valueOf(3), result.getVisits());
        amount("83.33", result.getAverageTicket());
        assertEquals(3, result.getServiceCount());
        assertEquals(1, result.getRecords().size());
        assertNotNull(result.getRecords().get(0).getRowKey());
        assertEquals(1, result.getUnpricedCount());
        amount("15", result.getCommissionAmount());
        amount("30", result.getGoodsAmount());
        q.setSourceType("GOODS");
        assertEquals(1, service.myWork(q).getTotal());
        amount("15", service.myWork(q).getCommissionAmount());
        q.setSourceType(null);
        login(1, "TENANT_ADMIN");
        assertEquals(4, service.myWork(q).getTotal());
        refund(300,100,"50");
        jdbc.update("UPDATE salon_commission_record SET business_date=? WHERE direction='REFUND'", DATE.plusDays(1));
        q.setStartDate(DATE.plusDays(1)); q.setEndDate(DATE.plusDays(1));
        assertEquals(0, service.myWork(q).getServiceCount());
        amount("-7.50", service.myWork(q).getCommissionAmount());
        login(2, "TENANT_ADMIN");
        assertTrue(service.myWork(q).getRecords().isEmpty());
    }

    @Test public void percentPoolSplitsWithRemainderAndIsIdempotent() {
        publish(rule("SERVICE", "PERCENT", "0.2", "0.5")); order(100, 1, "0.05", 6L); service.accrueOrder(100L); service.accrueOrder(100L);
        assertEquals(2, report().getRecords().size()); amount("0.01", report().getCommissionAmount()); amount("0.05", report().getFaceAmount());
    }
    @Test public void workTrendUsesAllDaysEvenOnAnEmptyFilteredPage() {
        publish(rule("SERVICE","PERCENT","0.2","0"));
        order(100,1,"100",null);
        service.accrueOrder(100L);
        refund(300,100,"30");
        jdbc.update("UPDATE salon_commission_record SET business_date=? WHERE direction='REFUND'", DATE.plusDays(2));
        var q = new MyWorkQuery();
        q.setStartDate(DATE); q.setEndDate(DATE.plusDays(2)); q.setPageSize(1);
        login(1, "STORE_STAFF");
        var result = service.myWork(q);
        assertEquals(2, result.getTrend().size());
        assertEquals(1, result.getRecords().size());
        assertEquals(DATE,result.getTrend().get(0).getBusinessDate());
        assertEquals(1,result.getTrend().get(0).getServiceCount());
        assertEquals(0,result.getTrend().get(1).getServiceCount());
        amount("20",result.getTrend().get(0).getCommissionAmount());
        amount("-6",result.getTrend().get(1).getCommissionAmount());
        q.setSourceType("GOODS");
        var filtered = service.myWork(q);
        assertEquals(0,filtered.getTotal());
        assertTrue(filtered.getRecords().isEmpty());
        assertEquals(result.getTrend(),filtered.getTrend());
        login(2, "TENANT_ADMIN");
        assertTrue(service.myWork(q).getTrend().isEmpty());
    }

    @Test public void mixedBasketUsesLineRulesAndConservesOddCents() {
        publish(rule("SERVICE","PERCENT","0.25","0.5"));
        publish(rule("GOODS","FIXED","3.33","0"));
        order(100,1,"0.03",6L);
        jdbc.update("INSERT INTO salon_order_item(id,tenant_id,order_id,item_type,item_id,item_name,price,unit_price,quantity,subtotal,staff_id) VALUES(1101,1,100,2,2,'商品',10,10,2,20,8)");
        service.accrueOrder(100L);
        var summary = report();
        assertEquals(3,summary.getRecords().size());
        amount("6.67",summary.getCommissionAmount());
        amount("20.03",summary.getFaceAmount());
        staffAmounts(100,5,"0.01","0.02","0.03");
        staffAmounts(100,6,"0","0.01","0.03");
        staffAmounts(100,8,"6.66","20","20");
    }

    @Test public void goodsFixedAndRechargeSalesKeepIndependentSources() {
        publish(rule("GOODS", "FIXED", "8", "0")); publish(rule("RECHARGE", "PERCENT", "0.03", "0")); order(100, 2, "100", null); service.accrueOrder(100L);
        SalonRechargeOrder recharge = new SalonRechargeOrder(); recharge.setId(200L); recharge.setStoreId(1L); recharge.setSalesStaffId(5L); recharge.setPrincipalAmount(new BigDecimal("1000")); recharge.setRechargeNo("RC200"); recharge.setPayTime(DATE.atStartOfDay()); service.accrueRecharge(recharge); service.accrueRecharge(recharge);
        amount("38", report().getCommissionAmount()); assertEquals(2, report().getRecords().size());
    }
    @Test public void publishedRuleSnapshotAndSettledRefundStayImmutable() {
        publish(rule("SERVICE", "PERCENT", "0.2", "0")); order(100, 1, "600", null); service.accrueOrder(100L);
        long record = report().getRecords().get(0).getId(); service.confirm(record);
        CommissionSettlementForm form = new CommissionSettlementForm(); form.setStoreId(1L); form.setPeriod("2026-10"); form.setReason("十月结算"); service.settle(form);
        jdbc.update("UPDATE salon_commission_rule SET rate=0.9 WHERE source_type='SERVICE'");
        jdbc.update("INSERT INTO salon_refund_order(id,tenant_id,store_id,refund_no,order_id,order_no,refund_amount,status,success_time) VALUES(300,1,1,'RF300',100,'SO100',300,1,CURRENT_TIMESTAMP)"); service.reverseRefund(300L); service.reverseRefund(300L);
        amount("60", report().getCommissionAmount()); amount("120", report().getSettledAmount());
        var reverse = report().getRecords().stream().filter(r -> "REFUND".equals(r.getDirection())).findFirst().orElseThrow(); amount("-60", reverse.getCommissionAmount()); assertEquals(YearMonth.now(ZoneId.of("Asia/Shanghai")).toString(), reverse.getPeriod());
    }
    @Test public void missingRulesAndStaffRemainVisibleAndBlockSettlement() {
        order(100, 1, "100", null); service.accrueOrder(100L); assertEquals("NEEDS_RULE", report().getRecords().get(0).getStatus());
        CommissionSettlementForm form = new CommissionSettlementForm(); form.setStoreId(1L); form.setPeriod("2026-10"); form.setReason("不应通过"); assertThrows(RuntimeException.class, () -> service.settle(form));
        CommissionRuleForm net = rule("SERVICE", "PERCENT", "0.2", "0"); net.setBasis("NET"); assertThrows(RuntimeException.class, () -> service.createRule(net));
    }
    @Test public void tenantAndStoreAndSelfScopesCannotLeak() {
        publish(rule("SERVICE", "PERCENT", "0.2", "0")); order(100, 1, "100", null); service.accrueOrder(100L);
        login(2, "TENANT_ADMIN"); assertTrue(report().getRecords().isEmpty());
        login(1, "STORE_MANAGER"); CommissionQuery query = new CommissionQuery(); query.setStoreId(2L); assertThrows(RuntimeException.class, () -> service.report(query));
        login(1, "STORE_STAFF"); assertEquals(1, report().getRecords().size());
    }

    @Test public void defaultTenantRuleCanOnlyBePublishedByTenantAdmin() {
        CommissionRuleForm form = rule("SERVICE", "PERCENT", "0.2", "0"); form.setStoreId(null);
        login(1, "STORE_MANAGER"); assertThrows(RuntimeException.class, () -> service.createRule(form));
        login(1, "TENANT_ADMIN"); long id = service.createRule(form);
        login(1, "STORE_MANAGER"); assertThrows(RuntimeException.class, () -> service.publishRule(id));
        assertEquals("DRAFT", jdbc.queryForObject("SELECT status FROM salon_commission_rule WHERE id=?", String.class, id));
        login(1, "TENANT_ADMIN"); service.publishRule(id);
        assertEquals(1, service.rules().size());
    }

    @Test public void repeatedStaffCorrectionLeavesOnlyCurrentOwner() {
        publish(rule("SERVICE", "PERCENT", "0.2", "0")); order(100, 1, "600", null); service.accrueOrder(100L);
        jdbc.update("UPDATE salon_order_item SET staff_id=6 WHERE order_id=100"); service.correctStaff(100L, "A改B");
        jdbc.update("UPDATE salon_order_item SET staff_id=8 WHERE order_id=100"); service.correctStaff(100L, "B改C");
        assertEquals(0, jdbc.queryForObject("SELECT COALESCE(SUM(commission_amount),0) FROM salon_commission_record WHERE staff_id=5 AND source_id=100", BigDecimal.class).compareTo(BigDecimal.ZERO));
        assertEquals(0, jdbc.queryForObject("SELECT COALESCE(SUM(commission_amount),0) FROM salon_commission_record WHERE staff_id=6 AND source_id=100", BigDecimal.class).compareTo(BigDecimal.ZERO));
        amount("120", jdbc.queryForObject("SELECT COALESCE(SUM(commission_amount),0) FROM salon_commission_record WHERE staff_id=8 AND source_id=100", BigDecimal.class));
        int count = report().getRecords().size(); service.correctStaff(100L, "重复更正"); assertEquals(count, report().getRecords().size());
    }

    @Test public void refundThenCorrectionThenRefundUsesRemainingCurrentOwner() {
        publish(rule("SERVICE", "PERCENT", "0.2", "0")); order(100, 1, "600", null); service.accrueOrder(100L);
        jdbc.update("INSERT INTO salon_refund_order(id,tenant_id,store_id,refund_no,order_id,order_no,refund_amount,status,success_time) VALUES(300,1,1,'RF300',100,'SO100',300,1,CURRENT_TIMESTAMP)"); service.reverseRefund(300L);
        jdbc.update("UPDATE salon_order_item SET staff_id=6 WHERE order_id=100"); service.correctStaff(100L, "A改B");
        jdbc.update("UPDATE salon_order_item SET staff_id=8 WHERE order_id=100"); service.correctStaff(100L, "B改C");
        amount("60", jdbc.queryForObject("SELECT COALESCE(SUM(commission_amount),0) FROM salon_commission_record WHERE staff_id=8 AND source_id=100", BigDecimal.class));
        jdbc.update("INSERT INTO salon_refund_order(id,tenant_id,store_id,refund_no,order_id,order_no,refund_amount,status,success_time) VALUES(301,1,1,'RF301',100,'SO100',300,1,CURRENT_TIMESTAMP)"); service.reverseRefund(301L);
        for (long staff : new long[] {5, 6, 8}) assertEquals(0, jdbc.queryForObject("SELECT COALESCE(SUM(commission_amount),0) FROM salon_commission_record WHERE staff_id=? AND source_id=100", BigDecimal.class, staff).compareTo(BigDecimal.ZERO));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM salon_commission_record WHERE direction='REFUND'", Integer.class).intValue());
        int count = report().getRecords().size();
        jdbc.update("UPDATE salon_order_item SET staff_id=5 WHERE order_id=100"); service.correctStaff(100L, "已全退后更正");
        assertEquals(count, report().getRecords().size()); amount("0", report().getCommissionAmount());
    }

    @Test public void addingAndRemovingAssistantRebalancesTheUnrefundedPool() {
        publish(rule("SERVICE", "PERCENT", "0.2", "0.5")); order(100, 1, "600", 6L); service.accrueOrder(100L);
        jdbc.update("UPDATE salon_order_item SET assistant_id=NULL WHERE order_id=100"); service.correctStaff(100L, "移除助理");
        amount("120", jdbc.queryForObject("SELECT COALESCE(SUM(commission_amount),0) FROM salon_commission_record WHERE staff_id=5 AND source_id=100", BigDecimal.class));
        amount("0", jdbc.queryForObject("SELECT COALESCE(SUM(commission_amount),0) FROM salon_commission_record WHERE staff_id=6 AND source_id=100", BigDecimal.class));
        jdbc.update("UPDATE salon_order_item SET assistant_id=6 WHERE order_id=100"); service.correctStaff(100L, "新增助理");
        amount("60", jdbc.queryForObject("SELECT COALESCE(SUM(commission_amount),0) FROM salon_commission_record WHERE staff_id=5 AND source_id=100", BigDecimal.class));
        amount("60", jdbc.queryForObject("SELECT COALESCE(SUM(commission_amount),0) FROM salon_commission_record WHERE staff_id=6 AND source_id=100", BigDecimal.class));
    }

    @Test public void addingAssistantAfterRefundSplitsOnlyTheRemainingSingleAccrual() {
        publish(rule("SERVICE", "PERCENT", "0.2", "0.5")); order(100, 1, "600", null); service.accrueOrder(100L);
        long originalId = report().getRecords().get(0).getId(); service.confirm(originalId);
        CommissionSettlementForm settlement = new CommissionSettlementForm(); settlement.setStoreId(1L); settlement.setPeriod("2026-10"); settlement.setReason("原提成结算"); service.settle(settlement);
        jdbc.update("INSERT INTO salon_refund_order(id,tenant_id,store_id,refund_no,order_id,order_no,refund_amount,status,success_time) VALUES(300,1,1,'RF300',100,'SO100',300,1,CURRENT_TIMESTAMP)"); service.reverseRefund(300L);
        jdbc.update("UPDATE salon_order_item SET assistant_id=6 WHERE order_id=100"); service.correctStaff(100L, "新增助理");
        amount("30", jdbc.queryForObject("SELECT COALESCE(SUM(commission_amount),0) FROM salon_commission_record WHERE staff_id=5 AND source_id=100", BigDecimal.class));
        amount("30", jdbc.queryForObject("SELECT COALESCE(SUM(commission_amount),0) FROM salon_commission_record WHERE staff_id=6 AND source_id=100", BigDecimal.class));
        jdbc.update("INSERT INTO salon_refund_order(id,tenant_id,store_id,refund_no,order_id,order_no,refund_amount,status,success_time) VALUES(301,1,1,'RF301',100,'SO100',300,1,CURRENT_TIMESTAMP)"); service.reverseRefund(301L); service.reverseRefund(301L);
        for (long staff : new long[] {5, 6}) amount("0", jdbc.queryForObject("SELECT COALESCE(SUM(commission_amount),0) FROM salon_commission_record WHERE staff_id=? AND source_id=100", BigDecimal.class, staff));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM salon_commission_record WHERE direction='REFUND' AND refund_id=301 AND original_record_id=?", Integer.class, originalId).intValue());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM salon_commission_record WHERE id=? AND status='SETTLED' AND commission_amount=120 AND period='2026-10' AND settlement_id IS NOT NULL", Integer.class, originalId).intValue());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM salon_commission_record WHERE direction IN ('REFUND','CORRECTION') AND (original_record_id<>? OR settlement_id IS NOT NULL OR period<>? OR business_date<>?)", Integer.class, originalId, YearMonth.now(ZoneId.of("Asia/Shanghai")).toString(), LocalDate.now(ZoneId.of("Asia/Shanghai"))).intValue());
    }

    @Test public void partialRefundRoundsTheMainAndAssistantPoolOnlyOnce() {
        publish(rule("SERVICE", "PERCENT", "0.2", "0.5")); order(100, 1, "0.10", 6L); service.accrueOrder(100L);
        refund(300, 100, "0.05"); service.reverseRefund(300L);
        amount("0.01", report().getCommissionAmount()); amount("0.05", report().getFaceAmount());
        amount("-0.01", jdbc.queryForObject("SELECT SUM(commission_amount) FROM salon_commission_record WHERE direction='REFUND'", BigDecimal.class));
        refund(301, 100, "0.05");
        staffAmounts(100, 5, "0", "0", "0"); staffAmounts(100, 6, "0", "0", "0");
    }

    @Test public void fullyRefundingACentPoolClearsTheZeroCommissionAssistantFaceAndLabor() {
        publish(rule("SERVICE", "PERCENT", "0.2", "0.5")); order(100, 1, "0.05", 6L); service.accrueOrder(100L);
        amount("0", jdbc.queryForObject("SELECT commission_amount FROM salon_commission_record WHERE staff_role='ASSISTANT'", BigDecimal.class));
        refund(300, 100, "0.05"); service.reverseRefund(300L);
        staffAmounts(100, 5, "0", "0", "0"); staffAmounts(100, 6, "0", "0", "0");
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM salon_commission_record WHERE direction='REFUND'", Integer.class).intValue());
    }

    @Test public void zeroPercentAndFixedRulesStillCorrectAndRefundFaceAndLabor() {
        publish(rule("SERVICE", "PERCENT", "0", "0.5")); publish(rule("GOODS", "FIXED", "0", "0.5"));
        for (int type = 1; type <= 2; type++) {
            long source = 100 + type; order(source, type, "600", null); service.accrueOrder(source);
            refund(300 + type, source, "300");
            jdbc.update("UPDATE salon_order_item SET staff_id=6 WHERE order_id=?", source); service.correctStaff(source, "A改B");
            jdbc.update("UPDATE salon_order_item SET staff_id=8,assistant_id=5 WHERE order_id=?", source); service.correctStaff(source, "B改C并增加助理");
            staffAmounts(source, 5, "0", "150", "150"); staffAmounts(source, 6, "0", "0", "0"); staffAmounts(source, 8, "0", "150", "150");
            int count = report().getRecords().size(); service.correctStaff(source, "重复更正"); assertEquals(count, report().getRecords().size());
            jdbc.update("UPDATE salon_order_item SET assistant_id=NULL WHERE order_id=?", source); service.correctStaff(source, "移除助理");
            staffAmounts(source, 5, "0", "0", "0"); staffAmounts(source, 8, "0", "300", "300");
            refund(400 + type, source, "300");
            for (long staff : new long[] {5, 6, 8}) staffAmounts(source, staff, "0", "0", "0");
            count = report().getRecords().size();
            jdbc.update("UPDATE salon_order_item SET staff_id=5 WHERE order_id=?", source); service.correctStaff(source, "全退后更正"); assertEquals(count, report().getRecords().size());
        }
    }

    @Test public void rechargeRefundKeepsCommissionWhenThePublishedPolicyDisablesClawback() {
        CommissionRuleForm form = rule("RECHARGE", "PERCENT", "0.03", "0"); form.setRefundClawback(0); publish(form);
        jdbc.update("INSERT INTO salon_recharge_order(id,tenant_id,store_id,recharge_no,member_id,principal_amount,pay_method,status,pay_time,sales_staff_id) VALUES(200,1,1,'RC200',1,1000,2,1,?,5)", DATE.atStartOfDay());
        SalonRechargeOrder recharge = new SalonRechargeOrder(); recharge.setId(200L); recharge.setStoreId(1L); recharge.setSalesStaffId(5L); recharge.setPrincipalAmount(new BigDecimal("1000")); recharge.setRechargeNo("RC200"); recharge.setPayTime(DATE.atStartOfDay()); service.accrueRecharge(recharge);
        long originalId = report().getRecords().get(0).getId(); service.confirm(originalId);
        CommissionSettlementForm settlement = new CommissionSettlementForm(); settlement.setStoreId(1L); settlement.setPeriod("2026-10"); settlement.setReason("充值销售月结"); service.settle(settlement);
        jdbc.update("UPDATE salon_commission_rule SET refund_clawback=1 WHERE source_type='RECHARGE'");
        jdbc.update("INSERT INTO salon_recharge_refund(id,tenant_id,recharge_order_id,batch_id,member_id,store_id,refund_no,refund_type,principal_amount,gift_amount,frozen_amount,status,reason,success_time) VALUES(300,1,200,900,1,1,'RR300','RETURN_CARD',500,0,0,'SUCCESS','退卡',CURRENT_TIMESTAMP)");
        service.reverseRecharge(300L); service.reverseRecharge(300L);
        staffAmounts(200, 5, "30", "500", "500");
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM salon_commission_record WHERE direction='REFUND' AND commission_amount=0 AND face_amount=-500 AND labor_basis=-500 AND original_record_id=?", Integer.class, originalId).intValue());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM salon_commission_record WHERE id=? AND status='SETTLED' AND commission_amount=30 AND settlement_id IS NOT NULL", Integer.class, originalId).intValue());
    }
    @Test public void manualPricingProtectsExistingOwnersAndRefunds() {
        order(100, 1, "100", null);
        service.accrueOrder(100L);
        var input = new CommissionResolveForm();
        input.setAmount(new BigDecimal("25"));
        input.setReason("核对原工单");
        input.setStaffId(6L);
        Long id = report().getRecords().get(0).getId();
        assertThrows(RuntimeException.class, () -> service.resolve(id, input));
        input.setStaffId(5L);
        service.resolve(id, input);
        assertEquals("PENDING", service.detail(id).getStatus());
        assertThrows(RuntimeException.class, () -> service.resolve(id, input));
        service.confirm(id);
        refund(200,100,"50");
        amount("12.50", report().getCommissionAmount());
        order(101, 1, "70", null);
        jdbc.update("UPDATE salon_order_item SET staff_id=NULL WHERE order_id=101");
        service.accrueOrder(101L);
        Long other = report().getRecords().stream().filter(r -> r.getSourceId()==101L).findFirst().orElseThrow().getId();
        input.setStaffId(7L);
        assertThrows(RuntimeException.class, () -> service.resolve(other, input));
        input.setStaffId(5L);
        service.resolve(other, input);
        assertEquals(Long.valueOf(5L),service.detail(other).getStaffId());
    }

    @Test public void tieredPoolSplitsAfterPricingAndCountsOrdersOnce() {
        var tier = rule("SERVICE", "PERCENT", "0.1", "0.25");
        tier.setMode("TIERED");
        assertThrows(RuntimeException.class, () -> service.createRule(tier));
        tier.setTierThreshold(new BigDecimal("100"));
        tier.setTierRate(new BigDecimal("0.2"));
        publish(tier);
        order(100, 1, "150", 6L);
        jdbc.update("INSERT INTO salon_order_item(id,tenant_id,order_id,item_type,item_id,item_name,price,unit_price,quantity,subtotal,staff_id) VALUES(1101,1,100,1,2,'洗发',50,50,1,50,5)");
        service.accrueOrder(100L);
        var result = report();
        amount("25", result.getCommissionAmount());
        assertEquals(Long.valueOf(1), result.getVisits());
        amount("200", result.getAverageTicket());
        amount("162.50", result.getStaff().get(0).getAverageTicket());
        refund(300, 100, "150");
        amount("0", report().getCommissionAmount());
        assertEquals(Long.valueOf(1), report().getVisits());
    }

    @Test public void reportAggregatesFullScopeWhilePagingAndPreservesUnknownAmounts() {
        publish(rule("SERVICE", "PERCENT", "0.2", "0"));
        publish(rule("GOODS", "FIXED", "8", "0"));
        order(100, 1, "100", null); service.accrueOrder(100L);
        order(101, 2, "40", null); service.accrueOrder(101L);
        jdbc.update("INSERT INTO salon_commission_record(id,tenant_id,store_id,staff_id,staff_name,source_type,source_id,source_no,source_item_id,item_name,staff_role,face_amount,labor_basis,share,business_date,period,status,direction) VALUES(900,1,1,5,'主员工','RECHARGE',900,'RC900',0,'充值','SALES',200,200,1,?,'2026-10','NEEDS_RULE','ACCRUAL')", DATE);
        CommissionQuery q = new CommissionQuery(); q.setPeriod("2026-10"); q.setPageSize(1);
        var report = service.report(q);
        assertEquals(Long.valueOf(3), report.getTotal()); assertEquals(1, report.getRecords().size());
        assertEquals(Long.valueOf(2), report.getVisits());
        amount("70", report.getAverageTicket());
        amount("340", report.getFaceAmount()); amount("28", report.getCommissionAmount());
        assertEquals(Long.valueOf(1), report.getUnpricedCount()); assertEquals(3, report.getSources().size());
        amount("340", report.getStaff().get(0).getFaceAmount()); amount("28", report.getTrend().get(0).getCommissionAmount());
        Long first = report.getRecords().get(0).getId(); q.setPageNum(2);
        assertNotEquals(first, service.report(q).getRecords().get(0).getId());
        assertEquals(3, service.exportRecords(q).size());
        q.setSourceType("GOODS"); amount("8", service.report(q).getCommissionAmount());
    }

    @Test public void staffReportExportAndDetailCannotEscapeSelfOrStore() {
        publish(rule("SERVICE", "PERCENT", "0.2", "0.5"));
        order(100, 1, "100", 6L); service.accrueOrder(100L);
        var all = report().getRecords();
        Long other = all.stream().filter(r -> r.getStaffId().equals(6L)).findFirst().orElseThrow().getId();
        Long mine = all.stream().filter(r -> r.getStaffId().equals(5L)).findFirst().orElseThrow().getId();
        login(1, "STORE_STAFF");
        amount("10", report().getCommissionAmount());
        assertEquals(1, service.exportRecords(new CommissionQuery()).size());
        assertThrows(RuntimeException.class, () -> service.detail(other)); assertNotNull(service.detail(mine));
        CommissionQuery q = new CommissionQuery(); q.setStaffId(6L);
        assertEquals(Long.valueOf(0), service.report(q).getTotal());
        jdbc.update("UPDATE salon_commission_record SET store_id=2 WHERE staff_id=5");
        assertEquals(Long.valueOf(0), report().getTotal());
        assertThrows(RuntimeException.class, () -> service.detail(mine));
    }

}
