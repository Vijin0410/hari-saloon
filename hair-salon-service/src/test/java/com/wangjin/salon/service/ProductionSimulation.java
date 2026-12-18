package com.wangjin.salon.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wangjin.common.security.context.*;
import com.wangjin.salon.service.mapper.*;
import com.wangjin.salon.service.model.entity.*;
import com.wangjin.salon.service.model.form.*;
import com.wangjin.salon.service.model.query.*;
import com.wangjin.salon.service.model.vo.*;
import com.wangjin.salon.service.pay.*;
import com.wangjin.salon.service.service.*;
import com.wangjin.salon.service.simulation.*;
import com.wangjin.salon.system.model.entity.SysTenant;
import com.wangjin.salon.system.service.SysTenantService;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.function.Supplier;
import javax.sql.DataSource;

/** 显式运行的开发验收工具；不是测试类，不在常规 mvn test 中写持久数据。 */
public final class ProductionSimulation {
    static final BigDecimal Z = new BigDecimal("0.00");
    static final LocalDate START = LocalDate.of(2026,10,20), END = LocalDate.of(2026,11,30);
    final AnnotationConfigApplicationContext ctx;
    final JdbcTemplate db;
    final SimulationLedger ledger = new SimulationLedger();
    SimulationSupport.Dataset data;
    LocalDateTime time;
    final List<Purchase> purchases = new ArrayList<>();
    final Map<Long,List<Batch>> batches = new LinkedHashMap<>();
    final Map<Long,Long> memberStores = new HashMap<>();
    final Map<Long,Integer> points = new HashMap<>();
    final List<String> checks = new ArrayList<>();
    final Path output;

    ProductionSimulation(AnnotationConfigApplicationContext ctx, Path output) {
        this.ctx=ctx; this.db=new JdbcTemplate(ctx.getBean(DataSource.class)); this.output=output;
    }
    public static void main(String[] args) throws Exception {
        if (!"true".equals(System.getenv("SALON_SIMULATION_ENABLED"))) throw new IllegalStateException("必须显式启用开发验收运行");
        String code=Objects.requireNonNull(System.getenv("SALON_SIMULATION_TENANT_CODE"));
        String password=Objects.requireNonNull(System.getenv("SALON_SIMULATION_PASSWORD"));
        Path out=Path.of(Objects.requireNonNull(System.getenv("SALON_SIMULATION_OUTPUT")));
        Files.createDirectories(out);
        try(var context=SimulationSupport.createContext()) {
            if ("true".equals(System.getenv("SALON_SIMULATION_FINALIZE"))) {
                Long tenant=context.getBean(SysTenantService.class)
                        .getOne(Wrappers.<SysTenant>lambdaQuery()
                                .eq(SysTenant::getCode,code)).getId();
                Long admin=new JdbcTemplate(context.getBean(DataSource.class)).queryForObject(
                        "SELECT id FROM sys_user WHERE tenant_id=? AND username='accept_admin'",Long.class,tenant);
                SimulationSupport.login(tenant,admin,"TENANT_ADMIN");
                finalizeCommission(context,tenant);
                System.out.println("SIMULATION_FINALIZED tenant="+tenant+" period=2026-12");
                return;
            }
            ProductionSimulation run=new ProductionSimulation(context,out);
            run.execute(code,password);
        } finally { UserContext.clear(); TenantContext.clear(); }
    }
    <T>T bean(Class<T> type){return ctx.getBean(type);}
    static BigDecimal m(String v){return new BigDecimal(v).setScale(2,RoundingMode.HALF_UP);}
    static BigDecimal round(BigDecimal v){return v.setScale(2,RoundingMode.HALF_UP);}
    void at(LocalDateTime t,Runnable work){time=t;SimulationTime.run(t,work);}
    <T>T timed(Supplier<T> work){return SimulationTime.at(time,work);}
    void login(long tenant,long user,String role){TenantContext.clear();UserContext.set(LoginUser.builder().tenantId(tenant).userId(user).roles(Set.of(role)).build());}
    void require(boolean ok,String message){checks.add((ok?"PASS ":"FAIL ")+message);if(!ok)throw new IllegalStateException(message);}
    void equal(BigDecimal expected,BigDecimal actual,String message){require(actual!=null&&expected.compareTo(actual)==0,message+": expected="+expected+", actual="+actual);}

