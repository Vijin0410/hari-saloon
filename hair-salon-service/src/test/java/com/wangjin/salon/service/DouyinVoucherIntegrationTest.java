package com.wangjin.salon.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.wangjin.salon.service.model.form.*;
import com.wangjin.salon.service.service.CommissionService;
import com.wangjin.salon.service.service.FinanceService;
import com.wangjin.salon.service.model.query.FinanceQuery;
import com.wangjin.salon.service.model.query.MyWorkQuery;
import java.math.BigDecimal;
import com.wangjin.salon.service.model.query.DouyinVoucherQuery;
import com.wangjin.salon.service.service.DouyinVoucherService;
import com.wangjin.salon.service.simulation.SimulationSupport;
import org.junit.*;
import org.springframework.jdbc.core.JdbcTemplate;
import javax.sql.DataSource;
import java.nio.file.*;
import java.sql.*;
import java.util.UUID;
import static org.junit.Assert.*;

public class DouyinVoucherIntegrationTest {
    @Test public void singleUseScopeAndCancellation() throws Exception {
        String url = System.getenv("SALON_TEST_DB_URL");
        Assume.assumeNotNull(url);
        String user = System.getenv("SALON_TEST_DB_USER"), password = System.getenv("SALON_TEST_DB_PASSWORD");
        String schema = "dy_test_" + UUID.randomUUID().toString().replace("-", "");
        try (Connection conn = DriverManager.getConnection(url,user,password); Statement sql = conn.createStatement()) {
            sql.execute("CREATE SCHEMA " + schema);
            try {
                sql.execute("SET search_path TO " + schema);
                sql.execute(Files.readString(Path.of("../hair-salon-boot/src/main/resources/schema.sql")));
                sql.execute("INSERT INTO salon_store(id,tenant_id,name,create_by) VALUES(1,1,'测试',5),(2,1,'异店',9)");
                System.setProperty("SALON_DOUYIN_POI_1_1","DEMO");
                try(var context = SimulationSupport.createContext(url+(url.contains("?")?"&":"?")+"currentSchema="+schema,user,password)) {
                    var service = context.getBean(DouyinVoucherService.class);
                    var db = new JdbcTemplate(context.getBean(DataSource.class));
                    SimulationSupport.login(1,5,"STORE_STAFF");
                    db.update("INSERT INTO sys_user(id,tenant_id,username,password) VALUES(5,1,'main','test'),(6,1,'assistant','test')");
                    db.update("INSERT INTO salon_store_user(id,tenant_id,store_id,user_id) VALUES(1,1,1,5),(2,1,1,6)");
                    var form = new DouyinPrepareForm();
                    form.setStoreId(2L); form.setCode("880002");
                    assertThrows(RuntimeException.class, () -> service.prepare(form));
                    form.setStoreId(1L);
                    SimulationSupport.login(1,9,"TENANT_ADMIN");
                    assertThrows(RuntimeException.class, () -> service.prepare(form));
                    SimulationSupport.login(1,5,"STORE_STAFF");
                    var tickets = service.prepare(form);
                    assertEquals(2,tickets.size());
                    Long id = tickets.get(0).getId();
                    var q = new DouyinVoucherQuery(); q.setStoreId(1L);
                    assertEquals(0,service.page(q).getTotal());
                    var verify = new DouyinVerifyForm();
                    verify.setStaffId(5L);
                    verify.setAssistantId(6L);
                    var line = new DouyinLineForm();
                    line.setServiceId(3L); line.setAmount(new BigDecimal("50.00"));
                    var plan = new DouyinPlanForm();
                    plan.setItems(java.util.List.of(line));
                    db.update("INSERT INTO salon_service(id,tenant_id,name,standard_price) VALUES(3,1,'洗剪吹',80)");
                    SimulationSupport.login(2,5,"TENANT_ADMIN");
                    assertThrows(RuntimeException.class, () -> service.verify(id,verify));
                    SimulationSupport.login(1,5,"STORE_MANAGER");
                    db.update("UPDATE sys_user SET status=0 WHERE id=5");
                    assertThrows(RuntimeException.class, () -> service.verify(id,verify));
                    db.update("UPDATE sys_user SET status=1 WHERE id=5");
                    assertThrows(RuntimeException.class, () -> service.verify(id,verify));
                    verify.setPlanId(service.bind(id,plan).getPlanId());
                    var latest = service.bind(id,plan);
                    assertThrows(RuntimeException.class, () -> service.verify(id,verify));
                    verify.setPlanId(latest.getPlanId());
                    verify.setAssistantId(5L);
                    assertThrows(RuntimeException.class, () -> service.verify(id,verify));
                    verify.setAssistantId(6L);
                    var commission = context.getBean(CommissionService.class);
                    var rule = new CommissionRuleForm();
                    rule.setName("服务"); rule.setStoreId(1L); rule.setSourceType("SERVICE");
                    rule.setMode("PERCENT"); rule.setBasis("LABOR"); rule.setRate(new BigDecimal("0.2"));
                    rule.setAssistantShare(new BigDecimal("0.25")); rule.setRefundClawback(1);
                    rule.setStartDate(java.time.LocalDate.now().minusDays(1));
                    commission.publishRule(commission.createRule(rule));
                    db.update("ALTER TABLE salon_order ADD CONSTRAINT test_block CHECK (status!=1)");
                    assertThrows(RuntimeException.class, () -> service.verify(id,verify));
                    assertEquals("POSTING", service.page(q).getRecords().get(0).getStatus());
                    db.update("ALTER TABLE salon_order DROP CONSTRAINT test_block");
                    var verified = service.check(id);
                    assertThrows(RuntimeException.class, () -> service.check(id));
                    assertThrows(RuntimeException.class, () -> context.getBean(com.wangjin.salon.service.service.OrderRefundService.class)
                            .preview(verified.getOrderId(),BigDecimal.ONE));
                    assertEquals("VERIFIED", verified.getStatus());
                    assertEquals(verified.getVerifyId(),service.verify(id,verify).getVerifyId());
                    assertThrows(RuntimeException.class, () -> service.verify(tickets.get(1).getId(),verify));
                    var other = service.prepare(form).get(0);
                    assertThrows(RuntimeException.class, () -> service.verify(other.getId(),verify));
                    assertEquals(1,service.page(q).getTotal());
                    assertEquals(latest.getPlanId(),other.getPlanId());
                    assertEquals("DY"+id,verified.getOrderNo());
                    assertEquals(1,db.queryForObject("SELECT count(*) FROM salon_order",Integer.class).intValue());
                    assertEquals(1,db.queryForObject("SELECT count(*) FROM salon_order_item WHERE unit_price=80 AND subtotal=50",Integer.class).intValue());
                    var finance = context.getBean(FinanceService.class);
                    var query = new FinanceQuery();
                    query.setStoreId(1L);
                    var summary = finance.report(query).getSummary();
                    assertEquals(0,summary.getPendingAmount().compareTo(new BigDecimal("50")));
                    assertEquals(0,summary.getNetCashflow().signum());
                    assertEquals(0,summary.getConfirmedNetRevenue().signum());
                    var period = new MyWorkQuery();
                    period.setStartDate(verified.getVerifiedAt().toLocalDate());
                    period.setEndDate(period.getStartDate());
                    var work = commission.myWork(period);
                    assertEquals(1,work.getServiceCount());
                    assertEquals(0,work.getCommissionAmount().compareTo(new BigDecimal("7.50")));
                    assertFalse(context.getBean(ObjectMapper.class).writeValueAsString(verified).contains("Cipher"));
                    assertEquals("CANCELLED",service.cancel(id,"选错项目").getStatus());
                    assertEquals("VERIFIED",service.verify(other.getId(),verify).getStatus());
                    db.update("UPDATE salon_douyin_voucher SET verified_at=now()-interval '2 hours' WHERE id=?",other.getId());
                    assertThrows(RuntimeException.class, () -> service.cancel(other.getId(),"已超时"));
                    db.update("UPDATE salon_douyin_voucher SET status='CANCEL_UNKNOWN' WHERE id=?",other.getId());
                    assertEquals("CANCELLED",service.check(other.getId()).getStatus());
                    assertEquals(2,db.queryForObject("SELECT count(*) FROM salon_order WHERE status=3",Integer.class).intValue());
                    assertEquals(0,commission.myWork(period).getServiceCount());
                    assertEquals(0,commission.myWork(period).getCommissionAmount().signum());
                    assertEquals(0,finance.report(query).getSummary().getPendingAmount().signum());
                    assertEquals(0,finance.report(query).getSummary().getNetConsumption().signum());
                }
            } finally {
                System.clearProperty("SALON_DOUYIN_POI_1_1");
                com.wangjin.common.security.context.UserContext.clear();
                sql.execute("DROP SCHEMA " + schema + " CASCADE");
            }
        }
    }
}
