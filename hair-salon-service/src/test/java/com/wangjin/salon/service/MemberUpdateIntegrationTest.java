package com.wangjin.salon.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.wangjin.common.security.context.LoginUser;
import com.wangjin.common.security.context.UserContext;
import com.wangjin.salon.service.model.form.MemberUpdateForm;
import com.wangjin.salon.service.service.SalonMemberService;
import com.wangjin.salon.service.simulation.SimulationSupport;
import jakarta.validation.Validation;
import org.junit.*;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import javax.sql.DataSource;

import static org.junit.Assert.*;

/** 隔离PG验证JSON三态、真实更新SQL、资产保护和跨店拒绝。 */
public class MemberUpdateIntegrationTest {
    private static AnnotationConfigApplicationContext context;
    private static JdbcTemplate jdbc;
    private static String schema;
    private static ObjectMapper json;
    private SalonMemberService members;

    @BeforeClass public static void start() throws Exception {
        String base = System.getenv("SALON_TEST_DB_URL");
        assertNotNull("需要本机测试数据库，不允许静默跳过", base);
        schema = "member_update_test_" + UUID.randomUUID().toString().replace("-", "");
        try (Connection c = connect(); Statement s = c.createStatement()) {
            s.execute("CREATE SCHEMA " + schema); s.execute("SET search_path TO " + schema);
            s.execute(Files.readString(Path.of("../hair-salon-boot/src/main/resources/schema.sql")));
        }
        context = SimulationSupport.createContext(base + (base.contains("?") ? "&" : "?") + "currentSchema=" + schema,
                System.getenv("SALON_TEST_DB_USER"), System.getenv("SALON_TEST_DB_PASSWORD"));
        jdbc = new JdbcTemplate(context.getBean(DataSource.class));
        json = new ObjectMapper().findAndRegisterModules();
    }
    private static Connection connect() throws Exception {
        return DriverManager.getConnection(System.getenv("SALON_TEST_DB_URL"), System.getenv("SALON_TEST_DB_USER"), System.getenv("SALON_TEST_DB_PASSWORD"));
    }
    @AfterClass public static void stop() throws Exception {
        if (context != null) context.close();
        if (schema != null) try (Connection c = connect(); Statement s = c.createStatement()) { s.execute("DROP SCHEMA " + schema + " CASCADE"); }
        UserContext.clear();
    }
    @Before public void seed() {
        UserContext.set(LoginUser.builder().userId(5L).tenantId(1L).roles(Set.of("TENANT_ADMIN")).build());
        jdbc.execute("TRUNCATE salon_member,salon_store,salon_store_user");
        jdbc.update("INSERT INTO salon_store(id,tenant_id,name,status,create_by) VALUES(1,1,'本店',1,9),(2,1,'另一店',1,9)");
        jdbc.update("INSERT INTO salon_store_user(id,tenant_id,store_id,user_id) VALUES(1,1,1,5)");
        jdbc.update("INSERT INTO salon_member(id,tenant_id,store_id,name,phone,gender,birthday,level_id,source,status,remark,balance,points) VALUES(10,1,1,'原姓名','13912345678',1,'1990-01-01',100,'1',1,'原备注',88,120)");
        members = context.getBean(SalonMemberService.class);
    }
    private void update(String body) throws Exception { members.updateMember(10L, json.readValue(body, MemberUpdateForm.class)); }

    @Test public void absentKeepsExplicitNullClearsAndConcreteValuesReplace() throws Exception {
        update("{\"name\":\"新姓名\"}");
        var row = members.getById(10L);
        assertEquals("新姓名", row.getName()); assertEquals("13912345678", row.getPhone()); assertEquals(Long.valueOf(100), row.getLevelId());
        update("{\"phone\":null,\"birthday\":null,\"levelId\":null,\"source\":null,\"remark\":null}");
        row = members.getById(10L);
        assertNull(row.getPhone()); assertNull(row.getBirthday()); assertNull(row.getLevelId()); assertNull(row.getSource()); assertNull(row.getRemark());
        assertEquals(0, new BigDecimal("88").compareTo(row.getBalance())); assertEquals(Integer.valueOf(120), row.getPoints());
        update("{\"phone\":\"13812345678\",\"remark\":\"新备注\"}");
        assertEquals("13812345678", members.getById(10L).getPhone()); assertEquals("新备注", members.getById(10L).getRemark());
    }
    @Test public void emptyObjectDoesNotClearAndOtherStoreCannotBeAssigned() throws Exception {
        update("{}"); assertEquals("原备注", members.getById(10L).getRemark());
        UserContext.set(LoginUser.builder().userId(5L).tenantId(1L).roles(Set.of("STORE_STAFF")).build());
        assertThrows(RuntimeException.class, () -> update("{\"storeId\":2}"));
        jdbc.update("UPDATE salon_member SET store_id=2 WHERE id=10");
        assertThrows(RuntimeException.class, () -> update("{\"name\":\"越权\"}"));
    }
    @Test public void validationAllowsOmissionAndClearButRejectsInvalidFields() throws Exception {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertTrue(validator.validate(json.readValue("{}", MemberUpdateForm.class)).isEmpty());
            assertTrue(validator.validate(json.readValue("{\"phone\":null,\"birthday\":null}", MemberUpdateForm.class)).isEmpty());
            for (String body : List.of("{\"phone\":\"123\"}", "{\"name\":null}", "{\"name\":\" \"}", "{\"storeId\":null}", "{\"status\":2}", "{\"gender\":5}", "{\"birthday\":\"2099-01-01\"}")) {
                assertFalse(body, validator.validate(json.readValue(body, MemberUpdateForm.class)).isEmpty());
            }
        }
    }
}