    void execute(String code,String password) throws Exception {
        time=START.atTime(8,0);
        data=timed(()->SimulationSupport.seed(ctx,code,password));
        login(data.tenantId(),data.adminId(),"TENANT_ADMIN");
        for(int i=0;i<data.memberIds().size();i++) {
            long id=data.memberIds().get(i), store=data.storeIds().get(i<data.memberIds().size()/2?0:1);
            memberStores.put(id,store);points.put(id,0);
            event("MEMBER",id,"会员建档",id,store,Map.of());
        }
        // 固定种子使扩展事件相同；系统生成的数据库ID和业务单号仍由真实服务产生。
        Random random=new Random(20261201);
        for(LocalDate day=START;!day.isAfter(END);day=day.plusDays(1)) {
            final LocalDate date=day;
            at(day.atTime(8,15),()->processDue());
            if(day.equals(START)) {
                for(int i=0;i<70;i++) {final int ix=i;at(day.atTime(9,0).plusSeconds(i),()->recharge(ix,new BigDecimal(ix%4==0?"1000":ix%4==1?"500":ix%4==2?"300":"100"),ix%5==0?2:1));}
                at(day.atTime(10,30),()-> {
                    Purchase p=order("BASE-充送比例",0,0,List.of(line(1,0,"600",1,0,true)),m("600"),0,1,false);
                    equal(m("500"),p.allocations.stream().map(a->a.principal).reduce(Z,BigDecimal::add),"充1000送200消费600核销本金500");
                    equal(m("100"),p.allocations.stream().map(a->a.gift).reduce(Z,BigDecimal::add),"充送赠送核销100");
                });
            }
            if(day.equals(START.plusDays(1))) at(day.atTime(11,0),()->refund(purchases.get(0),m("300"),"BASE-部分退款"));
            // 每天两店各8单，服务、商品、混合单、散客、余额/外部/积分多种组合。
            for(int store=0;store<2;store++) for(int n=0;n<8;n++) {
                final int si=store, seq=n;
                int member=store*35+2+random.nextInt(30); boolean walkin=n==0;
                int service=random.nextInt(10), goods=random.nextInt(12);
                List<Line> lines=new ArrayList<>();
                if(n!=2) lines.add(line(1,service,servicePrice(service),1,store*2+n%2,n%3==0));
                if(n==2||n%3==0)lines.add(line(2,goods,goodsPrice(goods),n==2?2:1,store*2+n%2,false));
                int use=(!walkin&&n==5&&points.getOrDefault(data.memberIds().get(member),0)>=100)?100:0;
                BigDecimal face=lines.stream().map(l->l.total()).reduce(Z,BigDecimal::add).subtract(BigDecimal.valueOf(use,2));
                BigDecimal balance=(!walkin&&n%3!=0)?round(face.multiply(new BigDecimal(n%2==0?"1":"0.5"))):Z;
                int method=new int[]{1,2,3,4,8}[n%5];
                final int mi=walkin?-1:member, pu=use;final BigDecimal bal=balance;
                at(day.atTime(11+seq,si*20).plusSeconds(seq),()->order("日常-"+date+"-"+si+"-"+seq,si,mi,lines,bal,pu,method,false));
            }
            // 每日同日/跨日退款，选择外部收款单避免退卡后恢复原批次。
            if(day.isAfter(START.plusDays(1))) at(day.atTime(20,0),()-> {
                Purchase p=purchases.stream().filter(x->x.received.signum()>0&&x.refunded.signum()==0&&x.balance.signum()==0&&x.time.toLocalDate().isBefore(date)).findFirst().orElseThrow();
                refund(p,round(p.received.multiply(new BigDecimal(date.getDayOfMonth()%3==0?"1":"0.5"))),"跨日服务/商品退款");
            });
            if(day.getDayOfMonth()%5==0) for(int i=0;i<2;i++){final int index=i*35+3+day.getDayOfMonth()%20;at(day.atTime(19,30).plusSeconds(i),()->recharge(index,m("500"),1));}
            if(day.equals(LocalDate.of(2026,11,1))) at(day.atTime(21,0),()->refund(purchases.get(0),m("300"),"跨月尾笔全退"));
            if(day.equals(LocalDate.of(2026,11,5))) at(day.atTime(21,0),()->correct(purchases.stream().filter(p->p.refunded.signum()==0&&p.storeIndex==0).skip(3).findFirst().orElseThrow()));
            if(day.equals(LocalDate.of(2026,11,10))) at(day.atTime(21,0),()-> {
                Purchase p=order("BASE-纯积分",0,10,List.of(line(1,0,"1",1,0,false)),Z,100,1,false);
                refund(p,Z,"纯积分全退");
            });
            // 未支付挂单和取消单真实保留，不进入财务或提成。
            if(day.getDayOfMonth()%7==0)at(day.atTime(21,15),()->pending(0,date.getDayOfMonth()%2==0));
            if(day.getDayOfMonth()==31)at(day.atTime(23,30),()->settleMonth("2026-10"));
            at(day.plusDays(1).atTime(7,0),()->daily(date));
            System.out.println("SIMULATION_DAY "+day+" orders="+purchases.size());
        }
        at(END.plusDays(1).atTime(8,0),()-> {
            processDue();
            // 独立未消费充值撤销和已消费退卡，资金与消费收入分开。
            Batch fresh=recharge(34,m("300"),1);reverse(fresh,"REVERSAL");
            Batch card=recharge(69,m("500"),1);
            order("BASE-退卡前消费",1,69,List.of(line(1,0,"60",1,2,false)),m("60"),0,1,false);
            reverse(card,"RETURN_CARD");
            settleMonth("2026-11");
            channelScenarios();
        });
        validate();
        ledger.export(output);
        new ObjectMapper().findAndRegisterModules().writerWithDefaultPrettyPrinter().writeValue(output.resolve("dataset.json").toFile(),data);
        Files.write(output.resolve("scenario-checks.txt"),checks);
        ledger.assertNoDifferences();
        System.out.println("SIMULATION_COMPLETE tenant="+data.tenantId()+" output="+output);
    }
    String servicePrice(int i){return new String[]{"60","80","100","120","160","200","280","360","480","600"}[i];}
    String goodsPrice(int i){return new String[]{"39","59","79","99","129","159","199","239","299","359","499","599"}[i];}
    Line line(int type,int item,String price,int quantity,int staff,boolean assistant){return new Line(type,item,m(price),quantity,data.staffIds().get(staff),assistant?data.assistantIds().get(staff<2?0:1):null);}
    record Line(int type,int index,BigDecimal price,int quantity,long staff,Long assistant){BigDecimal total(){return price.multiply(BigDecimal.valueOf(quantity));}}
    static final class Batch {
        long rechargeId,member,store;BigDecimal principal,gift,frozen,original,net;LocalDateTime unlock,expire;String no;boolean reversed;
    }
    static final class Allocation {
        Batch batch;int line;BigDecimal principal,gift,face,net;BigDecimal returned=Z,returnedPrincipal=Z,returnedNet=Z;
    }
    static final class Purchase {
        long id,store;int storeIndex;Long member;String no;LocalDateTime time;List<Line> lines;BigDecimal face,received,balance,external,refunded=Z,pointAmount;
        int usedPoints;List<Allocation> allocations=new ArrayList<>();Map<Long,BigDecimal> staffFace=new LinkedHashMap<>(),staffCommission=new LinkedHashMap<>();
    }

