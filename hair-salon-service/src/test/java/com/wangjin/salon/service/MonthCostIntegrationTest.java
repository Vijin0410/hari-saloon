package com.wangjin.salon.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.wangjin.salon.service.model.form.*;
import com.wangjin.salon.service.service.CommissionService;
import com.wangjin.salon.service.service.FinanceService;
import com.wangjin.salon.service.model.query.FinanceQuery;
import com.wangjin.salon.service.model.query.MyWorkQuery;
import java.math.BigDecimal;
import com.wangjin.salon.service.model.query.MonthCostQuery;
import com.wangjin.salon.service.service.MonthCostService;
import com.wangjin.salon.service.simulation.SimulationSupport;
import org.junit.*;
import org.springframework.jdbc.core.JdbcTemplate;
import javax.sql.DataSource;
import java.nio.file.*;
import java.sql.*;
import java.util.UUID;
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
                    query.setPeriod(java.time.YearMonth.now().minusMonths(1).toString());
                    var form=new MonthCostForm();
                    form.setStoreId(1L);form.setPeriod(query.getPeriod());form.setStaffId(5L);
                    form.setCategory("SALARY");form.setEvidence("P01");
                    form.setAmount(new BigDecimal("2000"));form.setGuarantee(new BigDecimal("3000"));
                    form.setBonus(new BigDecimal("200"));form.setDeduction(new BigDecimal("100"));form.setEmployer(new BigDecimal("300"));
                    service.add(form);
                    assertThrows(RuntimeException.class,()->service.add(form));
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
                    query.setStoreId(2L);
                    assertThrows(RuntimeException.class,()->service.report(query));
                }
            } finally {

                com.wangjin.common.security.context.UserContext.clear();
                sql.execute("DROP SCHEMA " + schema + " CASCADE");
            }
        }
    }
}
