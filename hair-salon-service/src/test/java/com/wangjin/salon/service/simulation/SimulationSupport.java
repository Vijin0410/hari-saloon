package com.wangjin.salon.service.simulation;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.OptimisticLockerInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wangjin.common.minio.service.MinioService;
import com.wangjin.common.mybatis.config.MybatisProperties;
import com.wangjin.common.mybatis.handler.MyMetaObjectHandler;
import com.wangjin.common.mybatis.handler.WjDataPermissionHandler;
import com.wangjin.common.mybatis.handler.WjTenantLineHandler;
import com.wangjin.common.redis.service.RedisService;
import com.wangjin.common.security.context.LoginUser;
import com.wangjin.common.security.context.TenantContext;
import com.wangjin.common.security.context.UserContext;
import com.wangjin.salon.service.config.PayProperties;
import com.wangjin.salon.service.model.form.*;
import com.wangjin.salon.service.pay.*;
import com.wangjin.salon.service.service.*;
import com.wangjin.salon.service.util.Sm4Cipher;
import com.wangjin.salon.system.cache.SystemCacheService;
import com.wangjin.salon.system.config.SalonProperties;
import com.wangjin.salon.system.model.bo.InitialStoreInfo;
import com.wangjin.salon.system.model.entity.SysRole;
import com.wangjin.salon.system.model.entity.SysTenant;
import com.wangjin.salon.system.model.entity.SysUser;
import com.wangjin.salon.system.model.form.RoleForm;
import com.wangjin.salon.system.model.form.TenantForm;
import com.wangjin.salon.system.model.form.UserForm;
import com.wangjin.salon.system.service.SysRoleService;
import com.wangjin.salon.system.service.SysTenantService;
import com.wangjin.salon.system.service.SysUserService;
import org.apache.ibatis.session.SqlSessionFactory;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

/**
 * 开发验收专用上下文和主数据。所有业务 Service、Mapper 与事务均使用真实实现。
 * 不自动执行 schema/seed、不清除现有数据；执行入口必须另外明确开启持久造数。
 */
public final class SimulationSupport {
    private SimulationSupport() { }

    /** 创建独立的非 Web 上下文，不启动定时任务，也不连接真实支付平台。 */
    public static AnnotationConfigApplicationContext createContext() {
        return new AnnotationConfigApplicationContext(Config.class);
    }