    void event(String kind,long id,String no,Long member,long store,Map<String,BigDecimal> values){ledger.add(time,store,kind,id,no,member,values);}
    Batch recharge(int memberIndex,BigDecimal amount,int method) {
        long member=data.memberIds().get(memberIndex),store=memberStores.get(member);
        RechargeCreateForm f=new RechargeCreateForm();f.setMemberId(member);f.setAmount(amount);f.setPayMethod(method);
        long staff=data.staffIds().get(store==data.storeIds().get(0).longValue()?0:2);f.setSalesStaffId(staff);f.setRemark("验收模拟充值");
        long id=bean(RechargeOrderService.class).create(f);
        var actual=bean(SalonRechargeOrderMapper.class).selectById(id);
        // 活动输入独立：500送50、1000送200，300送30；由fixture固定活动定义。
        BigDecimal gift=amount.compareTo(m("1000"))>=0?m("200"):amount.compareTo(m("500"))>=0?m("50"):Z;
        equal(gift,actual.getGiftAmount(),"充值赠送 "+id);
        Batch b=new Batch();b.rechargeId=id;b.member=member;b.store=store;b.original=amount;b.principal=amount;b.gift=gift;b.frozen=Z;
        b.net=method==1?amount:null;b.no=actual.getRechargeNo();batches.computeIfAbsent(member,k->new ArrayList<>()).add(b);
        event("RECHARGE",id,b.no,member,store,Map.of("rechargeAmount",amount,"rechargeGift",gift,"externalInflow",amount));
        asset(time,store,member,b.no,amount,gift,Z);
        person("RECHARGE",id,b.no,store,staff,amount,round(amount.multiply(m("0.02"))),"ACCRUAL");
        return b;
    }
    Purchase order(String name,int si,int mi,List<Line> lines,BigDecimal requestedBalance,int use,int externalMethod,boolean scan) {
        Purchase p=new Purchase();p.store=data.storeIds().get(si);p.storeIndex=si;p.member=mi<0?null:data.memberIds().get(mi);p.time=time;p.lines=lines;
        p.face=lines.stream().map(Line::total).reduce(Z,BigDecimal::add);p.usedPoints=use;p.pointAmount=BigDecimal.valueOf(use,2);p.received=p.face.subtract(p.pointAmount);
        p.balance=requestedBalance.min(p.received);
        if(p.member!=null) {
            BigDecimal available=batches.getOrDefault(p.member,List.of()).stream().filter(b->!b.reversed).map(b->b.principal.add(b.gift).subtract(b.frozen)).reduce(Z,BigDecimal::add);
            p.balance=p.balance.min(available);
        }else p.balance=Z;
        p.external=p.received.subtract(p.balance);
        OrderSaveForm f=new OrderSaveForm();f.setStoreId(p.store);f.setMemberId(p.member);f.setRemark(name);
        f.setItems(lines.stream().map(l->{var r=new OrderSaveForm.OrderItemForm();r.setItemType(l.type);r.setItemId(l.type==1?data.serviceIds().get(l.index):data.goodsIds().get(l.index));r.setPrice(l.price);r.setQuantity(l.quantity);r.setStaffId(l.staff);r.setAssistantId(l.assistant);return r;}).toList());
        p.id=savePending(f);
        var pay=new OrderPayForm();pay.setUsePoints(use);pay.setCashReceived(externalMethod==1?p.external.add(m("20")):Z);List<OrderPayForm.OrderPaymentForm> payments=new ArrayList<>();
        if(p.balance.signum()>0)payments.add(payment(5,p.balance));if(p.external.signum()>0)payments.add(payment(externalMethod,p.external));pay.setPayments(payments);
        bean(OrderService.class).pay(p.id,pay);
        var o=bean(SalonOrderMapper.class).selectById(p.id);p.no=o.getOrderNo();equal(p.received,o.getReceivedAmount(),"订单实收 "+p.id);
        List<BigDecimal> bases=lines.stream().map(Line::total).toList();List<BigDecimal> pts=split(p.pointAmount,bases);List<BigDecimal> capacity=new ArrayList<>();for(int i=0;i<bases.size();i++)capacity.add(bases.get(i).subtract(pts.get(i)));
        List<BigDecimal> balances=split(p.balance,capacity);for(int i=0;i<lines.size();i++)consume(p,i,balances.get(i));
        BigDecimal principal=p.allocations.stream().map(a->a.principal).reduce(Z,BigDecimal::add),gift=p.balance.subtract(principal);
        BigDecimal net=p.allocations.stream().filter(a->a.net!=null).map(a->a.net).reduce(Z,BigDecimal::add).add(externalMethod==1?p.external:Z);
        BigDecimal pending=p.allocations.stream().filter(a->a.net==null).map(a->a.principal).reduce(Z,BigDecimal::add).add(externalMethod==1?Z:p.external);
        event("ORDER",p.id,p.no,p.member,p.store,Map.of("consumptionAmount",p.received,"faceAmount",p.face,"pointAmount",p.pointAmount,"externalInflow",p.external,"principalConsumed",principal,"giftConsumed",gift,"grossRevenue",principal.add(p.external),"confirmedNetRevenue",net,"pendingAmount",pending));
        if(p.member!=null){asset(time,memberStores.get(p.member),p.member,p.no,principal.negate(),gift.negate(),Z);points.merge(p.member,-use+p.received.intValue(),Integer::sum);}
        for(Line l:lines){BigDecimal pool=l.type==1?round(l.total().multiply(m("0.20"))):m("5").multiply(BigDecimal.valueOf(l.quantity));BigDecimal mainShare=l.assistant==null?BigDecimal.ONE:m("0.80");BigDecimal faceMain=round(l.total().multiply(mainShare)),main=round(pool.multiply(mainShare));
            p.staffFace.merge(l.staff,faceMain,BigDecimal::add);p.staffCommission.merge(l.staff,main,BigDecimal::add);person(l.type==1?"SERVICE":"GOODS",p.id,p.no,p.store,l.staff,faceMain,main,"ACCRUAL");
            if(l.assistant!=null){BigDecimal af=l.total().subtract(faceMain),ac=pool.subtract(main);p.staffFace.merge(l.assistant,af,BigDecimal::add);p.staffCommission.merge(l.assistant,ac,BigDecimal::add);person("SERVICE",p.id,p.no,p.store,l.assistant,af,ac,"ACCRUAL");}}
        purchases.add(p);return p;
    }
    long savePending(OrderSaveForm form){for(int attempt=0;attempt<8;attempt++){try{return bean(OrderService.class).savePending(form);}catch(DuplicateKeyException duplicate){if(attempt==7)throw duplicate;}}throw new IllegalStateException();}
    OrderPayForm.OrderPaymentForm payment(int method,BigDecimal amount){var r=new OrderPayForm.OrderPaymentForm();r.setPayMethod(method);r.setAmount(amount);return r;}
    void consume(Purchase p,int line,BigDecimal amount) {
        BigDecimal left=amount;
        for(Batch b:batches.getOrDefault(p.member,List.of())) {
            if(left.signum()==0)break;if(b.reversed)continue;
            BigDecimal gift=b.gift.subtract(b.frozen),total=b.principal.add(gift);if(total.signum()==0)continue;
            BigDecimal face=left.min(total),g=round(face.multiply(gift).divide(total,12,RoundingMode.HALF_UP)),pr=face.subtract(g);
            Allocation a=new Allocation();a.batch=b;a.line=line;a.principal=pr;a.gift=g;a.face=face;a.net=b.net==null?null:pr;
            b.principal=b.principal.subtract(pr);b.gift=b.gift.subtract(g);p.allocations.add(a);left=left.subtract(face);
        }
        equal(Z,left,"模拟储值足额 "+p.id);
    }
    // 独立最大余数分币，以整数分为单位；不调用生产 MoneyAllocation。
    static List<BigDecimal> split(BigDecimal total,List<BigDecimal> weights){long cents=total.movePointRight(2).longValueExact();BigDecimal sum=weights.stream().reduce(Z,BigDecimal::add);long[] values=new long[weights.size()];List<Integer> indexes=new ArrayList<>();BigDecimal[] rem=new BigDecimal[weights.size()];long used=0;
        for(int i=0;i<weights.size();i++){BigDecimal raw=sum.signum()==0?Z:BigDecimal.valueOf(cents).multiply(weights.get(i)).divide(sum,16,RoundingMode.DOWN);values[i]=raw.longValue();used+=values[i];rem[i]=raw.subtract(BigDecimal.valueOf(values[i]));indexes.add(i);}indexes.sort((a,b)->{int c=rem[b].compareTo(rem[a]);return c!=0?c:Integer.compare(a,b);});for(long i=0;i<cents-used;i++)values[indexes.get((int)i%indexes.size())]++;List<BigDecimal> result=new ArrayList<>();for(long v:values)result.add(BigDecimal.valueOf(v,2));return result;}

