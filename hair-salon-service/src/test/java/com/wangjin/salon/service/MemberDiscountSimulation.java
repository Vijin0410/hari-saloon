package com.wangjin.salon.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.wangjin.common.security.context.UserContext;
import com.wangjin.salon.service.mapper.*;
import com.wangjin.salon.service.model.entity.*;
import com.wangjin.salon.service.model.form.*;
import com.wangjin.salon.service.model.query.*;
import com.wangjin.salon.service.model.vo.*;
import com.wangjin.salon.service.pay.*;
import com.wangjin.salon.service.service.*;
import com.wangjin.salon.service.simulation.SimulationLedger;
import com.wangjin.salon.service.simulation.SimulationSupport;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import javax.sql.DataSource;
import java.math.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.function.Supplier;
import static com.wangjin.salon.service.simulation.SimulationSupport.login;
import static org.mockito.Mockito.*;

/**
 * 独立手算优惠验收。期望先于业务执行写入，货币使用十进制字符串；
 * 不调用生产计价、资金分配、财报SQL或提成算法构造期望。
 * 支付/退款/积分/储值/财报/提成均为真实实现，外部渠道仅使用本机Mockito桩。
 */
public final class MemberDiscountSimulation {
    private final AnnotationConfigApplicationContext context;
    private final JdbcTemplate db;
    private final SimulationSupport.Dataset data;
    private final Path output;
    private final String runId;
    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();
    private final SimulationLedger ledger = new SimulationLedger();
    private final List<Map<String,Object>> comparisons = new ArrayList<>(), inputs = new ArrayList<>(), expected = new ArrayList<>();
    private final Map<String,String> coverage = new LinkedHashMap<>();
    private String scenario;
    private LocalDateTime time;
    private int caseIndex;
    private long member, level;
    private BigDecimal expectedServiceRate=m("0.9"),expectedGoodsRate=m("0.8");
    private final long store, service, noDiscount, memberPrice, secondService, goods;
    private final LocalDate start, end;

