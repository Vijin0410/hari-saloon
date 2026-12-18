package com.wangjin.salon.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.wangjin.salon.service.model.form.DouyinPrepareForm;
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
                    SimulationSupport.login(2,5,"TENANT_ADMIN");
                    assertThrows(RuntimeException.class, () -> service.verify(id));
                    SimulationSupport.login(1,5,"STORE_MANAGER");
                    db.update("UPDATE sys_user SET status=0 WHERE id=5");
                    assertThrows(RuntimeException.class, () -> service.verify(id));
                    db.update("UPDATE sys_user SET status=1 WHERE id=5");
                    var verified = service.verify(id);
                    assertEquals("VERIFIED", verified.getStatus());
                    assertEquals(verified.getVerifyId(),service.verify(id).getVerifyId());
                    assertThrows(RuntimeException.class, () -> service.verify(tickets.get(1).getId()));
                    var other = service.prepare(form).get(0);
                    assertThrows(RuntimeException.class, () -> service.verify(other.getId()));
                    assertEquals(1,service.page(q).getTotal());
                    assertFalse(context.getBean(ObjectMapper.class).writeValueAsString(verified).contains("Cipher"));
                    assertEquals("CANCELLED",service.cancel(id,"选错项目").getStatus());
                    assertEquals("VERIFIED",service.verify(other.getId()).getStatus());
                    db.update("UPDATE salon_douyin_voucher SET verified_at=now()-interval '2 hours' WHERE id=?",other.getId());
                    assertThrows(RuntimeException.class, () -> service.cancel(other.getId(),"已超时"));
                    db.update("UPDATE salon_douyin_voucher SET status='CANCEL_UNKNOWN' WHERE id=?",other.getId());
                    assertEquals("CANCELLED",service.check(other.getId()).getStatus());
                    assertEquals(0,db.queryForObject("SELECT count(*) FROM salon_order",Integer.class).intValue());
                }
            } finally {
                System.clearProperty("SALON_DOUYIN_POI_1_1");
                com.wangjin.common.security.context.UserContext.clear();
                sql.execute("DROP SCHEMA " + schema + " CASCADE");
            }
        }
    }
}