    void person(String type,long id,String no,long store,long staff,BigDecimal face,BigDecimal commission,String direction){ledger.addCommission(new SimulationLedger.CommissionEntry(time.toLocalDate(),store,staff,type,id,no,direction,face,commission,"PENDING"));}
    /** 模拟第三方边界，支付确认、Inbox、手续费、账单匹配均走真实业务服务。 */
    void channelScenarios(){
        String account="SIMULATED-XINGHE";
        // 不含真实商户密钥；停用配置仅作为对账归属，运行实例不会拿它发起支付。
        SalonTenantPayConfig cfg=new SalonTenantPayConfig();cfg.setChannel("wxpay");cfg.setSettleType("self_merchant");cfg.setMchId(account);cfg.setEnabled(0);cfg.setStatus("pending");cfg.setRemark("模拟商户，仅用于验收对账，禁止真实支付");bean(TenantPayConfigService.class).save(cfg);
        for(int i=0;i<3;i++){
            Purchase p=order("BASE-模拟平台支付-"+i,0,-1,List.of(line(1,0,"100",1,0,false)),Z,0,2,false);
            // 外部已确认支付事实的适配输入；不伪称真实平台已验签。订单结算仍由真实pay服务执行。
            SalonPayRecord record=new SalonPayRecord();record.setBizType(2);record.setBizId(p.id);record.setOrderId(p.id);record.setChannel("wxpay");record.setSettleType("self_merchant");record.setOutTradeNo("SIM-"+p.id);record.setTransactionId("SIM-TX-"+p.id);record.setAmount(m("100"));record.setPayerAmount(m("100"));record.setPaidAt(time);record.setStatus("paid");record.setMerchantAccountId(account);record.setFeeStatus("PENDING");record.setReconStatus("PENDING");record.setSource("manual_input");record.setRemark("模拟平台边界事实，非真实资金交易");bean(SalonPayRecordMapper.class).insert(record);
            Map<String,BigDecimal> values=new LinkedHashMap<>(ledger.events().stream().filter(e->e.kind().equals("ORDER")&&e.sourceId()==p.id).findFirst().orElseThrow().metrics());
            values.put("unreconciledAmount",m("100"));
            if(i<2){
                ReconcilePaymentForm f=new ReconcilePaymentForm();f.setMerchantAccountId(account);f.setTransactionId(record.getTransactionId());f.setMerchantGrossAmount(m("100"));f.setFeeAmount(m("0.60"));f.setMerchantAmount(m("99.40"));f.setReason("模拟手续费凭证");f.setEvidenceReference("SIMULATED-FEE-"+p.id);bean(PaymentReconciliationService.class).reconcile(record.getId(),f);
                values.put("confirmedNetRevenue",m("99.40"));values.put("pendingAmount",Z);values.put("channelFee",m("0.60"));
                if(i==0){
                    ReconStatementImportForm statement=new ReconStatementImportForm();statement.setStoreId(p.store);statement.setChannel("wxpay");statement.setMerchantAccountId(account);statement.setStatementDate(time.toLocalDate());statement.setStatementNo("SIMULATED-BILL-"+p.id);statement.setSourceFile("SIMULATED://statement/"+p.id);statement.setPlatformSettleAmount(m("99.40"));statement.setBankSettleAmount(m("99.40"));
                    var line=new ReconStatementImportForm.Line();line.setTransactionId(record.getTransactionId());line.setOutTradeNo(record.getOutTradeNo());line.setAmount(m("100"));line.setPayerAmount(m("100"));line.setMerchantGrossAmount(m("100"));line.setFeeAmount(m("0.60"));line.setMerchantAmount(m("99.40"));line.setSettleDate(time.toLocalDate());line.setRawLine("SIMULATED transaction=100 fee=0.60 net=99.40");statement.setLines(new ArrayList<>(List.of(line)));
                    var first=bean(PaymentReconciliationService.class).importStatement(statement);var again=bean(PaymentReconciliationService.class).importStatement(statement);require(Objects.equals(first.getId(),again.getId()),"模拟账单重复导入幂等");
                    values.put("unreconciledAmount",Z);values.put("reconciledTransactionNet",m("99.40"));values.put("platformSettleAmount",m("99.40"));values.put("bankSettleAmount",m("99.40"));
                }
            }
            ledger.replace(new SimulationLedger.Event(time,p.store,"ORDER",p.id,p.no,p.member,values));
        }
        crossStoreScenario();
    }
    private static void finalizeCommission(AnnotationConfigApplicationContext context,long tenant) {
        JdbcTemplate jdbc=new JdbcTemplate(context.getBean(DataSource.class));
        var service=context.getBean(CommissionService.class);
        List<Long> pending=jdbc.queryForList("SELECT id FROM salon_commission_record WHERE tenant_id=? AND period='2026-12' AND status='PENDING' AND settlement_id IS NULL ORDER BY id",Long.class,tenant);
        for(Long id:pending)service.confirm(id);
        List<Long> stores=jdbc.queryForList("SELECT DISTINCT store_id FROM salon_commission_record WHERE tenant_id=? AND period='2026-12' AND settlement_id IS NULL ORDER BY store_id",Long.class,tenant);
        for(Long store:stores){
            long count=jdbc.queryForObject("SELECT count(*) FROM salon_commission_record WHERE tenant_id=? AND store_id=? AND period='2026-12' AND settlement_id IS NULL",Long.class,tenant,store);
            if(count==0)continue;
            CommissionSettlementForm form=new CommissionSettlementForm();form.setStoreId(store);form.setPeriod("2026-12");form.setReason("模拟验收补充支付对账及跨店场景月结");service.settle(form);
        }
    }
    void crossStoreScenario(){
        Purchase p=order("BASE-跨店消费",1,0,List.of(line(1,1,"80",1,2,false)),m("80"),0,1,false);
        require(p.member.equals(data.memberIds().get(0)),"跨店会员归属保持湖滨店，消费资金归城西店");
    }
    void asset(LocalDateTime t,long store,long member,String no,BigDecimal p,BigDecimal g,BigDecimal f){ledger.add(t,store,"ASSET",member,no,member,Map.of("principalChange",p,"giftChange",g,"frozenChange",f));}
    void processDue(){for(var entry:batches.entrySet())bean(MemberBalanceBatchService.class).processDue(entry.getKey(),time);}
    void refund(Purchase p,BigDecimal amount,String reason){
        OrderRefundForm f=new OrderRefundForm();f.setRefundAmount(amount);f.setReason(reason);var vo=bean(OrderRefundService.class).apply(p.id,f);
        require(vo.getStatus()==1,"退款成功 "+p.id);BigDecimal old=p.refunded;p.refunded=p.refunded.add(amount);
        BigDecimal cumulativePoints=p.received.signum()==0?p.pointAmount:p.pointAmount.multiply(p.refunded).divide(p.received,2,RoundingMode.HALF_UP);
        BigDecimal oldPoints=p.received.signum()==0?Z:p.pointAmount.multiply(old).divide(p.received,2,RoundingMode.HALF_UP),point=cumulativePoints.subtract(oldPoints);
        BigDecimal balanceReturn=p.received.signum()==0?Z:round(p.balance.multiply(p.refunded).divide(p.received,12,RoundingMode.HALF_UP)).subtract(round(p.balance.multiply(old).divide(p.received,12,RoundingMode.HALF_UP)));
        BigDecimal principal=Z,gift=Z,net=Z,pending=Z;
        if(balanceReturn.signum()>0){List<BigDecimal> target=split(p.balance.multiply(p.refunded).divide(p.received,2,RoundingMode.HALF_UP),p.allocations.stream().map(a->a.face).toList());
            for(int i=0;i<p.allocations.size();i++){Allocation a=p.allocations.get(i);BigDecimal face=target.get(i).subtract(a.returned);if(face.signum()==0)continue;BigDecimal targetP=target.get(i).compareTo(a.face)==0?a.principal:round(a.principal.multiply(target.get(i)).divide(a.face,12,RoundingMode.HALF_UP));BigDecimal pr=targetP.subtract(a.returnedPrincipal),g=face.subtract(pr);a.returned=target.get(i);a.returnedPrincipal=targetP;a.batch.principal=a.batch.principal.add(pr);a.batch.gift=a.batch.gift.add(g);principal=principal.add(pr);gift=gift.add(g);if(a.net==null)pending=pending.add(pr);else net=net.add(pr);}}
        BigDecimal external=amount.subtract(balanceReturn);int method=p.external.signum()==0?1:db.queryForObject("SELECT pay_method FROM salon_order_payment WHERE order_id=? AND pay_method NOT IN(5,7) LIMIT 1",Integer.class,p.id);
        if(method==1)net=net.add(external);else pending=pending.add(external);
        event("REFUND",vo.getId(),vo.getRefundNo(),p.member,p.store,Map.of("refundAmount",amount,"refundFaceAmount",amount.add(point),"externalRefund",external,"principalConsumed",principal.negate(),"giftConsumed",gift.negate(),"grossRevenue",principal.add(external).negate(),"confirmedNetRevenue",net.negate(),"pendingAmount",pending));
        if(p.member!=null)asset(time,memberStores.get(p.member),p.member,vo.getRefundNo(),principal,gift,Z);
        for(Line line:p.lines){
            String type=line.type==1?"SERVICE":"GOODS";
            BigDecimal pool=line.type==1?round(line.total().multiply(m("0.20"))):m("5").multiply(BigDecimal.valueOf(line.quantity));
            BigDecimal share=line.assistant==null?BigDecimal.ONE:m("0.80");
            BigDecimal mainFace=round(line.total().multiply(share)),mainPool=round(pool.multiply(share));
            BigDecimal targetFace=p.received.signum()==0?line.total():round(line.total().multiply(p.refunded.add(cumulativePoints)).divide(p.face,12,RoundingMode.HALF_UP));
            BigDecimal prevFace=p.received.signum()==0?Z:round(line.total().multiply(old.add(oldPoints)).divide(p.face,12,RoundingMode.HALF_UP));
            BigDecimal targetPool=p.received.signum()==0?pool:round(pool.multiply(p.refunded.add(cumulativePoints)).divide(p.face,12,RoundingMode.HALF_UP));
            BigDecimal prevPool=p.received.signum()==0?Z:round(pool.multiply(old.add(oldPoints)).divide(p.face,12,RoundingMode.HALF_UP));
            List<BigDecimal> faces=split(targetFace,List.of(mainFace,line.total().subtract(mainFace))), oldFaces=split(prevFace,List.of(mainFace,line.total().subtract(mainFace)));
            List<BigDecimal> cs=split(targetPool,List.of(mainPool,pool.subtract(mainPool))),oldCs=split(prevPool,List.of(mainPool,pool.subtract(mainPool)));
            person(type,p.id,p.no,p.store,line.staff,faces.get(0).subtract(oldFaces.get(0)).negate(),cs.get(0).subtract(oldCs.get(0)).negate(),"REFUND");
            if(line.assistant!=null)person(type,p.id,p.no,p.store,line.assistant,faces.get(1).subtract(oldFaces.get(1)).negate(),cs.get(1).subtract(oldCs.get(1)).negate(),"REFUND");
        }

    }
    void correct(Purchase p){var actual=bean(OrderService.class).getDetail(p.id);var form=new OrderStaffCorrectionForm();form.setReason("验收：主服务人员登记更正");long replacement=data.crossStaffId();form.setItems(actual.getItems().stream().map(i->{var r=new OrderStaffCorrectionForm.Item();r.setOrderItemId(i.getId());r.setExpectedStaffId(i.getStaffId());r.setExpectedAssistantId(i.getAssistantId());r.setStaffId(replacement);r.setAssistantId(i.getAssistantId());return r;}).toList());bean(OrderStaffService.class).correct(p.id,form);
        BigDecimal face=Z,commission=Z;for(Line l:p.lines){BigDecimal f=p.staffFace.getOrDefault(l.staff,Z),c=p.staffCommission.getOrDefault(l.staff,Z);if(f.signum()>0){person(l.type==1?"SERVICE":"GOODS",p.id,p.no,p.store,l.staff,f.negate(),c.negate(),"CORRECTION");face=face.add(f);commission=commission.add(c);p.staffFace.put(l.staff,Z);p.staffCommission.put(l.staff,Z);}}person("SERVICE",p.id,p.no,p.store,replacement,face,commission,"CORRECTION");p.staffFace.put(replacement,face);p.staffCommission.put(replacement,commission);
    }
    void pending(int si,boolean cancel){var f=new OrderSaveForm();f.setStoreId(data.storeIds().get(si));f.setRemark(cancel?"验收取消单":"验收挂单");var l=new OrderSaveForm.OrderItemForm();l.setItemType(1);l.setItemId(data.serviceIds().get(0));l.setPrice(m("68"));l.setQuantity(1);l.setStaffId(data.staffIds().get(si*2));f.setItems(List.of(l));long id=savePending(f);if(cancel)bean(OrderService.class).cancel(id);}
    void reverse(Batch b,String type){var f=new RechargeRefundForm();f.setRefundType(type);f.setReason("验收模拟："+type);var vo=bean(RechargeRefundService.class).apply(b.rechargeId,f);if(!"SUCCESS".equals(vo.getStatus()))vo=bean(RechargeRefundService.class).confirmOffline(vo.getId(),"SIMULATED-EVIDENCE-"+b.rechargeId);require("SUCCESS".equals(vo.getStatus()),"充值退款成功");event("RECHARGE_REFUND",vo.getId(),vo.getRefundNo(),b.member,b.store,Map.of("rechargeRefundAmount",b.principal,"externalRefund",b.principal));asset(time,b.store,b.member,vo.getRefundNo(),b.principal.negate(),b.gift.negate(),b.frozen.negate());person("RECHARGE",b.rechargeId,b.no,b.store,data.staffIds().get(b.store==data.storeIds().get(0).longValue()?0:2),b.principal.negate(),round(b.principal.multiply(m("0.02"))).negate(),"REFUND");b.principal=Z;b.gift=Z;b.frozen=Z;b.reversed=true;}
    void daily(LocalDate date){for(long store:data.storeIds()){var f=new DailySettlementForm();f.setStoreId(store);f.setBusinessDate(date);f.setRemark("模拟验收日结");bean(FinanceService.class).settle(f);}}
    void settleMonth(String period){List<Long> ids=db.queryForList("SELECT id FROM salon_commission_record WHERE tenant_id=? AND period=? AND status='PENDING'",Long.class,data.tenantId(),period);for(long id:ids)bean(CommissionService.class).confirm(id);for(long store:data.storeIds()){var f=new CommissionSettlementForm();f.setStoreId(store);f.setPeriod(period);f.setReason("验收模拟月结");bean(CommissionService.class).settle(f);ledger.markCommissionStatus(store,period,"SETTLED");}}
    void validate() throws Exception {
        login(data.tenantId(),data.adminId(),"TENANT_ADMIN");
        for(Long store:new Long[]{null,data.storeIds().get(0),data.storeIds().get(1)})for(LocalDate[] range:List.of(new LocalDate[]{START,END.plusDays(1)},new LocalDate[]{START,LocalDate.of(2026,10,31)},new LocalDate[]{LocalDate.of(2026,11,1),END},new LocalDate[]{END.plusDays(1),END.plusDays(1)})){
            FinanceQuery q=new FinanceQuery();q.setStoreId(store);q.setStartDate(range[0]);q.setEndDate(range[1]);var report=bean(FinanceService.class).report(q);ledger.compareReport("tenant/store="+store,range[0],range[1],store,report);
            new ObjectMapper().findAndRegisterModules().writerWithDefaultPrettyPrinter().writeValue(output.resolve("finance-"+store+"-"+range[0]+"-"+range[1]+".json").toFile(),report);
        }
        for(String month:List.of("2026-10","2026-11","2026-12"))for(Long staff:new ArrayList<Long>(){{add(null);addAll(data.staffIds());addAll(data.assistantIds());add(data.crossStaffId());}}){var q=new CommissionQuery();q.setPeriod(month);q.setStaffId(staff);var report=bean(CommissionService.class).report(q);ledger.compareCommission("staff="+staff,month,null,staff,report);}
        for(var entry:batches.entrySet()){BigDecimal p=entry.getValue().stream().map(b->b.principal).reduce(Z,BigDecimal::add),g=entry.getValue().stream().map(b->b.gift).reduce(Z,BigDecimal::add);var actual=db.queryForMap("SELECT principal_balance,gift_balance FROM salon_member_balance WHERE member_id=? AND tenant_id=?",entry.getKey(),data.tenantId());equal(p,(BigDecimal)actual.get("principal_balance"),"会员本金 "+entry.getKey());equal(g,(BigDecimal)actual.get("gift_balance"),"会员赠送 "+entry.getKey());}
        // 店长只看授权门店，员工只能查看本人提成；使用真实权限服务而非桩。
        login(data.tenantId(),data.managerIds().get(0),"STORE_MANAGER");
        FinanceQuery manager=new FinanceQuery();manager.setStartDate(START);manager.setEndDate(END);var visible=bean(FinanceService.class).report(manager);
        ledger.compareSummary("manager/storeA",START,END,data.storeIds().get(0),visible.getSummary());
        manager.setStoreId(data.storeIds().get(1));boolean denied=false;try{bean(FinanceService.class).report(manager);}catch(RuntimeException expected){denied=true;}require(denied,"湖滨店长拒绝查看城西店");
        login(data.tenantId(),data.staffIds().get(0),"STORE_STAFF");CommissionQuery self=new CommissionQuery();self.setPeriod("2026-11");var own=bean(CommissionService.class).report(self);
        ledger.compareCommission("employee/self","2026-11",null,data.staffIds().get(0),own);
        require(own.getRecords().stream().allMatch(r->Objects.equals(r.getStaffId(),data.staffIds().get(0))),"员工仅看本人业绩");
        login(data.tenantId(),data.adminId(),"TENANT_ADMIN");
    }
}
