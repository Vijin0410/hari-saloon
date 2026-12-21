package com.wangjin.salon.service;

import com.wangjin.common.security.context.UserContext;
import com.wangjin.salon.service.model.form.*;
import com.wangjin.salon.service.model.query.AgendaQuery;
import com.wangjin.salon.service.model.query.RosterQuery;
import com.wangjin.salon.service.service.AgendaService;
import com.wangjin.salon.service.simulation.SimulationSupport;
import org.junit.*;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.file.*;
import java.sql.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import javax.sql.DataSource;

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
                    var day=LocalDate.now().plusDays(1);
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
                    var query = new RosterQuery();
                    query.setStoreId(1L);
                    query.setDate(day);
                    var initial = service.month(query);
                    assertEquals(1, initial.entries().size());
                    var original = List.of(initial.entries().get(0).getId());
                    var leave = new RosterForm.Day(5L, day, "LEAVE", original, List.of());
                    assertThrows(RuntimeException.class, () -> service.roster(new RosterForm(1L, List.of(leave))));
                    assertThrows(RuntimeException.class, () -> service.roster(new RosterForm(2L, List.of(leave))));
                    var change=new AgendaChangeForm(); change.setVersion(1); change.setReason("调整");
                    var shiftId=board.getEntries().get(0).getId();
                    assertThrows(RuntimeException.class,()->service.change(1L,shiftId,change,"REMOVE"));
                    var id=service.day(q).getEntries().get(1).getId();
                    UserContext.get().setPermissions(Set.of("biz:agenda:book"));
                    db.update("UPDATE salon_service SET duration=90 WHERE id=3");
                    q.setExcludeId(id);
                    assertEquals(45, service.day(q).getDuration().intValue());
                    assertTrue(service.day(q).getSlots().get(5L).contains("10:00"));
                    change.setWorkDay(day); change.setStartAt("10:00"); service.change(1L,id,change,"MOVE");
                    q.setExcludeId(null);
                    db.update("UPDATE salon_service SET duration=45 WHERE id=3");
                    var moved = service.day(q);
                    assertEquals("10:45", moved.getEntries().get(1).getEndAt());
                    assertTrue(moved.getSlots().get(5L).contains("09:15"));
                    assertFalse(moved.getSlots().get(5L).contains("09:30"));
                    assertFalse(moved.getSlots().get(5L).contains("10:00"));
                    assertThrows(RuntimeException.class, () -> {
                        book.setStartAt("10:00");
                        service.book(book);
                    });
                    assertThrows(RuntimeException.class,()->service.change(1L,id,change,"CANCEL"));
                    change.setVersion(2); service.change(1L,id,change,"CANCEL");
                    assertEquals(2,db.queryForObject("SELECT count(*) FROM salon_agenda_notice",Integer.class).intValue());
                    UserContext.get().setPermissions(Set.of("biz:agenda:book"));
                    assertEquals(1,service.day(q).getNotices().size());
                    assertThrows(RuntimeException.class,()->service.contacted(1L,db.queryForObject("SELECT min(id) FROM salon_agenda_notice",Long.class)));
                    service.contacted(1L,service.day(q).getNotices().get(0).getId());
                    assertTrue(service.day(q).getNotices().isEmpty());
                    change.setVersion(1); service.change(1L,shiftId,change,"REMOVE");
                    var firstDay = day.plusMonths(1).withDayOfMonth(1);
                    query.setDate(firstDay);
                    q.setWorkDay(firstDay);
                    var split = new RosterForm.Day(5L, firstDay, "SHIFT", List.of(), List.of(
                            new RosterForm.Period("09:00","11:00"), new RosterForm.Period("14:00","20:00")));
                    var rest = new RosterForm.Day(5L, firstDay.plusDays(1), "REST", List.of(), List.of());
                    var batch = new RosterForm(1L, List.of(split, rest));
                    service.roster(batch);
                    assertEquals(3, service.month(query).entries().size());
                    assertFalse(service.day(q).getSlots().get(5L).contains("10:30"));
                    assertTrue(service.day(q).getSlots().get(5L).contains("14:00"));
                    assertThrows(RuntimeException.class, () -> service.roster(batch));
                    var ids = service.day(q).getEntries().stream().map(r -> r.getId()).toList();
                    var holiday = new RosterForm.Day(5L, firstDay, "LEAVE", ids, List.of());
                    assertThrows(RuntimeException.class, () -> service.roster(new RosterForm(1L, List.of(holiday, rest))));
                    assertEquals(2, service.day(q).getEntries().size());
                    service.roster(new RosterForm(1L, List.of(holiday)));
                    assertTrue(service.day(q).getSlots().isEmpty());
                    assertEquals("LEAVE", service.day(q).getEntries().get(0).getKind());
                    assertThrows(RuntimeException.class, () -> service.change(1L, service.day(q).getEntries().get(0).getId(), change, "CANCEL"));
                    book.setWorkDay(firstDay);
                    assertThrows(RuntimeException.class, () -> service.book(book));
                    var walk = new WalkInForm();
                    walk.setStoreId(1L);
                    walk.setStaffId(5L);
                    walk.setServiceId(3L);
                    assertThrows(RuntimeException.class, () -> service.walkIn(walk));
                    var zone = ZoneId.of("Asia/Shanghai");
                    if (LocalTime.now(zone).isBefore(LocalTime.of(23, 13))) {
                        shift.setWorkDay(LocalDate.now(zone));
                        shift.setStartAt("00:00");
                        shift.setEndAt("23:59");
                        service.shift(shift);
                        q.setWorkDay(shift.getWorkDay());
                        assertEquals(1, service.day(q).getReception().size());
                        service.walkIn(walk);
                        assertThrows(RuntimeException.class, () -> service.walkIn(walk));
                        var current = service.day(q);
                        assertTrue(current.getReception().isEmpty());
                        var visit = current.getEntries().stream().filter(r -> r.isWalkIn()).findFirst().orElseThrow();
                        assertNull(visit.getPhone());
                        assertThrows(RuntimeException.class, () -> service.change(1L, visit.getId(), change, "MOVE"));
                        service.change(1L, visit.getId(), change, "CANCEL");
                        assertTrue(service.day(q).getNotices().isEmpty());
                        assertEquals(0, service.day(q).getReception().get(0).count());
                        assertEquals("调整", db.queryForObject("SELECT cancel_reason FROM salon_agenda WHERE walk_in", String.class));
                    }
                    q.setStoreId(2L); assertThrows(RuntimeException.class,()->service.day(q));
                }
            } finally {

                UserContext.clear();
                sql.execute("DROP SCHEMA " + schema + " CASCADE");
            }
        }
    }
}
