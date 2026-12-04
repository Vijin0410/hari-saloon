package com.wangjin.salon.service;

import org.junit.Test;
import java.nio.file.*;
import java.sql.*;
import java.util.UUID;
import static org.junit.Assert.*;

/** 完整DDL及生产种子、真实业务服务、随机PG schema；缺少数据库配置直接失败，不能静默跳过。 */
public class MemberDiscountSettlementIntegrationTest {
    @Test public void discountSettlementAndReportingScenarios() throws Exception {
        String base = System.getenv("SALON_TEST_DB_URL");
        assertNotNull("会员优惠验收需要本机 SALON_TEST_DB_URL，不允许跳过", base);
        String user = System.getenv("SALON_TEST_DB_USER"), password = System.getenv("SALON_TEST_DB_PASSWORD");
        String schema = "member_discount_test_" + UUID.randomUUID().toString().replace("-", "");
        Path root = Path.of("..").toAbsolutePath().normalize();
        Path output = root.resolve("hair-salon-service/target/business-simulation/member-discount/junit_" + UUID.randomUUID());
        try (Connection c = DriverManager.getConnection(base, user, password); Statement s = c.createStatement()) {
            s.execute("CREATE SCHEMA " + schema);
            try {
                s.execute("SET search_path TO " + schema);
                s.execute(Files.readString(root.resolve("hair-salon-boot/src/main/resources/schema.sql")));
                s.execute(Files.readString(root.resolve("hair-salon-boot/src/main/resources/init_data.sql")));
                String url = base + (base.contains("?") ? "&" : "?") + "currentSchema=" + schema;
                MemberDiscountSimulation.execute(url, user, password, "discount_test_" + UUID.randomUUID().toString().replace("-", ""),
                        "Test!" + UUID.randomUUID() + "7a", output);
            } finally {
                s.execute("SET search_path TO public");
                s.execute("DROP SCHEMA " + schema + " CASCADE");
            }
        }
    }
}
