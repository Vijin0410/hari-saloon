package com.wangjin.salon.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.wangjin.common.mybatis.config.MybatisPlusConfig;
import com.wangjin.common.security.context.LoginUser;
import com.wangjin.common.security.context.UserContext;
import com.wangjin.salon.service.converter.ReconciliationConverterImpl;
import com.wangjin.salon.service.model.form.ReconcilePaymentForm;
import com.wangjin.salon.service.model.form.ReconcileRefundFeeForm;
import com.wangjin.salon.service.model.form.ReconStatementImportForm;
import com.wangjin.salon.service.model.vo.ReconStatementVO;
import com.wangjin.salon.service.service.MemberBalanceBatchService;
import com.wangjin.salon.service.service.PaymentReconciliationService;
import com.wangjin.salon.service.service.impl.PaymentReconciliationServiceImpl;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.*;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.*;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.PlatformTransactionManager;
import javax.sql.DataSource;
import java.math.BigDecimal;
import java.nio.file.*;
import java.sql.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** 真实 PostgreSQL、Mapper 和事务；仅批次领域服务以桩断言回填参数。只写本机随机临时 schema。 */
public class ReconciliationIntegrationTest {
    private static String baseUrl, user, password, schema, testUrl;
    private static AnnotationConfigApplicationContext context;
    private static JdbcTemplate jdbc;
    private PaymentReconciliationService reconciliation;
    private MemberBalanceBatchService batches;

    @Configuration
    @Import({MybatisPlusConfig.class, PaymentReconciliationServiceImpl.class, ReconciliationConverterImpl.class})
    @MapperScan("com.wangjin.salon.service.mapper")
    static class Config {
        @Bean DataSource dataSource() { return new DriverManagerDataSource(testUrl, user, password); }
        @Bean SqlSessionFactory sqlSessionFactory(DataSource ds, GlobalConfig global, MybatisPlusInterceptor interceptor) throws Exception {
            MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean(); factory.setDataSource(ds); factory.setGlobalConfig(global); factory.setPlugins(interceptor);
            MybatisConfiguration configuration = new MybatisConfiguration(); configuration.setMapUnderscoreToCamelCase(true); factory.setConfiguration(configuration);
            factory.setMapperLocations(new PathMatchingResourcePatternResolver().getResources("classpath*:/mapper/**/*.xml")); return factory.getObject();
        }
        @Bean PlatformTransactionManager transactionManager(DataSource ds) { return new DataSourceTransactionManager(ds); }
        @Bean MemberBalanceBatchService memberBalanceBatchService() { return mock(MemberBalanceBatchService.class); }
    }

    @BeforeClass public static void start() throws Exception {
        baseUrl=System.getenv("SALON_TEST_DB_URL"); user=System.getenv("SALON_TEST_DB_USER"); password=System.getenv("SALON_TEST_DB_PASSWORD");
        Assume.assumeTrue("未配置 SALON_TEST_DB_*，跳过真实 PostgreSQL 回归", hasText(baseUrl)&&hasText(user));
        if (!baseUrl.contains("127.0.0.1")&&!baseUrl.contains("localhost")) throw new IllegalStateException("只允许本机 PostgreSQL");
        schema="recon_test_"+UUID.randomUUID().toString().replace("-",""); testUrl=baseUrl+(baseUrl.contains("?")?"&":"?")+"currentSchema="+schema;
        try(Connection c=DriverManager.getConnection(baseUrl,user,password);Statement s=c.createStatement()) {
            s.execute("CREATE SCHEMA "+schema); s.execute("SET search_path TO "+schema);
            s.execute(Files.readString(Path.of("../hair-salon-boot/src/main/resources/schema.sql")));
            String migration=Files.readString(Path.of("../sql/migrate-stored-value-recon.sql")); s.execute(migration); s.execute(migration);
            s.execute(Files.readString(Path.of("../sql/migrate-activity-versioning.sql")));
            s.execute(Files.readString(Path.of("../sql/migrate-p7-commission.sql")));
        }
        context=new AnnotationConfigApplicationContext(Config.class); jdbc=new JdbcTemplate(context.getBean(DataSource.class));
    }
    @AfterClass public static void stop() throws Exception {
        if(context!=null)context.close();
        if(schema!=null&&hasText(baseUrl))try(Connection c=DriverManager.getConnection(baseUrl,user,password);Statement s=c.createStatement()){s.execute("DROP SCHEMA "+schema+" CASCADE");}
        UserContext.clear();
    }
    @Before public void seed() {
        login(1,"TENANT_ADMIN");
        jdbc.execute("TRUNCATE salon_recon_adjustment,salon_recon_statement_line,salon_recon_statement_batch,salon_pay_inbox,salon_pay_task,salon_refund_payment,salon_refund_order,salon_pay_record,salon_recharge_order,salon_order,salon_store_user,salon_store,salon_tenant_pay_config");
        jdbc.update("INSERT INTO salon_store(id,tenant_id,name,create_by) VALUES(1,1,'一号店',5),(2,1,'二号店',5),(3,2,'其他租户',5)");
        jdbc.update("INSERT INTO salon_store_user(id,tenant_id,store_id,user_id) VALUES(11,1,1,5)");
        jdbc.update("INSERT INTO salon_tenant_pay_config(id,tenant_id,channel,settle_type,mch_id,enabled,status) VALUES(21,1,'wxpay','self_merchant','mch-1',1,'active')");
        jdbc.update("INSERT INTO salon_recharge_order(id,tenant_id,store_id,member_id,recharge_no,status,principal_amount,gift_amount,pay_method,pay_time) VALUES(31,1,1,101,'R31',1,1000,200,2,?)",LocalDateTime.now().minusDays(1));
        jdbc.update("INSERT INTO salon_pay_record(id,tenant_id,biz_type,biz_id,channel,settle_type,out_trade_no,transaction_id,amount,payer_amount,status,paid_at,merchant_account_id) VALUES(41,1,1,31,'wxpay','self_merchant','R31-P','tx-31',1000,1000,'paid',?,'mch-1')",LocalDateTime.now().minusDays(1));
        reconciliation=context.getBean(PaymentReconciliationService.class); batches=context.getBean(MemberBalanceBatchService.class); reset(batches);
    }

