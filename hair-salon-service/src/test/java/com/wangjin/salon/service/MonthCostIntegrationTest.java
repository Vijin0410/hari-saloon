package com.wangjin.salon.service;

import com.wangjin.common.security.context.UserContext;
import com.wangjin.salon.service.model.form.*;
import com.wangjin.salon.service.model.query.MonthCostQuery;
import com.wangjin.salon.service.model.query.SalaryProfileQuery;
import com.wangjin.salon.service.service.MonthCostService;
import com.wangjin.salon.service.simulation.SimulationSupport;
import org.junit.*;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.nio.file.*;
import java.sql.*;
import java.time.YearMonth;
import java.util.UUID;
import javax.sql.DataSource;

import static org.junit.Assert.*;

public class MonthCostIntegrationTest {
    @Test public void salaryAndCost() throws Exception {
        String url = System.getenv("SALON_TEST_DB_URL");
        Assume.assumeNotNull(url);
        String user = System.getenv("SALON_TEST_DB_USER"), password = System.getenv("SALON_TEST_DB_PASSWORD");
        String schema = "cost_test_" + UUID.randomUUID().toString().replace("-", "");
        try (Connection conn = DriverManager.getConnection(url,user,password); Statement sql = conn.createStatement()) {
            sql.execute("CREATE SCHEMA " + schema);
            try {
                sql.execute("SET search_path TO " + schema);
                sql.execute(Files.readString(Path.of("../hair-salon-boot/src/main/resources/schema.sql")));
                sql.execute("INSERT INTO salon_store(id,tenant_id,name,create_by) VALUES(1,1,'测试',5),(2,1,'异店',9)");

                try(var context = SimulationSupport.createContext(url+(url.contains("?")?"&":"?")+"currentSchema="+schema,user,password)) {
                    var service=context.getBean(MonthCostService.class);
                    var db=new JdbcTemplate(context.getBean(DataSource.class));
                    SimulationSupport.login(1,5,"STORE_STAFF");
                    db.update("INSERT INTO sys_user(id,tenant_id,username,password) VALUES(5,1,'main','test')");
                    db.update("INSERT INTO salon_store_user(id,tenant_id,store_id,user_id) VALUES(1,1,1,5)");
                    db.update("INSERT INTO salon_service(id,tenant_id,name,standard_price,duration) VALUES(3,1,'剪发',80,45)");
                    var query=new MonthCostQuery();
                    query.setStoreId(1L);
                    query.setPeriod(YearMonth.now().minusMonths(1).toString());
                    var form=new MonthCostForm();
                    form.setStoreId(1L);form.setPeriod(query.getPeriod());form.setStaffId(5L);
                    form.setCategory("SALARY");form.setEvidence("P01");
                    form.setAmount(new BigDecimal("2000"));form.setGuarantee(new BigDecimal("3000"));
                    form.setBonus(new BigDecimal("200"));form.setDeduction(new BigDecimal("100"));form.setEmployer(new BigDecimal("300"));
                    var profile = new SalaryProfileForm();
                    profile.setStoreId(1L);
                    profile.setStaffId(5L);
                    profile.setEffectiveMonth(query.getPeriod());
                    profile.setMode("HOURLY");
                    profile.setRate(new BigDecimal("12.50"));
                    profile.setGuarantee(form.getGuarantee());
                    profile.setReason("核实工时");
                    service.createProfile(profile);
                    assertThrows(RuntimeException.class, () -> service.createProfile(profile));
                    var employee = new SalaryProfileQuery();
                    employee.setStoreId(1L);
                    employee.setStaffId(5L);
                    Long hourly = service.profiles(employee).get(0).getId();
                    profile.setEffectiveMonth(YearMonth.parse(query.getPeriod()).plusMonths(1).toString());
                    profile.setMode("MONTHLY");
                    profile.setRate(new BigDecimal("2000"));
                    service.createProfile(profile);
                    form.setProfileId(service.profiles(employee).get(0).getId());
                    assertThrows(RuntimeException.class, () -> service.add(form));
                    form.setProfileId(hourly);
                    form.setWorkHours(new BigDecimal("745"));
                    assertThrows(RuntimeException.class, () -> service.add(form));
                    form.setWorkHours(new BigDecimal("160.01"));
                    assertThrows(RuntimeException.class, () -> service.add(form));
                    form.setWorkHours(new BigDecimal("160"));
                    service.add(form);
                    service.voidProfile(employee, hourly);
                    assertThrows(RuntimeException.class,()->service.add(form));
                    assertEquals(0, service.report(query).getRows().get(0).getHourlyRate().compareTo(new BigDecimal("12.50")));
                    form.setProfileId(null);
                    form.setWorkHours(null);
                    var report=service.report(query);
                    var row=report.getRows().get(0);
                    assertEquals(0,row.getNet().compareTo(new BigDecimal("3100")));
                    assertEquals(0,report.getSalaries().compareTo(new BigDecimal("3500")));
                    service.mark(query,row.getId(),true);
                    assertThrows(RuntimeException.class,()->service.mark(query,row.getId(),false));
                    form.setCategory("RENT");form.setStaffId(null);form.setEvidence("R01");
                    form.setBonus(BigDecimal.ZERO);form.setGuarantee(BigDecimal.ZERO);
                    form.setDeduction(BigDecimal.ZERO);form.setEmployer(BigDecimal.ZERO);
                    service.add(form);
                    assertEquals(0,service.report(query).getEstimatedProfit().compareTo(new BigDecimal("-5500")));
                    Long salary = row.getId();
                    assertEquals(1, service.salaries(query.getPeriod()).size());
                    assertEquals(0, service.salaries(query.getPeriod()).get(0).getWorkHours().compareTo(new BigDecimal("160")));
                    service.submit(query, "已核实本期费用");
                    Long first = service.report(query).getHistory().get(0).getId();
                    assertThrows(RuntimeException.class, () -> service.submit(query, "重复送审"));
                    assertThrows(RuntimeException.class, () -> service.mark(query, service.report(query).getRows().get(0).getId(), false));
                    service.raiseIssue(query, salary, "补贴请复核");
                    assertThrows(RuntimeException.class, () -> service.raiseIssue(query, salary, "重复申请"));
                    assertThrows(RuntimeException.class, () -> service.review(query, first, true, "送审后出现异议"));
                    service.review(query, first, false, "退回核对");
                    var issue = service.report(query).getIssues().get(0);
                    service.resolve(query, issue.getId(), "补发50元");
                    assertEquals("补发50元", service.salaries(query.getPeriod()).get(0).getIssues().get(0).getReply());
                    var change = new MonthAdjustmentForm();
                    change.setKind("SALARY");
                    change.setCostId(salary);
                    change.setEvidence("A1");
                    change.setAmount(new BigDecimal("50"));
                    change.setReason("补贴");
                    service.adjust(query, change);
                    assertThrows(RuntimeException.class, () -> service.adjust(query, change));
                    assertEquals(0, service.salaries(query.getPeriod()).get(0).getNet().compareTo(new BigDecimal("3150")));
                    service.submit(query, "补发后复核");
                    Long version = service.report(query).getHistory().get(0).getId();
                    service.review(query, version, true, "通过");
                    assertFalse(service.report(query).isChanged());
                    assertThrows(RuntimeException.class, () -> service.submit(query, "无变化"));
                    assertThrows(RuntimeException.class, () -> service.add(form));
                    assertThrows(RuntimeException.class, () -> service.review(query, version, false, "已审核"));
                    change.setKind("EXPENSE");
                    change.setCostId(null);
                    change.setEvidence("A2");
                    service.adjust(query, change);
                    assertTrue(service.report(query).isChanged());
                    assertEquals(0, service.report(query).getEstimatedProfit().compareTo(new BigDecimal("-5600")));
                    service.submit(query, "后到费用");
                    service.review(query, service.report(query).getHistory().get(0).getId(), true, "重述通过");
                    assertEquals(0, service.snapshot(query, version).getEstimatedProfit().compareTo(new BigDecimal("-5550")));
                    assertEquals(3, service.report(query).getHistory().size());
                    var closed = service.overview(query.getPeriod());
                    assertEquals(1, closed.getStores().size());
                    assertEquals(0, closed.getStores().get(0).getClosedProfit().compareTo(new BigDecimal("-5600")));
                    assertEquals(0, closed.getEstimatedProfit().compareTo(new BigDecimal("-5600")));
                    db.update("""
                            INSERT INTO salon_commission_record(id,tenant_id,store_id,staff_id,source_type,source_id,
                                source_no,staff_role,share,commission_amount,business_date,period,status,direction,settlement_id)
                            VALUES(10,1,1,5,'SERVICE',10,'S10','MAIN',1,900,now(),?,'SETTLED','ACCRUAL',88)
                            """, query.getPeriod());
                    change.setKind("COMMISSION");
                    change.setCostId(salary);
                    change.setEvidence("C1");
                    change.setAmount(BigDecimal.ZERO);
                    service.adjust(query, change);
                    assertTrue(service.report(query).getBlockers().isEmpty());
                    db.update("""
                            INSERT INTO salon_commission_record(id,tenant_id,store_id,staff_id,source_type,source_id,
                                source_no,staff_role,share,commission_amount,business_date,period,status,direction,settlement_id)
                            VALUES(11,1,1,5,'SERVICE',11,'S11','MAIN',1,300,now(),?,'SETTLED','ACCRUAL',89)
                            """, query.getPeriod());
                    change.setEvidence("C2");
                    assertThrows(RuntimeException.class, () -> service.adjust(query, change));
                    change.setAmount(new BigDecimal("200"));
                    service.adjust(query, change);
                    change.setEvidence("C3");
                    assertThrows(RuntimeException.class, () -> service.adjust(query, change));
                    assertEquals(0, service.salaries(query.getPeriod()).get(0).getNet().compareTo(new BigDecimal("3350")));
                    db.update("INSERT INTO sys_user(id,tenant_id,username,password) VALUES(6,1,'joining','test')");
                    db.update("INSERT INTO salon_store_user(id,tenant_id,store_id,user_id) VALUES(2,1,1,6)");
                    form.setCategory("SALARY");
                    form.setStaffId(6L);
                    form.setEvidence("LATE");
                    assertThrows(RuntimeException.class, () -> service.add(form));
                    db.update("""
                            INSERT INTO salon_commission_record(id,tenant_id,store_id,staff_id,source_type,source_id,
                                source_no,staff_role,share,commission_amount,business_date,period,status,direction,settlement_id)
                            VALUES(12,1,1,6,'SERVICE',12,'S12','MAIN',1,100,now(),?,'SETTLED','ACCRUAL',90)
                            """, query.getPeriod());
                    service.add(form);
                    var late = service.report(query).getRows().stream()
                            .filter(r -> Long.valueOf(6L).equals(r.getStaffId())).findFirst().orElseThrow();
                    service.mark(query, late.getId(), true);
                    assertTrue(service.report(query).getBlockers().isEmpty());
                    assertEquals(0, service.snapshot(query, version).getEstimatedProfit().compareTo(new BigDecimal("-5550")));
                    SimulationSupport.login(1, 9, "TENANT_ADMIN");
                    assertTrue(service.salaries(query.getPeriod()).isEmpty());
                    assertThrows(RuntimeException.class, () -> service.raiseIssue(query, salary, "他人工资"));
                    SimulationSupport.login(1, 5, "STORE_STAFF");
                    query.setPeriod(YearMonth.now().toString());
                    form.setPeriod(query.getPeriod());
                    form.setStaffId(5L);
                    form.setEvidence("SHARED");
                    var a = new StoreWeightForm();
                    a.setStoreId(1L);
                    a.setWeight(1);
                    var b = new StoreWeightForm();
                    b.setStoreId(2L);
                    b.setWeight(2);
                    var split = new CostAllocationForm();
                    split.setCost(form);
                    split.setStores(java.util.List.of(b, a));
                    assertThrows(RuntimeException.class, () -> service.allocate(split));
                    SimulationSupport.login(1, 5, "TENANT_ADMIN");
                    assertThrows(RuntimeException.class, () -> service.allocate(split));
                    db.update("INSERT INTO salon_store_user(id,tenant_id,store_id,user_id) VALUES(3,1,2,5)");
                    assertEquals(0, service.preview(split).get(0).getAmount().compareTo(new BigDecimal("666.67")));
                    service.allocate(split);
                    assertThrows(RuntimeException.class, () -> service.allocate(split));
                    var part = service.report(query).getRows().get(0);
                    assertNotNull(part.getAllocationId());
                    assertThrows(RuntimeException.class, () -> service.mark(query, part.getId(), false));
                    query.setStoreId(2L);
                    var other = service.report(query).getRows().get(0);
                    assertEquals(part.getAllocationId(), other.getAllocationId());
                    var summary = service.overview(query.getPeriod());
                    assertEquals(2, summary.getStores().size());
                    assertEquals(0, summary.getSalaries().compareTo(form.getAmount()));
                    assertEquals(0, other.getAmount().add(part.getAmount()).compareTo(form.getAmount()));
                    db.update("UPDATE salon_month_cost SET paid_at=now(),paid_commission=0 WHERE id=?",part.getId());
                    assertThrows(RuntimeException.class, () -> service.voidAllocation(query, other.getId()));
                    assertEquals(other.getId(),service.report(query).getRows().get(0).getId());
                    db.update("UPDATE salon_month_cost SET paid_at=NULL WHERE id=?",part.getId());
                    service.voidAllocation(query, other.getId());
                    assertNull(service.report(query).getRows().get(0).getId());
                    form.setStaffId(null);
                    form.setCategory("UTILITY");
                    form.setAmount(new BigDecimal("100.01"));
                    service.allocate(split);
                    assertEquals(0, service.report(query).getExpenses().compareTo(new BigDecimal("66.67")));
                    assertEquals(0, service.overview(query.getPeriod()).getExpenses().compareTo(new BigDecimal("100.01")));
                    SimulationSupport.login(1, 6, "STORE_STAFF");
                    assertEquals(0, service.overview(query.getPeriod()).getExpenses().compareTo(new BigDecimal("33.34")));
                    query.setPeriod(YearMonth.now().minusMonths(1).toString());
                    assertThrows(RuntimeException.class, () -> service.snapshot(query, version));
                    assertThrows(RuntimeException.class,()->service.report(query));
                }
            } finally {

                UserContext.clear();
                sql.execute("DROP SCHEMA " + schema + " CASCADE");
            }
        }
    }
}