    /** 集成测试显式传入随机schema连接；配置仅存于本上下文，不改进程环境和其他测试。 */
    public static AnnotationConfigApplicationContext createContext(String url, String user, String password) {
        var context = new AnnotationConfigApplicationContext();
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("simulationDatabase",
                Map.of("SALON_SIM_DB_URL", url, "SALON_SIM_DB_USER", user, "SALON_SIM_DB_PASSWORD", password)));
        context.register(Config.class);
        context.refresh();
        return context;
    }

    @Configuration
    @EnableTransactionManagement
    @ComponentScan(basePackages = {
            "com.wangjin.salon.service.service.impl", "com.wangjin.salon.service.converter",
            "com.wangjin.salon.system.service.impl", "com.wangjin.salon.system.converter"
    })
    @Import({SalonStorePermissionService.class, OrderRefundConfirmExecutor.class,
            OrderPayConfirmExecutor.class, RechargePayConfirmExecutor.class,
            PayInboxService.class, PayInboxExecutor.class, PayConfirmDispatcher.class,
            PayInboxCompensateService.class, PayQueryCompensateService.class,
            RefundQueryCompensateService.class, Sm4Cipher.class})
    @MapperScan({"com.wangjin.salon.system.mapper", "com.wangjin.salon.service.mapper"})
    public static class Config {
        @Bean
        DataSource dataSource(Environment environment) {
            HikariConfig config = new HikariConfig();
            config.setJdbcUrl(environment.getRequiredProperty("SALON_SIM_DB_URL"));
            config.setUsername(environment.getRequiredProperty("SALON_SIM_DB_USER"));
            config.setPassword(environment.getRequiredProperty("SALON_SIM_DB_PASSWORD"));
            config.setMaximumPoolSize(3);
            config.setPoolName("acceptance-simulation");
            return new HikariDataSource(config);
        }

        @Bean
        SqlSessionFactory sqlSessionFactory(DataSource dataSource) throws Exception {
            MybatisProperties properties = new MybatisProperties();
            properties.setIgnoreTables(List.of("sys_tenant", "sys_user_role", "sys_role_menu",
                    "sys_menu", "sys_dict", "sys_dict_type"));
            MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
            interceptor.addInnerInterceptor(new OptimisticLockerInnerInterceptor());
            interceptor.addInnerInterceptor(new TenantLineInnerInterceptor(new WjTenantLineHandler(properties)));
            interceptor.addInnerInterceptor(new DataPermissionInterceptor(new WjDataPermissionHandler()));
            PaginationInnerInterceptor pagination = new PaginationInnerInterceptor(DbType.POSTGRE_SQL);
            pagination.setMaxLimit(1000L);
            interceptor.addInnerInterceptor(pagination);
            GlobalConfig global = new GlobalConfig();
            global.setMetaObjectHandler(new MyMetaObjectHandler());
            MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
            factory.setDataSource(dataSource);
            factory.setGlobalConfig(global);
            factory.setPlugins(interceptor);
            MybatisConfiguration configuration = new MybatisConfiguration();
            configuration.setMapUnderscoreToCamelCase(true);
            factory.setConfiguration(configuration);
            factory.setMapperLocations(new PathMatchingResourcePatternResolver()
                    .getResources("classpath*:/mapper/**/*.xml"));
            return factory.getObject();
        }

        @Bean PlatformTransactionManager transactionManager(DataSource source) {
            return new DataSourceTransactionManager(source);
        }
        @Bean TransactionTemplate transactions(PlatformTransactionManager manager) {
            return new TransactionTemplate(manager);
        }
        @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }
        @Bean SalonProperties salonProperties() { return new SalonProperties(); }
        @Bean ObjectMapper objectMapper() { return new ObjectMapper().findAndRegisterModules(); }

        // 缓存/文件/支付边界不参与财务运算，避免访问现有外部服务或真实资金。
        @Bean SystemCacheService systemCacheService() { return mock(SystemCacheService.class); }
        @Bean RedisService redisService() { return mock(RedisService.class); }
        @Bean MinioService minioService() { return mock(MinioService.class); }
        @Bean WxpayV3Verifier wxpayV3Verifier() { return mock(WxpayV3Verifier.class); }
        @Bean AlipayParamVerifier alipayParamVerifier() { return mock(AlipayParamVerifier.class); }
        @Bean PayProperties payProperties() {
            PayProperties properties = new PayProperties();
            properties.setSm4Key(java.util.UUID.randomUUID().toString().replace("-", ""));
            properties.setQueryEnabled(false);
            properties.setNotifyBaseUrl("https://simulation.invalid");
            return properties;
        }
        @Bean PayChannel simulationWechat() { return disabledChannel("wxpay"); }
        @Bean PayChannel simulationAlipay() { return disabledChannel("alipay"); }
    }

    private static PayChannel disabledChannel(String name) {
        PayChannel channel = mock(PayChannel.class, invocation -> {
            if (invocation.getMethod().getDeclaringClass() == Object.class) {
                return invocation.callRealMethod();
            }
            throw new IllegalStateException("模拟渠道未配置应答，禁止调用外部支付：" + name);
        });
        doReturn(name).when(channel).channel();
        return channel;
    }

    private static String requiredEnv(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) throw new IllegalStateException("缺少环境变量：" + name);
        return value;
    }

    /**
     * 静态资料索引。主员工顺序为 A1/A2/B1/B2，助理为 A/B，会员前35名归A、后35名归B。
     * 密码不进入该对象，避免输出索引时泄露凭证。
     */
    public record Dataset(long tenantId, long adminId, List<Long> storeIds,
                          List<Long> managerIds, List<Long> staffIds, List<Long> assistantIds,
                          long crossStaffId, List<Long> memberIds, List<Long> serviceIds,
                          List<Long> goodsIds, List<Long> activityIds, List<Long> ruleIds,
                          Map<String, Long> roleIds, Map<String, Long> userIds,
                          Map<Long, BigDecimal> servicePrices, Map<Long, BigDecimal> goodsPrices,
                          long baselineLevelId) { }

    /** 建立一个全新租户及静态资料；若编码已存在立即拒绝，不覆盖或清除历史资料。 */
    public static Dataset seed(AnnotationConfigApplicationContext context, String tenantCode, String password) {
        return seed(context, tenantCode, password, LocalDate.of(2026, 10, 1));
    }

    /** 历史模拟使活动和提成规则从同一业务起始日生效；旧基准入口日期保持不变。 */
    public static Dataset seed(AnnotationConfigApplicationContext context, String tenantCode, String password,
                               LocalDate businessStart) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(businessStart, "businessStart");
        if (tenantCode == null || !tenantCode.matches("[a-zA-Z0-9_]{1,64}")) {
            throw new IllegalArgumentException("验收租户编码必须为1至64位字母数字或下划线");
        }
        if (password == null || password.length() < 12) throw new IllegalArgumentException("验收密码至少12位");
        context.getBean(SalonProperties.class).setDefaultPassword(password);
        login(1L, 1L, "ROOT");
        SysTenantService tenants = context.getBean(SysTenantService.class);
        if (tenants.count(Wrappers.<SysTenant>lambdaQuery().eq(SysTenant::getCode, tenantCode)) != 0) {
            throw new IllegalStateException("验收租户编码已经存在，拒绝覆盖：" + tenantCode);
        }
        return context.getBean(TransactionTemplate.class).execute(status -> seedInTransaction(context, tenantCode, password, businessStart));
    }

    private static Dataset seedInTransaction(AnnotationConfigApplicationContext context, String code, String password, LocalDate businessStart) {
        SysTenantService tenants = context.getBean(SysTenantService.class);
        TenantForm tenant = new TenantForm();
        tenant.setCode(code);
        tenant.setName(code.contains("control") ? "验收对照品牌" : code.startsWith("discount")
                ? "会员优惠联动验收·" + java.time.YearMonth.from(businessStart) : "星禾美发·业务验收");
        tenant.setContact("验收管理员");
        tenant.setAdminUsername("accept_admin");
        tenant.setAdminNickname("验收租户管理员");
        tenant.setAdminPassword(password);
        tenant.setStatus(1);
        tenant.setRemark("开发业务验收专用；由真实业务服务生成数据，非生产营业资料");
        tenant.setSyncDictTypes(List.of("gender", "pay_method", "member_source"));
        tenant.setStore(new InitialStoreInfo("星禾美发·湖滨店", "ACCEPT_A", "13800001001", "杭州市西湖区验收路18号"));
        tenants.saveTenant(tenant);
        long tenantId = tenants.getOne(Wrappers.<SysTenant>lambdaQuery().eq(SysTenant::getCode, code)).getId();
        login(tenantId, 0L, "TENANT_ADMIN");
        SysUserService users = context.getBean(SysUserService.class);
        long adminId = users.getByUsername("accept_admin").getId();
        login(tenantId, adminId, "TENANT_ADMIN");
        users.changeOwnPassword(password, password);

        SalonStoreService stores = context.getBean(SalonStoreService.class);
        long storeA = stores.list().get(0).getId();
        StoreForm form = new StoreForm();
        form.setName("星禾美发·城西店");
        form.setCode("ACCEPT_B");
        form.setPhone("13800001002");
        form.setAddress("杭州市西湖区验收路68号");
        form.setBusinessHours("09:00—21:30");
        form.setOpenTime(LocalTime.of(9, 0));
        form.setCloseTime(LocalTime.of(21, 30));
        form.setStatus(1);
        form.setSort(2);
        form.setUserIds(List.of(adminId));
        long storeB = stores.saveStore(form);
        List<Long> storeIds = List.of(storeA, storeB);

        SysRoleService roles = context.getBean(SysRoleService.class);
        Map<String, Long> roleIds = new LinkedHashMap<>();
        for (SysRole role : roles.list()) roleIds.put(role.getCode(), role.getId());
        RoleForm assistantRole = new RoleForm();
        assistantRole.setName("助理");
        assistantRole.setCode("SALON_ASSISTANT");
        assistantRole.setOrderStaffType("ASSISTANT");
        assistantRole.setDataScope(4);
        assistantRole.setStatus(1);
        assistantRole.setSort(4);
        roles.saveRole(assistantRole);
        long assistantRoleId = roles.getOne(Wrappers.<SysRole>lambdaQuery().eq(SysRole::getCode, "SALON_ASSISTANT")).getId();
        roleIds.put("SALON_ASSISTANT", assistantRoleId);
        roles.updateRoleMenus(assistantRoleId, 1, roles.getRoleMenuIds(roleIds.get("STORE_STAFF"), 1));

        Map<String, Long> userIds = new LinkedHashMap<>();
        userIds.put("accept_admin", adminId);
        List<Long> managers = new ArrayList<>(), staff = new ArrayList<>(), assistants = new ArrayList<>();
        managers.add(createUser(context, tenantId, adminId, "manager_a", "湖滨店长·林岚", roleIds.get("STORE_MANAGER"), List.of(storeA), password, userIds));
        managers.add(createUser(context, tenantId, adminId, "manager_b", "城西店长·周宁", roleIds.get("STORE_MANAGER"), List.of(storeB), password, userIds));
        String[] usernames = {"stylist_a1", "stylist_a2", "stylist_b1", "stylist_b2"};
        String[] names = {"湖滨发型师·陈晨", "湖滨发型师·许悠", "城西发型师·方泽", "城西发型师·苏禾"};
        for (int i = 0; i < usernames.length; i++) {
            staff.add(createUser(context, tenantId, adminId, usernames[i], names[i], roleIds.get("STORE_STAFF"), List.of(storeIds.get(i / 2)), password, userIds));
        }
        assistants.add(createUser(context, tenantId, adminId, "assistant_a", "湖滨助理·小夏", assistantRoleId, List.of(storeA), password, userIds));
        assistants.add(createUser(context, tenantId, adminId, "assistant_b", "城西助理·小雨", assistantRoleId, List.of(storeB), password, userIds));
        long cross = createUser(context, tenantId, adminId, "stylist_cross", "跨店发型师·陆川", roleIds.get("STORE_STAFF"), storeIds, password, userIds);
        login(tenantId, adminId, "TENANT_ADMIN");

        MemberSettingsForm settings = new MemberSettingsForm();
        settings.setPointsEnabled(true);
        context.getBean(MemberSettingsService.class).update(settings);
        // 固定无折扣活动等级避免自动升级改变独立基准账本；其余复制模板完整保留。
        MemberLevelForm baseline = new MemberLevelForm();
        baseline.setName("验收基准档（不自动升级）");
        baseline.setLevelNo(900);
        baseline.setLevelType("ACTIVITY");
        baseline.setCardTemplate("lilac");
        baseline.setServiceDiscount(BigDecimal.ONE);
        baseline.setGoodsDiscount(BigDecimal.ONE);
        baseline.setPointRate(BigDecimal.ONE);
        baseline.setRechargeGiftRate(BigDecimal.ZERO);
        baseline.setStatus(1);
        baseline.setSort(100);
        long levelId = context.getBean(MemberLevelService.class).save(baseline);
        List<Long> members = new ArrayList<>();
        String[] surnames = {"陈", "林", "王", "李", "张", "周", "刘", "许", "赵", "孙"};
        String[] givenNames = {"悦", "宁", "然", "青", "夏", "嘉", "宇"};
        for (int i = 0; i < 70; i++) {
            MemberForm member = new MemberForm();
            member.setName(surnames[i % surnames.length] + givenNames[i / surnames.length] + String.format("%02d", i + 1));
            member.setPhone("139" + String.format("%08d", 80000000 + i));
            member.setGender(i % 2 + 1);
            member.setBirthday(LocalDate.of(1985 + i % 20, 1 + i % 12, 1 + i % 27));
            member.setStoreId(storeIds.get(i / 35));
            member.setLevelId(levelId);
            member.setStatus(1);
            member.setSource(i % 2 == 0 ? "1" : "2");
            member.setRemark("验收会员" + String.format("%02d", i + 1));
            members.add(context.getBean(SalonMemberService.class).saveMember(member));
        }

        ServiceCategoryForm serviceCategory = new ServiceCategoryForm();
        serviceCategory.setName("造型与养护"); serviceCategory.setStatus(1); serviceCategory.setSort(1);
        long serviceCategoryId = context.getBean(ServiceCategoryService.class).save(serviceCategory);
        GoodsCategoryForm goodsCategory = new GoodsCategoryForm();
        goodsCategory.setName("居家洗护与造型"); goodsCategory.setStatus(1); goodsCategory.setSort(1);
        long goodsCategoryId = context.getBean(GoodsCategoryService.class).save(goodsCategory);
        String[] serviceNames = {"清爽剪发", "精致洗剪吹", "头皮舒缓", "造型设计", "深层护理", "质感染发", "修护烫发", "头皮疗程", "个性设计烫", "高端烫染护理"};
        int[] serviceAmounts = {60, 80, 100, 120, 160, 200, 280, 360, 480, 600};
        String[] goodsNames = {"旅行洗发露", "定型喷雾", "护发精油", "头皮清洁液", "修护洗发水", "顺滑护发素", "发膜", "染后护理套装", "丰盈洗护套装", "修护精华", "专业吹风机", "高端养护礼盒"};
        int[] goodsAmounts = {39, 59, 79, 99, 129, 159, 199, 239, 299, 359, 499, 599};
        List<Long> serviceIds = new ArrayList<>(), goodsIds = new ArrayList<>();
        Map<Long, BigDecimal> servicePrices = new LinkedHashMap<>(), goodsPrices = new LinkedHashMap<>();
        for (int i = 0; i < serviceNames.length; i++) {
            ServiceItemForm item = new ServiceItemForm();
            item.setName(serviceNames[i]); item.setCategoryId(serviceCategoryId);
            item.setStandardPrice(BigDecimal.valueOf(serviceAmounts[i]));
            item.setDuration(30 + i * 15); item.setDiscountable(1); item.setCommissionable(1);
            item.setSort(i + 1); item.setStatus(1);
            long id = context.getBean(ServiceItemService.class).save(item);
            serviceIds.add(id); servicePrices.put(id, item.getStandardPrice());
        }
        for (int i = 0; i < goodsNames.length; i++) {
            GoodsForm goods = new GoodsForm();
            goods.setName(goodsNames[i]); goods.setCategoryId(goodsCategoryId);
            goods.setBarcode("ACCEPT" + String.format("%06d", i + 1));
            goods.setSalePrice(BigDecimal.valueOf(goodsAmounts[i]));
            goods.setCostPrice(BigDecimal.valueOf(goodsAmounts[i]).multiply(new BigDecimal("0.45")));
            goods.setStockQuantity(1000); goods.setDiscountable(1); goods.setCommissionable(1);
            goods.setSort(i + 1); goods.setStatus(1);
            long id = context.getBean(GoodsService.class).save(goods);
            goodsIds.add(id); goodsPrices.put(id, goods.getSalePrice());
        }
        List<Long> ruleIds = List.of(
                publishRule(context, "服务劳动提成20%", "SERVICE", "PERCENT", "0.20", "0.20", businessStart),
                publishRule(context, "商品每件提成5元", "GOODS", "FIXED", "5.00", "0", businessStart),
                publishRule(context, "充值销售提成2%", "RECHARGE", "PERCENT", "0.02", "0", businessStart));
        List<Long> activities = new ArrayList<>();
        activities.add(publishActivity(context, "充500送50", "500", "50", null, businessStart));
        activities.add(publishActivity(context, "充1000送200", "1000", "200", null, businessStart));
        activities.add(publishActivity(context, "充2000送500（赠送冻结3天）", "2000", "500", 3, businessStart));
        activities.add(publishActivity(context, "充3000送600", "3000", "600", null, businessStart));
        return new Dataset(tenantId, adminId, storeIds, List.copyOf(managers), List.copyOf(staff),
                List.copyOf(assistants), cross, List.copyOf(members), List.copyOf(serviceIds),
                List.copyOf(goodsIds), List.copyOf(activities), ruleIds, Map.copyOf(roleIds),
                Map.copyOf(userIds), Map.copyOf(servicePrices), Map.copyOf(goodsPrices), levelId);
    }

    private static long createUser(AnnotationConfigApplicationContext context, long tenantId, long adminId,
                                   String username, String nickname, long roleId, List<Long> stores,
                                   String password, Map<String, Long> ids) {
        login(tenantId, adminId, "TENANT_ADMIN");
        SysUserService service = context.getBean(SysUserService.class);
        UserForm form = new UserForm();
        form.setUsername(username); form.setNickname(nickname); form.setStatus(1);
        form.setRoleIds(List.of(roleId)); form.setStoreIds(stores);
        service.saveUser(form);
        SysUser user = service.getByUsername(username);
        ids.put(username, user.getId());
        login(tenantId, user.getId(), "STORE_STAFF");
        service.changeOwnPassword(password, password);
        return user.getId();
    }

    private static long publishRule(AnnotationConfigApplicationContext context, String name, String source,
                                    String mode, String value, String assistantShare, LocalDate businessStart) {
        CommissionRuleForm rule = new CommissionRuleForm();
        rule.setName(name); rule.setSourceType(source); rule.setMode(mode); rule.setBasis("LABOR");
        if ("FIXED".equals(mode)) rule.setFixedAmount(new BigDecimal(value));
        else rule.setRate(new BigDecimal(value));
        rule.setAssistantShare(new BigDecimal(assistantShare)); rule.setRefundClawback(1);
        rule.setStartDate(businessStart);
        CommissionService service = context.getBean(CommissionService.class);
        long id = service.createRule(rule); service.publishRule(id); return id;
    }

    private static long publishActivity(AnnotationConfigApplicationContext context, String name,
                                        String threshold, String gift, Integer frozenDays, LocalDate businessStart) {
        RechargeActivityForm activity = new RechargeActivityForm();
        activity.setName(name); activity.setThresholdAmount(new BigDecimal(threshold));
        activity.setGiftMode("FIXED"); activity.setGiftAmount(new BigDecimal(gift));
        activity.setFreezeMode(frozenDays == null ? "NONE" : "DAYS");
        activity.setFreezeDays(frozenDays); activity.setPrincipalUsableWhenFrozen(1);
        activity.setGiftIndependentUse(1); activity.setNearExpiryPriority(1);
        activity.setAllowMemberDiscount(1); activity.setAllowPoints(1); activity.setAllowOtherDiscount(1);
        activity.setStartTime(businessStart.atStartOfDay()); activity.setStatus(1);
        activity.setSort(new BigDecimal(threshold).intValueExact());
        RechargeActivityService service = context.getBean(RechargeActivityService.class);
        long id = service.save(activity); service.publish(id); return id;
    }

    /** 仅用于验收执行线程的登录身份；不生成JWT，不影响应用中已登录用户。 */
    public static void login(long tenantId, long userId, String... roles) {
        TenantContext.clear();
        UserContext.set(LoginUser.builder().tenantId(tenantId).userId(userId)
                .username("acceptance-simulator").nickname("业务验收模拟器")
                .dataScope(1).roles(Set.of(roles)).build());
    }
}