    @Test public void importIsIdempotentAndConfirmsRechargeNetValue() {
        ReconStatementVO first=reconciliation.importStatement(bill(1L,"B-31"));
        ReconStatementVO second=reconciliation.importStatement(bill(1L,"B-31"));
        assertEquals(first.getId(),second.getId()); assertEquals(Integer.valueOf(1),second.getMatchedCount());
        assertEquals(1L,count("SELECT count(*) FROM salon_recon_statement_batch")); assertEquals(1L,count("SELECT count(*) FROM salon_recon_statement_line"));
        verify(batches,times(1)).confirmNetValue(eq(31L),eq(new BigDecimal("994.00")));
        assertEquals("CONFIRMED",text("SELECT fee_status FROM salon_pay_record WHERE id=41")); assertEquals("RECONCILED",text("SELECT recon_status FROM salon_pay_record WHERE id=41"));
    }
    @Test public void duplicateDifferentContentRetainsOriginalAndAudits() {
        reconciliation.importStatement(bill(1L,"B-31")); ReconStatementImportForm changed=bill(1L,"B-31"); changed.getLines().get(0).setFeeAmount(new BigDecimal("7.00")); changed.getLines().get(0).setMerchantAmount(new BigDecimal("993.00"));
        reconciliation.importStatement(changed); assertEquals(new BigDecimal("994.00"),amount("SELECT merchant_amount FROM salon_pay_record WHERE id=41"));
        assertEquals(1L,count("SELECT count(*) FROM salon_recon_adjustment WHERE adjustment_type='IMPORT_CONFLICT'"));
    }
    @Test public void concurrentSameBatchImportCreatesOneBatch() throws Exception {
        ExecutorService executor=Executors.newFixedThreadPool(2); CountDownLatch ready=new CountDownLatch(2),go=new CountDownLatch(1);
        Callable<Long> action=()->{login(1,"TENANT_ADMIN");ready.countDown();go.await();try{return reconciliation.importStatement(bill(1L,"B-C" )).getId();}finally{UserContext.clear();}};
        try { Future<Long>a=executor.submit(action),b=executor.submit(action); assertTrue(ready.await(10,TimeUnit.SECONDS));go.countDown();assertEquals(a.get(30,TimeUnit.SECONDS),b.get(30,TimeUnit.SECONDS)); }
        finally{executor.shutdownNow();}
        assertEquals(1L,count("SELECT count(*) FROM salon_recon_statement_batch"));assertEquals(1L,count("SELECT count(*) FROM salon_recon_adjustment WHERE adjustment_type='FEE_CONFIRM'"));
    }
    @Test public void storeAndTenantPermissionsIgnoreClientScope() {
        login(1,"STORE_MANAGER");assertThrows(RuntimeException.class,()->reconciliation.importStatement(bill(2L,"B-DENY")));
        ReconStatementVO accessible=reconciliation.importStatement(bill(1L,"B-YES"));assertNotNull(accessible.getId());
        login(2,"TENANT_ADMIN");assertThrows(RuntimeException.class,()->reconciliation.statementDetail(accessible.getId()));assertThrows(RuntimeException.class,()->reconciliation.reconcile(41L,manual()));
    }
    @Test public void manualConfirmationIsIdempotentAndSeparateFromReconStatus() {
        reconciliation.reconcile(41L,manual());reconciliation.reconcile(41L,manual());
        assertEquals("MANUAL_CONFIRMED",text("SELECT fee_status FROM salon_pay_record WHERE id=41"));assertEquals("PENDING",text("SELECT recon_status FROM salon_pay_record WHERE id=41"));
        assertEquals(1L,count("SELECT count(*) FROM salon_recon_adjustment"));verify(batches,times(1)).confirmNetValue(eq(31L),eq(new BigDecimal("994.00")));
    }
    @Test public void refundFeeZeroIsKnownAuditedAndCannotOverReturn() {
        refundSeed(); ReconcileRefundFeeForm zero=refundFee("0.00"); reconciliation.reconcileRefundFee(62L,zero);reconciliation.reconcileRefundFee(62L,zero);
        assertEquals(new BigDecimal("0.00"),amount("SELECT returned_fee_amount FROM salon_refund_payment WHERE id=62"));assertEquals(1L,count("SELECT count(*) FROM salon_recon_adjustment WHERE refund_payment_id=62"));
        assertThrows(RuntimeException.class,()->reconciliation.reconcileRefundFee(62L,refundFee("0.61")));assertEquals(new BigDecimal("100.00"),amount("SELECT amount FROM salon_refund_payment WHERE id=62"));
        reconciliation.reconcileRefundFee(62L,refundFee("0.40"));
        jdbc.update("INSERT INTO salon_refund_payment(id,tenant_id,refund_id,pay_method,amount,pay_record_id,channel,channel_status) VALUES(63,1,61,2,10,52,'wxpay','success')");
        assertThrows(RuntimeException.class,()->reconciliation.reconcileRefundFee(63L,refundFee("0.21")));
    }
    @Test public void invalidFractionalAmountsRollbackAllWrites() {
        ReconcilePaymentForm form=manual();form.setFeeAmount(new BigDecimal("6.001"));form.setMerchantAmount(new BigDecimal("993.999"));
        assertThrows(RuntimeException.class,()->reconciliation.reconcile(41L,form));assertEquals(0L,count("SELECT count(*) FROM salon_recon_adjustment"));
    }
    private void refundSeed(){
        jdbc.update("INSERT INTO salon_order(id,tenant_id,store_id,order_no,status,received_amount) VALUES(51,1,1,'O51',1,100)");
        jdbc.update("INSERT INTO salon_pay_record(id,tenant_id,biz_type,biz_id,channel,settle_type,out_trade_no,transaction_id,amount,status,fee_amount,merchant_amount,merchant_gross_amount,fee_status,merchant_account_id) VALUES(52,1,2,51,'wxpay','self_merchant','O51-P','tx-51',100,'paid',.60,99.40,100,'CONFIRMED','mch-1')");
        jdbc.update("INSERT INTO salon_refund_order(id,tenant_id,store_id,refund_no,order_id,refund_amount,status) VALUES(61,1,1,'RF61',51,100,1)");
        jdbc.update("INSERT INTO salon_refund_payment(id,tenant_id,refund_id,pay_method,amount,pay_record_id,channel,channel_status) VALUES(62,1,61,2,100,52,'wxpay','success')");
        assertNull(amount("SELECT returned_fee_amount FROM salon_refund_payment WHERE id=62"));assertEquals("PENDING",text("SELECT fee_status FROM salon_refund_payment WHERE id=62"));
    }
    private static ReconStatementImportForm bill(Long store,String no){
        ReconStatementImportForm f=new ReconStatementImportForm();f.setStoreId(store);f.setChannel("wxpay");f.setMerchantAccountId("mch-1");f.setStatementDate(LocalDate.now().minusDays(1));f.setStatementNo(no);f.setSourceFile("private://"+no);
        ReconStatementImportForm.Line l=new ReconStatementImportForm.Line();l.setTransactionId("tx-31");l.setOutTradeNo("R31-P");l.setAmount(new BigDecimal("1000.00"));l.setMerchantGrossAmount(new BigDecimal("1000.00"));l.setFeeAmount(new BigDecimal("6.00"));l.setMerchantAmount(new BigDecimal("994.00"));l.setSettleDate(LocalDate.now());l.setRawLine("fixture-31");f.setLines(new ArrayList<>(List.of(l)));return f;
    }
    private static ReconcilePaymentForm manual(){ReconcilePaymentForm f=new ReconcilePaymentForm();f.setMerchantAccountId("mch-1");f.setTransactionId("tx-31");f.setMerchantGrossAmount(new BigDecimal("1000.00"));f.setFeeAmount(new BigDecimal("6.00"));f.setMerchantAmount(new BigDecimal("994.00"));f.setReason("平台凭证审核");f.setEvidenceReference("private://evidence");return f;}
    private static ReconcileRefundFeeForm refundFee(String value){ReconcileRefundFeeForm f=new ReconcileRefundFeeForm();f.setReturnedFeeAmount(new BigDecimal(value));f.setReason("平台退款费用凭证审核");f.setEvidenceReference("private://refund-evidence");return f;}
    private static void login(long tenant,String role){UserContext.set(LoginUser.builder().userId(5L).tenantId(tenant).roles(Set.of(role)).build());}
    private static long count(String sql){return jdbc.queryForObject(sql,Long.class);}
    private static String text(String sql){return jdbc.queryForObject(sql,String.class);}
    private static BigDecimal amount(String sql){return jdbc.queryForObject(sql,BigDecimal.class);}
    private static boolean hasText(String value){return value!=null&&!value.isBlank();}
}
