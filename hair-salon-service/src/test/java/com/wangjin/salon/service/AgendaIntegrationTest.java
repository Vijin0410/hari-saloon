package com.wangjin.salon.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.wangjin.salon.service.model.form.*;
import com.wangjin.salon.service.service.CommissionService;
import com.wangjin.salon.service.service.FinanceService;
import com.wangjin.salon.service.model.query.FinanceQuery;
import com.wangjin.salon.service.model.query.MyWorkQuery;
import java.math.BigDecimal;
import com.wangjin.salon.service.model.query.AgendaQuery;
import com.wangjin.salon.service.service.AgendaService;
import com.wangjin.salon.service.simulation.SimulationSupport;
import org.junit.*;
import org.springframework.jdbc.core.JdbcTemplate;
import javax.sql.DataSource;
import java.nio.file.*;
import java.sql.*;
import java.util.UUID;
import static org.junit.Assert.*;

public class AgendaIntegrationTest {
    @Test public void bookingScopeAndConflicts() throws Exception {
        String url = System.getenv("SALON_TEST_DB_URL");
        Assume.assumeNotNull(url);
        String user = System.getenv("SALON_TEST_DB_USER"), password = System.getenv("SALON_TEST_DB_PASSWORD");
        String schema = "agenda_test_" + UUID.randomUUID().toString().replace("-", "");
        try (Connection conn = DriverManager.getConnection(url,user,password); Statement sql = conn.createStatement()) {
            sql.execute("CREATE SCHEMA " + schema);
            try {
                sql.execute("SET search_path TO " + schema);
                sql.execute(Files.readString(Path.of("../hair-salon-boot/src/main/resources/schema.sql")));
                sql.execute("INSERT INTO salon_store(id,tenant_id,name,create_by) VALUES(1,1,'测试',5),(2,1,'异店',9)");

                try(var context = SimulationSupport.createContext(url+(url.contains("?")?"&":"?")+"currentSchema="+schema,user,password)) {
                    var service=context.getBean(AgendaService.class);
                    var db=new JdbcTemplate(context.getBean(DataSource.class));
                    SimulationSupport.login(1,5,"STORE_STAFF");
                    db.update("INSERT INTO sys_user(id,tenant_id,username,password) VALUES(5,1,'main','test')");
                    db.update("INSERT INTO salon_store_user(id,tenant_id,store_id,user_id) VALUES(1,1,1,5)");
                    db.update("INSERT INTO salon_service(id,tenant_id,name,standard_price,duration) VALUES(3,1,'剪发',80,45)");
                    var day=java.time.LocalDate.now().plusDays(1);
                    var shift=new ShiftForm();
                    shift.setStoreId(1L); shift.setStaffId(5L); shift.setWorkDay(day);
                    shift.setStartAt("09:00"); shift.setEndAt("11:00");
                    service.shift(shift);
                    assertThrows(RuntimeException.class,()->service.shift(shift));
                    var q=new AgendaQuery();
                    q.setStoreId(1L); q.setWorkDay(day); q.setServiceId(3L);
                    var board=service.day(q);
                    assertEquals(6,board.getSlots().get(5L).size());
                    var book=new BookingForm();
                    book.setStoreId(1L); book.setStaffId(5L); book.setWorkDay(day);
                    book.setStartAt("10:30"); book.setGuest("顾客"); book.setPhone("13800000000"); book.setServiceId(3L);
                    assertThrows(RuntimeException.class,()->service.book(book));
                    book.setStartAt("09:15"); service.book(book);
                    assertThrows(RuntimeException.class,()->service.book(book));
                    var change=new AgendaChangeForm(); change.setVersion(1); change.setReason("调整");
                    var shiftId=board.getEntries().get(0).getId();
                    assertThrows(RuntimeException.class,()->service.change(1L,shiftId,change,"REMOVE"));
                    var id=service.day(q).getEntries().get(1).getId();
                    change.setWorkDay(day); change.setStartAt("10:00"); service.change(1L,id,change,"MOVE");
                    assertThrows(RuntimeException.class,()->service.change(1L,id,change,"CANCEL"));
                    change.setVersion(2); service.change(1L,id,change,"CANCEL");
                    assertEquals(2,db.queryForObject("SELECT count(*) FROM salon_agenda_notice",Integer.class).intValue());
                    com.wangjin.common.security.context.UserContext.get().setPermissions(java.util.Set.of("biz:agenda:book"));
                    assertEquals(1,service.day(q).getNotices().size());
                    assertThrows(RuntimeException.class,()->service.contacted(1L,db.queryForObject("SELECT min(id) FROM salon_agenda_notice",Long.class)));
                    service.contacted(1L,service.day(q).getNotices().get(0).getId());
                    assertTrue(service.day(q).getNotices().isEmpty());
                    change.setVersion(1); service.change(1L,shiftId,change,"REMOVE");
                    q.setStoreId(2L); assertThrows(RuntimeException.class,()->service.day(q));
                }
            } finally {

                com.wangjin.common.security.context.UserContext.clear();
                sql.execute("DROP SCHEMA " + schema + " CASCADE");
            }
        }
    }
}