    private MemberDiscountSimulation(AnnotationConfigApplicationContext context, SimulationSupport.Dataset data, Path output, LocalDate start) {
        this.context=context; this.data=data; this.output=output; runId=output.getFileName().toString();
        this.start=start; this.end=start.plusMonths(2);
        db=new JdbcTemplate(context.getBean(DataSource.class));
        store=data.storeIds().get(0); service=data.serviceIds().get(2); noDiscount=data.serviceIds().get(3);
        memberPrice=data.serviceIds().get(4); secondService=data.serviceIds().get(5); goods=data.goodsIds().get(0);
        db.update("UPDATE salon_service SET standard_price=100,member_price=NULL,discountable=1 WHERE tenant_id=?",data.tenantId());
        db.update("UPDATE salon_service SET discountable=0 WHERE id=?",noDiscount);
        db.update("UPDATE salon_service SET member_price=90 WHERE id=?",memberPrice);
        db.update("UPDATE salon_goods SET sale_price=50 WHERE id=?",goods);
        for(long id:data.storeIds())ledger.registerStore(id);
    }
    public static void main(String[] args) throws Exception {
        execute(env("SALON_SIM_DB_URL"),env("SALON_SIM_DB_USER"),env("SALON_SIM_DB_PASSWORD"),
                env("SALON_DISCOUNT_TENANT"),env("SALON_DISCOUNT_PASSWORD"),Path.of(env("SALON_DISCOUNT_OUTPUT")),
                LocalDate.parse(System.getenv().getOrDefault("SALON_DISCOUNT_START_DATE","2026-10-01")));
    }
    private static String env(String name) { return Objects.requireNonNull(System.getenv(name),name); }
    public static void execute(String url,String user,String password,String tenant,String loginPassword,Path output) throws Exception {
        execute(url,user,password,tenant,loginPassword,output,LocalDate.of(2026,10,1));
    }
    public static void execute(String url,String user,String password,String tenant,String loginPassword,Path output,LocalDate start) throws Exception {
        if(start.getDayOfMonth()!=1 || start.plusMonths(2).isAfter(LocalDate.now(ZoneId.of("Asia/Shanghai")))) {
            throw new IllegalArgumentException("业务起始日须为历史月份首日，且两个月后的退款日不能晚于今天");
        }
        Files.createDirectories(output);
        try(var context=SimulationSupport.createContext(url,user,password)) {
            var seedTime=start.minusMonths(1).atTime(9,0);
            var data=SimulationTime.at(seedTime,()->SimulationSupport.seed(context,tenant,loginPassword,start));
            var simulation=new MemberDiscountSimulation(context,data,output,start);
            simulation.run();
        } finally { UserContext.clear(); }
    }
    private <T>T bean(Class<T> type){return context.getBean(type);}
    private <T>T at(Supplier<T> action){return SimulationTime.at(time,action);}
    private void atRun(Runnable action){SimulationTime.run(time,action);}
    private static BigDecimal m(String s){return new BigDecimal(s);}
    private BigDecimal amount(String sql,Object...args){return db.queryForObject(sql,BigDecimal.class,args);}
    private int number(String sql,Object...args){return db.queryForObject(sql,Integer.class,args);}
    private void eq(String metric,Object wanted,Object actual) {
        boolean pass;
        BigDecimal delta=null;
        if(wanted instanceof Number && actual instanceof Number){
            var a=new BigDecimal(wanted.toString());var b=new BigDecimal(actual.toString());delta=b.subtract(a);pass=delta.signum()==0;
        }else pass=Objects.equals(wanted,actual);
        var c=new LinkedHashMap<String,Object>(); c.put("runId",runId);c.put("scenarioId",scenario);c.put("metric",metric);
        c.put("expected",wanted);c.put("actual",actual);c.put("delta",delta);c.put("passed",pass);comparisons.add(c);
    }
    private void money(String metric,String wanted,BigDecimal actual){eq(metric,m(wanted),actual);}
    private void deny(String name,Runnable action){
        boolean rejected=false;try{atRun(action);}catch(RuntimeException ex){rejected=true;}
        eq("rejected/"+name,true,rejected);
    }
    private void test(String id,Runnable action){
        scenario=id; member=data.memberIds().get(caseIndex);time=start.plusDays(caseIndex++).atTime(10,0);
        expectedServiceRate=m("0.9");expectedGoodsRate=m("0.8");
        login(data.tenantId(),data.adminId(),"TENANT_ADMIN");
        int before=comparisons.size();
        try{
            var settings=new MemberSettingsForm();settings.setPointsEnabled(true);bean(MemberSettingsService.class).update(settings);
            MemberLevelForm f=new MemberLevelForm();f.setName(id+"九折八折测试档");f.setLevelNo(1000+caseIndex);
            f.setLevelType("ACTIVITY");f.setCardTemplate("lilac");f.setServiceDiscount(m("0.90"));f.setGoodsDiscount(m("0.80"));
            f.setPointRate(m("1.20"));f.setRechargeGiftRate(BigDecimal.ZERO);f.setStatus(1);f.setSort(1000+caseIndex);
            level=at(()->bean(MemberLevelService.class).save(f));
            db.update("UPDATE salon_member SET level_id=?,remark=? WHERE id=? AND tenant_id=?",level,"会员优惠验收场景 "+id,member,data.tenantId());
            inputs.add(Map.of("scenarioId",id,"memberId",member,"levelId",level,"time",time,"serviceDiscount","0.90","goodsDiscount","0.80","pointRate","1.20"));
            action.run();
            coverage.put(id,comparisons.subList(before,comparisons.size()).stream().allMatch(c->Boolean.TRUE.equals(c.get("passed")))?"PASS":"FAIL");
        }catch(Exception|AssertionError ex){
            eq("scenarioException",null,ex.getClass().getSimpleName()+": "+ex.getMessage());coverage.put(id,"ERROR");
        }
    }
    private void points(int points){atRun(()->bean(MemberAssetService.class).changePoints(member,points,4,"MANUAL",null,null,LocalDate.of(2027,1,31),"优惠验收初始积分"));}
    private OrderSaveForm.OrderItemForm line(int type,long item,String price,int qty,boolean assistant){
        var f=new OrderSaveForm.OrderItemForm();f.setItemType(type);f.setItemId(item);f.setPrice(m(price));f.setQuantity(qty);
        f.setStaffId(data.staffIds().get(0));if(assistant)f.setAssistantId(data.assistantIds().get(0));return f;
    }
    private OrderSaveForm form(Long memberId,OrderSaveForm.OrderItemForm...items){
        var f=new OrderSaveForm();f.setStoreId(store);f.setMemberId(memberId);f.setRemark("优惠验收 "+scenario);f.setItems(List.of(items));return f;
    }
    private OrderPayForm payment(String value,int points,int method){
        var f=new OrderPayForm();f.setUsePoints(points);f.setCashReceived(method==1?m(value):BigDecimal.ZERO);
        if(m(value).signum()==0)f.setPayments(List.of());
        else {var p=new OrderPayForm.OrderPaymentForm();p.setPayMethod(method);p.setAmount(m(value));f.setPayments(List.of(p));}
        return f;
    }
    private long save(Long memberId,String gross,String discount,String payable,OrderSaveForm.OrderItemForm...items){
        // 必须在调用业务前保存独立期望；ID只用于定位实际，不反向生成期望。
        var e=new LinkedHashMap<String,Object>(); e.put("scenarioId",scenario);e.put("time",time);e.put("itemAmount",gross);e.put("discountAmount",discount);e.put("payableAmount",payable);
        e.put("lines",Arrays.stream(items).map(i->Map.of("itemId",i.getItemId(),"price",i.getPrice(),"quantity",i.getQuantity())).toList());expected.add(e);
        long id=at(()->bean(OrderService.class).savePending(form(memberId,items)));e.put("orderId",id);
        checkPrice(id,gross,discount,payable);
        var actual=bean(OrderService.class).getDetail(id).getItems();eq("lines/count",items.length,actual.size());
        for(int index=0;index<items.length;index++){
            var input=items[index];var row=actual.get(index);
            BigDecimal rate=memberId==null||input.getItemId()==noDiscount?BigDecimal.ONE:input.getItemType()==1?expectedServiceRate:expectedGoodsRate;
            BigDecimal subtotal=input.getPrice().multiply(BigDecimal.valueOf(input.getQuantity())).multiply(rate).setScale(2,RoundingMode.HALF_UP);
            String prefix="order/"+id+"/item/"+row.getId()+"/";
            eq(prefix+"itemId",input.getItemId(),row.getItemId());eq(prefix+"price",input.getPrice(),row.getPrice());eq(prefix+"quantity",input.getQuantity(),row.getQuantity());eq(prefix+"rate",rate,row.getDiscountRate());eq(prefix+"subtotal",subtotal,row.getSubtotal());
        }
        return id;
    }
    private void checkPrice(long id,String gross,String discount,String payable){
        var actual=db.queryForMap("SELECT order_no,item_amount,discount_amount,payable_amount FROM salon_order WHERE id=?",id);
        String prefix="order/"+actual.get("order_no")+"/";
        money(prefix+"stored.itemAmount",gross,(BigDecimal)actual.get("item_amount"));money(prefix+"stored.discountAmount",discount,(BigDecimal)actual.get("discount_amount"));money(prefix+"stored.payable",payable,(BigDecimal)actual.get("payable_amount"));
        var detail=at(()->bean(OrderService.class).getDetail(id));
        money(prefix+"detail.itemAmount",gross,detail.getItemAmount());money(prefix+"detail.discountAmount",discount,detail.getDiscountAmount());money(prefix+"detail.payable",payable,detail.getPayableAmount());eq(prefix+"auditPending",false,detail.getPricingAuditPending());
        var q=new OrderPageQuery();q.setKeywords(detail.getOrderNo());
        var page=at(()->bean(OrderService.class).getPage(q));eq(prefix+"list.count",1L,page.getTotal());
        money(prefix+"list.discount",discount,page.getRecords().get(0).getDiscountAmount());
    }
    private void pay(long id,Long memberId,String received,int used,int method,String face,String principal,String gift,boolean unknown){
        var e=new LinkedHashMap<String,Object>();e.put("scenarioId",scenario);e.put("orderId",id);e.put("received",received);e.put("points",used);e.put("face",face);e.put("principal",principal);e.put("gift",gift);expected.add(e);
        atRun(()->bean(OrderService.class).pay(id,payment(received,used,method)));
        recordPaid(id,memberId,received,used,method,face,principal,gift,unknown);
    }
    private void recordPaid(long id,Long memberId,String received,int used,int method,String face,String principal,String gift,boolean unknown){
        var d=bean(OrderService.class).getDetail(id);String p="order/"+d.getOrderNo()+"/";
        money(p+"received",received,d.getReceivedAmount());eq(p+"points",used,d.getPointDeductPoints());
        eq(p+"pointAmount",BigDecimal.valueOf(used,2),d.getPointDeductAmount());
        money(p+"nonPointPayments",received,amount("SELECT COALESCE(SUM(amount),0) FROM salon_order_payment WHERE order_id=? AND pay_method<>7",id));
        money(p+"lineSubtotal",face,amount("SELECT SUM(subtotal) FROM salon_order_item WHERE order_id=? AND deleted=0",id));
        // 当前实现只为余额核销保存逐行支付构成；现金/纯积分财报从原行快照取劳动额。
        if(method==5)money(p+"lineSettlement.labor",face,amount("SELECT SUM(labor_base) FROM salon_order_line_settlement WHERE order_id=?",id));
        money(p+"funding.principal",principal,amount("SELECT COALESCE(SUM(principal_amount),0) FROM salon_balance_allocation WHERE order_id=? AND direction='CONSUME'",id));
        money(p+"funding.gift",gift,amount("SELECT COALESCE(SUM(gift_amount),0) FROM salon_balance_allocation WHERE order_id=? AND direction='CONSUME'",id));
        BigDecimal external=method==5?BigDecimal.ZERO:m(received),gross=external.add(m(principal));
        Map<String,BigDecimal> metrics=new LinkedHashMap<>();metrics.put("consumptionAmount",m(received));metrics.put("faceAmount",m(face));metrics.put("pointAmount",BigDecimal.valueOf(used,2));metrics.put("externalInflow",external);metrics.put("principalConsumed",m(principal));metrics.put("giftConsumed",m(gift));metrics.put("grossRevenue",gross);metrics.put("confirmedNetRevenue",unknown?BigDecimal.ZERO:gross);metrics.put("pendingAmount",unknown?gross:BigDecimal.ZERO);
        if(unknown)metrics.put("unreconciledAmount",external);
        ledger.add(time,store,"ORDER",id,d.getOrderNo(),memberId,metrics);
        if(m(principal).signum()!=0||m(gift).signum()!=0)ledger.add(time,store,"ASSET",id,d.getOrderNo(),memberId,Map.of("principalChange",m(principal).negate(),"giftChange",m(gift).negate()));
    }
    private void commission(long id,String face,String pool,boolean assistant){
        var rows=db.queryForList("SELECT staff_id,face_amount,labor_basis,commission_amount,direction,status FROM salon_commission_record WHERE source_id=? AND source_type IN ('SERVICE','GOODS') AND direction='ACCRUAL' ORDER BY staff_id",id);
        eq("commission/"+id+"/count",m(pool).signum()==0?0:assistant?2:1,rows.size());
        if(rows.isEmpty())return;
        var main=rows.stream().filter(r->Objects.equals(r.get("staff_id"),data.staffIds().get(0))).findFirst().orElseThrow();
        BigDecimal mainFace=assistant?m(face).multiply(m("0.8")).setScale(2,RoundingMode.HALF_UP):m(face);
        BigDecimal mainPool=assistant?m(pool).multiply(m("0.8")).setScale(2,RoundingMode.HALF_UP):m(pool);
        eq("commission/main.face",mainFace,main.get("face_amount"));eq("commission/main.pool",mainPool,main.get("commission_amount"));
        if(assistant){var a=rows.stream().filter(r->Objects.equals(r.get("staff_id"),data.assistantIds().get(0))).findFirst().orElseThrow();eq("commission/assistant.face",m(face).subtract(mainFace),a.get("face_amount"));eq("commission/assistant.pool",m(pool).subtract(mainPool),a.get("commission_amount"));}
    }
    private FinanceReportVO report(LocalDate start,LocalDate end,Long storeId){
        var q=new FinanceQuery();q.setStartDate(start);q.setEndDate(end);q.setStoreId(storeId);return bean(FinanceService.class).report(q);
    }
    private void dailyFinance(String received,String face,String points,String income,String pending){
        var r=report(time.toLocalDate(),time.toLocalDate(),store);var s=r.getSummary();
        money("finance/consumption",received,s.getConsumptionAmount());money("finance/face",face,s.getFaceAmount());money("finance/points",points,s.getPointAmount());money("finance/gross",income,s.getGrossRevenue());money("finance/pending",pending,s.getPendingAmount());
        if(m(pending).signum()==0)money("finance/net",income,s.getNetRevenue());else eq("finance/net",null,s.getNetRevenue());
        money("finance/trend.amount",received,r.getTrend().get(0).getAmount());
        // 单服务场景独立核对项目/会员排行，不能只看汇总碰巧相等。
        if(r.getServices().size()==1){var item=r.getServices().get(0);money("finance/item.face",face,item.getAmount());money("finance/item.gross",income,item.getGrossRevenue());money("finance/item.pending",pending,item.getPendingAmount());}
        if(r.getMembers().size()==1)money("finance/member.received",received,r.getMembers().get(0).getAmount());
    }
    private long activity(String threshold,String gift,int allowDiscount,int allowPoints){
        var f=new RechargeActivityForm();f.setName(scenario+"充值测试");f.setThresholdAmount(m(threshold));f.setGiftMode("FIXED");f.setGiftAmount(m(gift));
        f.setFreezeMode("NONE");f.setPrincipalUsableWhenFrozen(1);f.setGiftIndependentUse(1);f.setNearExpiryPriority(1);
        f.setAllowMemberDiscount(allowDiscount);f.setAllowPoints(allowPoints);f.setAllowOtherDiscount(1);f.setStatus(1);f.setSort(caseIndex);
        f.setStartTime(time.minusMinutes(1));f.setEndTime(time.plusHours(1));
        return at(()->{long id=bean(RechargeActivityService.class).save(f);bean(RechargeActivityService.class).publish(id);return id;});
    }
    private void recharge(String principal,String gift){
        var f=new RechargeCreateForm();f.setMemberId(member);f.setAmount(m(principal));f.setPayMethod(1);f.setSalesStaffId(data.staffIds().get(0));
        long id=at(()->bean(RechargeOrderService.class).create(f));
        money("recharge/gift",gift,amount("SELECT gift_amount FROM salon_recharge_order WHERE id=?",id));
        ledger.add(time,store,"RECHARGE",id,"RECHARGE-"+id,member,Map.of("rechargeAmount",m(principal),"rechargeGift",m(gift),"externalInflow",m(principal)));
        ledger.add(time,store,"ASSET",id,"RECHARGE-"+id,member,Map.of("principalChange",m(principal),"giftChange",m(gift)));
    }
    private long anchor(boolean balance){
        points(1000);
        if(balance){activity("100","25",1,1);recharge("100","25");}
        long id=save(member,"100","10","90",line(1,service,"100",1,true));
        pay(id,member,"80",1000,balance?5:1,"90",balance?"64":"0",balance?"16":"0",false);
        eq("member/points",96,number("SELECT points FROM salon_member WHERE id=?",member));
        money("member/cumulative","80",amount("SELECT total_consume_amount FROM salon_member WHERE id=?",member));
        eq("reward/points",96,number("SELECT SUM(change_points) FROM salon_member_point_log WHERE biz_type='ORDER' AND biz_id=? AND change_type=1",id));
        commission(id,"90","18",true);dailyFinance("80","90","10",balance?"64":"80","0");
        if(balance){money("balance/principal","36",amount("SELECT principal_balance FROM salon_member_balance WHERE member_id=?",member));money("balance/gift","9",amount("SELECT gift_balance FROM salon_member_balance WHERE member_id=?",member));money("finance/external.inclRecharge","100",report(time.toLocalDate(),time.toLocalDate(),store).getSummary().getExternalInflow());}
        return id;
    }
    private OrderRefundVO refund(long order,String cash,int returned,int clawback,String principal,String gift){
        var f=new OrderRefundForm();f.setRefundAmount(m(cash));f.setReason("会员折扣验收 "+scenario);
        var r=at(()->bean(OrderRefundService.class).apply(order,f));eq("refund/status",1,r.getStatus());money("refund/cash",cash,r.getRefundAmount());eq("refund/returnedPoints",returned,r.getPointRefundPoints());eq("refund/clawback",clawback,r.getPointClawbackPoints());
        var d=bean(OrderService.class).getDetail(order);BigDecimal ext=m(cash).subtract(m(principal)).subtract(m(gift)),rev=ext.add(m(principal));
        ledger.add(time,store,"REFUND",r.getId(),r.getRefundNo(),member,Map.of("refundAmount",m(cash),"refundFaceAmount",m(cash).add(BigDecimal.valueOf(returned,2)),"externalRefund",ext,"principalConsumed",m(principal).negate(),"giftConsumed",m(gift).negate(),"grossRevenue",rev.negate(),"confirmedNetRevenue",rev.negate()));
        if(m(principal).signum()!=0||m(gift).signum()!=0)ledger.add(time,store,"ASSET",r.getId(),r.getRefundNo(),member,Map.of("principalChange",m(principal),"giftChange",m(gift)));
        return r;
    }
    private void run() throws Exception {
        try{
            test("D01",()->{long id=save(null,"100","0","100",line(1,service,"100",1,false));pay(id,null,"100",0,1,"100","0","0",false);dailyFinance("100","100","0","100","0");});
            test("D02",()->{long id=save(member,"100","10","90",line(1,service,"100",1,false));pay(id,member,"90",0,1,"90","0","0",false);dailyFinance("90","90","0","90","0");});
            test("D03",()->{long id=save(member,"100","0","100",line(1,noDiscount,"100",1,false));pay(id,member,"100",0,1,"100","0","0",false);});
            test("D04",()->{long id=save(member,"200","30","170",line(1,service,"100",1,false),line(2,goods,"50",2,false));pay(id,member,"170",0,1,"170","0","0",false);});
            test("D05",()->{long id=save(member,"200","20","180",line(1,noDiscount,"100",1,false),line(2,goods,"50",2,false));pay(id,member,"180",0,1,"180","0","0",false);});
            test("D06",()->{long id=save(member,"90","9","81",line(1,memberPrice,"90",1,false));money("line/unitPrice","90",bean(OrderService.class).getDetail(id).getItems().get(0).getUnitPrice());pay(id,member,"81",0,1,"81","0","0",false);});
            test("D07",()->{long svc=data.serviceIds().get(0);db.update("UPDATE salon_service SET standard_price=60 WHERE id=?",svc);long id=save(member,"100","10","90",line(1,svc,"100",1,false));money("manual/markup","40",amount("SELECT SUM((price-unit_price)*quantity) FROM salon_order_item WHERE order_id=?",id));pay(id,member,"90",0,1,"90","0","0",false);});
            test("D08",()->{long id=save(null,"80","0","80",line(1,service,"80",1,false));pay(id,null,"80",0,1,"80","0","0",false);});
            test("D09",()->{long id=save(member,"0.10","0.00","0.10",line(1,service,"0.05",1,false),line(1,secondService,"0.05",1,false));eq("line/count",2,bean(OrderService.class).getDetail(id).getItems().size());pay(id,member,"0.10",0,1,"0.10","0","0",false);});
            test("D10",()->{long id=save(member,"0.10","0.01","0.09",line(1,service,"0.05",2,false));pay(id,member,"0.09",0,1,"0.09","0","0",false);});
            test("D11",()->{long a=save(member,"100","10","90",line(1,service,"100",1,false));long b=save(member,"100","10","90",line(1,service,"100",1,false));db.update("UPDATE salon_member_level SET service_discount=0.8 WHERE id=?",level);pay(a,member,"90",0,1,"90","0","0",false);atRun(()->bean(OrderService.class).updatePending(b,form(member,line(1,service,"100",1,false))));checkPrice(b,"100","20","80");pay(b,member,"80",0,1,"80","0","0",false);});
            test("D12",()->{expectedServiceRate=BigDecimal.ONE;for(String rate:Arrays.asList(null,"1","0")){db.update("UPDATE salon_member_level SET service_discount=? WHERE id=?",rate==null?null:m(rate),level);long id=save(member,"100","0","100",line(1,service,"100",1,false));pay(id,member,"100",0,1,"100","0","0",false);}for(String rate:List.of("-0.1","1.1")){db.update("UPDATE salon_member_level SET service_discount=? WHERE id=?",m(rate),level);deny("invalidRate"+rate,()->bean(OrderService.class).savePending(form(member,line(1,service,"100",1,false))));}});
            test("D13",()->anchor(false));test("D14",()->anchor(true));
            test("B01-points-disabled",()->{points(1000);var f=new MemberSettingsForm();f.setPointsEnabled(false);bean(MemberSettingsService.class).update(f);long id=save(member,"100","10","90",line(1,service,"100",1,false));deny("disabledPoints",()->bean(OrderService.class).pay(id,payment("80",1000,1)));pay(id,member,"90",0,1,"90","0","0",false);eq("noReward",1000,number("SELECT points FROM salon_member WHERE id=?",member));f.setPointsEnabled(true);bean(MemberSettingsService.class).update(f);});
            test("B02-invalid-redemption",()->{points(1000);long id=save(member,"100","10","90",line(1,service,"100",1,false));for(int use:List.of(99,1001,9001))deny("points"+use,()->bean(OrderService.class).pay(id,payment("80",use,1)));eq("rollback/status",0,number("SELECT status FROM salon_order WHERE id=?",id));eq("rollback/points",1000,number("SELECT points FROM salon_member WHERE id=?",member));eq("rollback/paymentCount",0,number("SELECT count(*) FROM salon_order_payment WHERE order_id=?",id));eq("rollback/commissionCount",0,number("SELECT count(*) FROM salon_commission_record WHERE source_id=?",id));long guest=save(null,"100","0","100",line(1,service,"100",1,false));deny("guestPoints",()->bean(OrderService.class).pay(guest,payment("90",1000,1)));});
            test("B03-pure-points",()->{points(9000);long id=save(member,"100","10","90",line(1,service,"100",1,false));pay(id,member,"0",9000,1,"90","0","0",false);eq("rewardZero",0,number("SELECT points FROM salon_member WHERE id=?",member));refund(id,"0",9000,0,"0","0");eq("pointsRestored",9000,number("SELECT points FROM salon_member WHERE id=?",member));});
            test("B04-full-refund",()->{long id=anchor(false);refund(id,"80",1000,96,"0","0");eq("pointsRestored",1000,number("SELECT points FROM salon_member WHERE id=?",member));money("commission/refundPool","-18",amount("SELECT SUM(commission_amount) FROM salon_commission_record WHERE source_id=? AND direction='REFUND'",id));money("cumulative/notReverted","80",amount("SELECT total_consume_amount FROM salon_member WHERE id=?",member));deny("duplicateRefund",()->{var f=new OrderRefundForm();f.setRefundAmount(m("80"));f.setReason("重复退款");bean(OrderRefundService.class).apply(id,f);});});
            test("B05-partial-refund",()->{long id=anchor(false);refund(id,"30",375,36,"0","0");money("commission/firstRefund","-6.75",amount("SELECT SUM(commission_amount) FROM salon_commission_record WHERE source_id=? AND direction='REFUND'",id));refund(id,"50",625,60,"0","0");eq("pointsRestored",1000,number("SELECT points FROM salon_member WHERE id=?",member));money("commission/totalRefund","-18",amount("SELECT SUM(commission_amount) FROM salon_commission_record WHERE source_id=? AND direction='REFUND'",id));});
            test("B06-balance-refund",()->{long id=anchor(true);refund(id,"80",1000,96,"64","16");money("balance/principalRestored","100",amount("SELECT principal_balance FROM salon_member_balance WHERE member_id=?",member));money("balance/giftRestored","25",amount("SELECT gift_balance FROM salon_member_balance WHERE member_id=?",member));money("finance/netRevenue","0",report(time.toLocalDate(),time.toLocalDate(),store).getSummary().getNetRevenue());});
            test("B07-activity-restrictions",()->{points(1000);activity("100","25",0,0);recharge("100","25");long id=save(member,"100","10","90",line(1,service,"100",1,false));pay(id,member,"80",1000,5,"90","80","0",false);money("restrictedGiftPreserved","25",amount("SELECT gift_balance FROM salon_member_balance WHERE member_id=?",member));long b=save(member,"30","3","27",line(1,service,"30",1,false));deny("insufficientEligibleBalance",()->bean(OrderService.class).pay(b,payment("27",0,5)));eq("rejection/status",0,number("SELECT status FROM salon_order WHERE id=?",b));activity("101","25",1,1);recharge("101","25");pay(b,member,"27",0,5,"27","25.61","1.39",false);});
            test("B08-fixed-commission",()->{long id=save(member,"100","20","80",line(2,goods,"50",2,false));pay(id,member,"80",0,1,"80","0","0",false);commission(id,"80","10",false);});
            test("B09-noncommissionable",()->{long svc=data.serviceIds().get(8);db.update("UPDATE salon_service SET commissionable=0 WHERE id=?",svc);long id=save(member,"100","10","90",line(1,svc,"100",1,false));pay(id,member,"90",0,1,"90","0","0",false);commission(id,"90","0",false);db.update("UPDATE salon_service SET commissionable=1 WHERE id=?",svc);atRun(()->bean(CommissionService.class).accrueOrder(id));commission(id,"90","0",false);});
            test("B10-disabled-level",()->{expectedServiceRate=BigDecimal.ONE;db.update("UPDATE salon_member_level SET status=0 WHERE id=?",level);long id=save(member,"100","0","100",line(1,service,"100",1,false));pay(id,member,"100",0,1,"100","0","0",false);eq("disabledLevel/pointsFallback",100,number("SELECT points FROM salon_member WHERE id=?",member));});
            test("B11-deleted-level",()->{expectedServiceRate=BigDecimal.ONE;db.update("UPDATE salon_member_level SET deleted=1 WHERE id=?",level);long id=save(member,"100","0","100",line(1,service,"100",1,false));pay(id,member,"100",0,1,"100","0","0",false);});
            test("B12-scan-snapshot",this::scan);
            test("B13-auto-upgrade",this::upgrade);
            test("B14-refund-reward-spent",()->{long id=anchor(false);atRun(()->bean(MemberAssetService.class).changePoints(member,-96,7,"MANUAL",null,null,null,"使用原奖励"));var r=refund(id,"80",1000,96,"0","0");eq("refund/newDebt",96,r.getPointClawbackDebt());eq("refund/debt",96,number("SELECT point_debt FROM salon_member WHERE id=?",member));});
            test("B15-refund-reward-expired",()->{long id=anchor(false);db.update("UPDATE salon_member_point_log SET expire_time=? WHERE member_id=? AND change_type=1",time.toLocalDate().minusDays(1),member);atRun(()->bean(MemberAssetService.class).expireMemberPoints(member,time));var r=refund(id,"80",1000,96,"0","0");eq("refund/expiredExempt",96,r.getPointClawbackExpired());eq("refund/noDebt",0,r.getPointClawbackDebt());});
            test("B16-refund-points-disabled",()->{long id=anchor(false);var f=new MemberSettingsForm();f.setPointsEnabled(false);bean(MemberSettingsService.class).update(f);refund(id,"80",1000,96,"0","0");eq("historicPointsRestored",1000,number("SELECT points FROM salon_member WHERE id=?",member));f.setPointsEnabled(true);bean(MemberSettingsService.class).update(f);});
            test("B17-permission-and-tenant",this::permissions);
            test("B18-daily-and-cross-month",this::crossMonth);
            test("B19-actual-silver-gold",()->{
                long silver=db.queryForObject("SELECT id FROM salon_member_level WHERE tenant_id=? AND name='银卡会员' AND deleted=0",Long.class,data.tenantId());
                long gold=db.queryForObject("SELECT id FROM salon_member_level WHERE tenant_id=? AND name='金卡会员' AND deleted=0",Long.class,data.tenantId());
                eq("options/silver",true,bean(MemberLevelService.class).options().stream().anyMatch(l->l.getId()==silver));eq("options/gold",true,bean(MemberLevelService.class).options().stream().anyMatch(l->l.getId()==gold));
                expectedServiceRate=m("0.98");db.update("UPDATE salon_member SET level_id=? WHERE id=?",silver,member);long id=save(member,"100","2","98",line(1,service,"100",1,false));pay(id,member,"98",0,1,"98","0","0",false);
                expectedServiceRate=m("0.95");db.update("UPDATE salon_member SET level_id=? WHERE id=?",gold,member);long next=save(member,"100","5","95",line(1,service,"100",1,false));pay(next,member,"95",0,1,"95","0","0",false);
            });
            test("B20-insufficient-small-and-over-limit",()->{
                points(99);long id=save(member,"100","10","90",line(1,service,"100",1,false));deny("only99Available",()->bean(OrderService.class).pay(id,payment("89",100,1)));
                points(9901);deny("overDiscountedPayable",()->bean(OrderService.class).pay(id,payment("0",9001,1)));
                eq("rollback/points10000",10000,number("SELECT points FROM salon_member WHERE id=?",member));eq("rollback/noPayments",0,number("SELECT count(*) FROM salon_order_payment WHERE order_id=?",id));
            });
            test("B21-point-debt",()->{
                long id=anchor(false);atRun(()->bean(MemberAssetService.class).changePoints(member,-96,7,"MANUAL",null,null,null,"耗用奖励形成退款欠账"));refund(id,"80",1000,96,"0","0");
                long pending=save(member,"100","10","90",line(1,service,"100",1,false));deny("pointDebt",()->bean(OrderService.class).pay(pending,payment("89",100,1)));
                eq("debtStill96",96,number("SELECT point_debt FROM salon_member WHERE id=?",member));
            });
            test("B22-personnel-correction",()->{
                long id=anchor(false);var f=new OrderStaffCorrectionForm();f.setReason("优惠订单更正服务人员");var item=bean(OrderService.class).getDetail(id).getItems().get(0);
                var row=new OrderStaffCorrectionForm.Item();row.setOrderItemId(item.getId());row.setExpectedStaffId(item.getStaffId());row.setExpectedAssistantId(item.getAssistantId());row.setStaffId(data.crossStaffId());row.setAssistantId(item.getAssistantId());f.setItems(List.of(row));atRun(()->bean(OrderStaffService.class).correct(id,f));
                money("correction/totalCommission","18",amount("SELECT SUM(commission_amount) FROM salon_commission_record WHERE source_id=?",id));money("correction/newStaff","14.40",amount("SELECT SUM(commission_amount) FROM salon_commission_record WHERE source_id=? AND staff_id=?",id,data.crossStaffId()));money("correction/oldStaff","0",amount("SELECT SUM(commission_amount) FROM salon_commission_record WHERE source_id=? AND staff_id=?",id,data.staffIds().get(0)));
            });
            test("B23-commission-snapshot",()->{
                long id=save(member,"100","10","90",line(1,service,"100",1,false));db.update("UPDATE salon_service SET commissionable=0 WHERE id=?",service);pay(id,member,"90",0,1,"90","0","0",false);commission(id,"90","18",false);db.update("UPDATE salon_service SET commissionable=1 WHERE id=?",service);
                db.update("UPDATE salon_goods SET commissionable=0 WHERE id=?",goods);long product=save(member,"50","10","40",line(2,goods,"50",1,false));
                db.update("UPDATE salon_goods SET commissionable=1 WHERE id=?",goods);pay(product,member,"40",0,1,"40","0","0",false);commission(product,"40","0",false);
            });
            test("B24-settled-commission-refund",this::settledRefund);
            scenario="REPORT-all-dates-stores";
            login(data.tenantId(),data.adminId(),"TENANT_ADMIN");
            for(Long storeId:Arrays.asList(null,store,data.storeIds().get(1)))for(LocalDate[] range:List.of(new LocalDate[]{start,end},new LocalDate[]{start,start.plusMonths(1).minusDays(1)},new LocalDate[]{start.plusMonths(1),end})){
                var r=report(range[0],range[1],storeId);ledger.compareReport("store="+storeId+"/"+range[0]+"/"+range[1],range[0],range[1],storeId,r);
                json.writerWithDefaultPrettyPrinter().writeValue(output.resolve("finance-"+(storeId==null?"all":storeId)+"-"+range[0]+"-"+range[1]+".json").toFile(),r);
            }
            for(var c:ledger.comparisons())eq(c.scope()+"/"+c.metric(),c.expected(),c.actual());
        }finally{write();}
        if(coverage.values().stream().anyMatch(s->!s.equals("PASS"))||comparisons.stream().anyMatch(c->!Boolean.TRUE.equals(c.get("passed"))))throw new AssertionError("会员优惠验收存在差异，查看 "+output.resolve("differences.json"));
    }
    private void scan(){
        points(1000);
        // 只构造不可用的本地支付配置；渠道HTTP由已有模拟桩截断。
        var config=new SalonTenantPayConfig();config.setChannel("wxpay");config.setSettleType("self_merchant");config.setStatus("active");config.setEnabled(1);
        bean(SalonTenantPayConfigMapper.class).insert(config);
        PayChannel channel=context.getBean("simulationWechat",PayChannel.class);
        doReturn("simulation-only-qr").when(channel).nativePrepay(any(),any());
        long id=save(member,"100","10","90",line(1,service,"100",1,false));
        var prepay=at(()->bean(OrderService.class).prepayScan(id,payment("80",1000,2)));
        money("scan/prepayAmount","80",prepay.getAmount());
        var record=bean(SalonPayRecordMapper.class).selectById(db.queryForObject("SELECT id FROM salon_pay_record WHERE out_trade_no=?",Long.class,prepay.getOutTradeNo()));
        var settings=new MemberSettingsForm();settings.setPointsEnabled(false);bean(MemberSettingsService.class).update(settings);
        db.update("UPDATE salon_member_level SET point_rate=3 WHERE id=?",level);
        var params=new PayConfirmParams("SIM-DISCOUNT-"+id,time,8000,8000,"realtime_callback","SIMULATED");
        eq("scan/firstConfirmation",true,at(()->bean(OrderPayConfirmExecutor.class).confirm(record,params)));
        eq("scan/duplicateConfirmation",false,at(()->bean(OrderPayConfirmExecutor.class).confirm(record,params)));
        recordPaid(id,member,"80",1000,2,"90","0","0",true);
        eq("scan/rewardSnapshot",96,number("SELECT points FROM salon_member WHERE id=?",member));
        eq("scan/oneReward",1,number("SELECT count(*) FROM salon_member_point_log WHERE biz_id=? AND change_type=1",id));
        dailyFinance("80","90","10","80","80");
        settings.setPointsEnabled(true);bean(MemberSettingsService.class).update(settings);
        config.setEnabled(0);bean(SalonTenantPayConfigMapper.class).updateById(config);
    }
    private void upgrade(){
        db.update("UPDATE salon_member_level SET level_type='REGULAR',level_no=600,upgrade_threshold=0 WHERE id=?",level);
        var f=new MemberLevelForm();f.setName("优惠验收升级目标");f.setLevelNo(800);f.setLevelType("REGULAR");f.setCardTemplate("gold");f.setServiceDiscount(m("0.8"));f.setGoodsDiscount(m("0.8"));f.setPointRate(m("2"));f.setRechargeGiftRate(BigDecimal.ZERO);f.setUpgradeThreshold(m("80"));f.setStatus(1);long target=at(()->bean(MemberLevelService.class).save(f));
        long id=save(member,"100","10","90",line(1,service,"100",1,false));pay(id,member,"90",0,1,"90","0","0",false);
        eq("upgrade/newLevel",target,db.queryForObject("SELECT level_id FROM salon_member WHERE id=?",Long.class,member));eq("upgrade/originalReward",108,number("SELECT points FROM salon_member WHERE id=?",member));
        expectedServiceRate=m("0.8");long next=save(member,"100","20","80",line(1,service,"100",1,false));pay(next,member,"80",0,1,"80","0","0",false);
    }
    private void permissions(){
        long id=save(member,"100","10","90",line(1,service,"100",1,false));pay(id,member,"90",0,1,"90","0","0",false);
        login(data.tenantId(),data.managerIds().get(1),"STORE_MANAGER");
        deny("managerOtherStore",()->report(time.toLocalDate(),time.toLocalDate(),store));
        login(1L,1L,"TENANT_ADMIN");deny("otherTenantOrder",()->bean(OrderService.class).getDetail(id));
        eq("otherTenantFinance",0L,report(time.toLocalDate(),time.toLocalDate(),null).getSummary().getOrderCount());
        login(data.tenantId(),data.adminId(),"TENANT_ADMIN");
    }
    private void crossMonth(){
        time=end.minusDays(1).atTime(10,0);long id=anchor(false);
        var form=new DailySettlementForm();form.setStoreId(store);form.setBusinessDate(time.toLocalDate());form.setRemark("会员优惠验收不可变快照");
        time=time.plusDays(1);long daily=at(()->bean(FinanceService.class).settle(form));
        var snapshot=bean(FinanceService.class).detail(daily).getSnapshot();
        db.update("UPDATE salon_member_level SET service_discount=0.5,point_rate=3 WHERE id=?",level);
        eq("daily/configDoesNotChangeSnapshot",false,bean(FinanceService.class).detail(daily).getChanged());
        refund(id,"80",1000,96,"0","0");
        var detail=bean(FinanceService.class).detail(daily);eq("daily/afterCrossMonthRefund",false,detail.getChanged());
        money("daily/snapshotOriginalConsumption","80",detail.getSnapshot().getSummary().getConsumptionAmount());
        money("refundDate/refundAmount","80",report(time.toLocalDate(),time.toLocalDate(),store).getSummary().getRefundAmount());
        // 日结后同日迟到交易才应该触发原日期差异；退款发生在次月不应倒写原日。
        time=time.minusDays(1).plusHours(2);long late=save(null,"1","0","1",line(1,service,"1",1,false));pay(late,null,"1",0,1,"1","0","0",false);
        eq("daily/lateTransactionDetected",true,bean(FinanceService.class).detail(daily).getChanged());
        money("daily/snapshotStill80","80",bean(FinanceService.class).detail(daily).getSnapshot().getSummary().getConsumptionAmount());
    }
    private void settledRefund(){
        time=end.minusDays(2).atTime(10,0);long id=anchor(false);
        time=end.atTime(12,0);String period=YearMonth.from(end.minusDays(1)).toString();
        for(long record:db.queryForList("SELECT id FROM salon_commission_record WHERE tenant_id=? AND store_id=? AND period=? AND status='PENDING' AND settlement_id IS NULL",Long.class,data.tenantId(),store,period))atRun(()->bean(CommissionService.class).confirm(record));
        var f=new CommissionSettlementForm();f.setStoreId(store);f.setPeriod(period);f.setReason("优惠测试月结后退款");at(()->bean(CommissionService.class).settle(f));
        String original=db.queryForObject("SELECT json_agg(r ORDER BY id)::text FROM salon_commission_record r WHERE source_id=? AND direction='ACCRUAL'",String.class,id);
        refund(id,"80",1000,96,"0","0");
        eq("settled/originalUnchanged",original,db.queryForObject("SELECT json_agg(r ORDER BY id)::text FROM salon_commission_record r WHERE source_id=? AND direction='ACCRUAL'",String.class,id));
        money("settled/newAdjustment","-18",amount("SELECT SUM(commission_amount) FROM salon_commission_record WHERE source_id=? AND direction='REFUND' AND period=? AND settlement_id IS NULL",id,YearMonth.from(end).toString()));
    }
    private void write() throws Exception {
        Files.createDirectories(output);var failures=comparisons.stream().filter(c->!Boolean.TRUE.equals(c.get("passed"))).toList();
        json.writerWithDefaultPrettyPrinter().writeValue(output.resolve("dataset.json").toFile(),data);
        json.writerWithDefaultPrettyPrinter().writeValue(output.resolve("ledger-events.json").toFile(),ledger.events());
        for(var pair:Map.of("scenario-inputs.json",inputs,"expected-orders.json",expected,"comparisons.json",comparisons,"differences.json",failures).entrySet())json.writerWithDefaultPrettyPrinter().writeValue(output.resolve(pair.getKey()).toFile(),pair.getValue());
        var summary=new LinkedHashMap<String,Object>();summary.put("runId",runId);summary.put("tenantId",data.tenantId());summary.put("startDate",start.toString());summary.put("endDate",end.toString());
        summary.put("status",failures.isEmpty()&&coverage.values().stream().allMatch("PASS"::equals)?"PASSED":"FAILED");summary.put("scenarios",coverage.size());summary.put("passedScenarios",coverage.values().stream().filter("PASS"::equals).count());summary.put("comparisons",comparisons.size());summary.put("differences",failures.size());summary.put("skipped",0);
        json.writerWithDefaultPrettyPrinter().writeValue(output.resolve("run-summary.json").toFile(),summary);
        var md=new StringBuilder("# 会员优惠执行覆盖\n\n真实Service + PostgreSQL + 事务 + 租户过滤；仅外部边界为桩。\n\n| 场景 | 结果 |\n|---|---|\n");coverage.forEach((k,v)->md.append('|').append(k).append('|').append(v).append("|\n"));
        md.append("\nHTTP/JWT、浏览器页面验收未执行；Service权限不能替代HTTP权限结论。详见仓库执行记录。\n");Files.writeString(output.resolve("coverage.md"),md);
        var csv=new StringBuilder("runId,scenarioId,metric,expected,actual,delta,passed\n");for(var c:comparisons){csv.append(String.join(",",List.of("runId","scenarioId","metric","expected","actual","delta","passed").stream().map(k->"\""+Objects.toString(c.get(k),"<null>").replace("\"","\"\"")+"\"").toList())).append('\n');}Files.writeString(output.resolve("comparisons.csv"),csv);
    }
}
