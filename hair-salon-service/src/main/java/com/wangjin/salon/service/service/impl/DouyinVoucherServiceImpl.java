package com.wangjin.salon.service.service.impl;

import cn.hutool.core.util.IdUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.wangjin.common.exception.BizException;
import com.wangjin.common.security.util.SecurityUtils;
import com.wangjin.salon.service.converter.DouyinVoucherConverter;
import com.wangjin.salon.service.mapper.SalonDouyinVoucherMapper;
import com.wangjin.salon.service.mapper.SalonDouyinVoucherMapper.Bill;
import com.wangjin.salon.service.mapper.SalonDouyinVoucherMapper.Scope;
import com.wangjin.salon.service.mapper.SalonStoreMapper;
import com.wangjin.salon.service.model.entity.SalonDouyinVoucher;
import com.wangjin.salon.service.model.form.DouyinCreditForm;
import com.wangjin.salon.service.model.form.DouyinPlanForm;
import com.wangjin.salon.service.model.form.DouyinPrepareForm;
import com.wangjin.salon.service.model.form.DouyinSettlementForm;
import com.wangjin.salon.service.model.form.DouyinSyncForm;
import com.wangjin.salon.service.model.form.DouyinVerifyForm;
import com.wangjin.salon.service.model.query.DouyinVoucherQuery;
import com.wangjin.salon.service.model.vo.DouyinLineVO;
import com.wangjin.salon.service.model.vo.DouyinSyncVO;
import com.wangjin.salon.service.model.vo.DouyinVoucherVO;
import com.wangjin.salon.service.service.DouyinVoucherService;
import com.wangjin.salon.service.service.MemberBalanceBatchService;
import com.wangjin.salon.service.service.SalonStorePermissionService;
import com.wangjin.salon.service.util.Sm4Cipher;
import com.wangjin.salon.system.util.TenantContextRunner;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;

@Service
@RequiredArgsConstructor
public class DouyinVoucherServiceImpl implements DouyinVoucherService {
    private final SalonDouyinVoucherMapper mapper;
    private final DouyinOrderService orders;
    private final MemberBalanceBatchService batches;
    private final SalonStoreMapper stores;
    private final SalonStorePermissionService permission;
    private final DouyinVoucherClient client;
    private final DouyinVoucherConverter converter;
    private final Sm4Cipher cipher;
    private final TransactionTemplate transactions;
    private final Environment env;

    private static LocalDateTime now() {
        return LocalDateTime.now(ZoneId.of("Asia/Shanghai"));
    }

    private Long tenant() {
        if (SecurityUtils.getUserId() == null || SecurityUtils.getTenantId() == null)
            throw new BizException("请先登录并选择租户");
        return SecurityUtils.getTenantId();
    }

    private void access(Long storeId) {
        var store = stores.selectById(storeId);
        if (store == null || !tenant().equals(store.getTenantId()) || !permission.canAccessStore(storeId))
            throw new BizException("无权操作该门店");
    }

    private void staffAccess(Long storeId) {
        access(storeId);
        if (!mapper.activeStaff(tenant(), storeId, SecurityUtils.getUserId()))
            throw new BizException("只允许本店在职员工操作团购券");
    }

    @Override
    public Page<DouyinVoucherVO> page(DouyinVoucherQuery q) {
        access(q.getStoreId());
        var page = mapper.selectPage(new Page<>(q.getPageNum(), q.getPageSize()),
                Wrappers.<SalonDouyinVoucher>lambdaQuery()
                        .eq(SalonDouyinVoucher::getTenantId, tenant())
                        .eq(SalonDouyinVoucher::getStoreId, q.getStoreId())
                        .ne(SalonDouyinVoucher::getStatus, "PREPARED")
                        .orderByDesc(SalonDouyinVoucher::getVerifiedAt, SalonDouyinVoucher::getId));
        Page<DouyinVoucherVO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(page.getRecords().stream().map(this::view).toList());
        return result;
    }

    @Override
    @Transactional(propagation = Propagation.NEVER)
    public List<DouyinVoucherVO> prepare(DouyinPrepareForm form) {
        staffAccess(form.getStoreId());
        String poi = client.poi(tenant(), form.getStoreId());
        var preparation = client.prepare(tenant(), poi, form.getCode());
        String batch = UUID.randomUUID().toString();
        return transactions.execute(tx -> {
            List<DouyinVoucherVO> tickets = new ArrayList<>();
            for (var ticket : preparation.tickets()) {
                SalonDouyinVoucher row = new SalonDouyinVoucher();
                row.setTenantId(tenant());
                row.setStoreId(form.getStoreId());
                row.setPoiId(poi);
                row.setBatchNo(batch);
                row.setCertificateId(ticket.id());
                row.setTitle(ticket.title());
                row.setSkuId(ticket.sku());
                row.setProductId(ticket.product());
                row.setBuyerPaid(ticket.paid());
                row.setPlatformOrder(ticket.order());
                row.setCodeCipher(cipher.encrypt(ticket.encryptedCode()));
                row.setTokenCipher(cipher.encrypt(preparation.token()));
                row.setStatus("PREPARED");
                row.setCreateTime(now());
                row.setCreateBy(SecurityUtils.getUserId());
                mapper.insert(row);
                tickets.add(orders.describe(row, mapper.plan(row, null)));
            }
            return tickets;
        });
    }

    private DouyinVoucherVO view(SalonDouyinVoucher row) {
        var result = converter.toVO(row);
        if (!SecurityUtils.getPermissions().contains("biz:douyin:settle")) {
            result.setStatementRef(null);
            result.setSettledBy(null);
            result.setSettledNet(null);
            result.setSettledFee(null);
            result.setSettledGross(null);
            result.setReceivedDate(null);
        }
        return result;
    }

    private SalonDouyinVoucher load(Long id) {
        var row = mapper.selectById(id);
        if (row == null || !tenant().equals(row.getTenantId())) throw new BizException("记录不存在");
        staffAccess(row.getStoreId());
        if (!row.getPoiId().equals(client.poi(tenant(), row.getStoreId())))
            throw new BizException("门店绑定已变更，请核对原渠道");
        return row;
    }

    // 单句条件更新先占用，释放连接后再调平台。超时、进程中断均保留占用，不重发。
    private void claim(SalonDouyinVoucher row, String state, String reason) {
        var update = Wrappers.<SalonDouyinVoucher>lambdaUpdate()
                .eq(SalonDouyinVoucher::getTenantId, tenant())
                .eq(SalonDouyinVoucher::getId, row.getId())
                .eq(SalonDouyinVoucher::getStatus, row.getStatus())
                .set(SalonDouyinVoucher::getStatus, state);
        if (reason == null) update.set(SalonDouyinVoucher::getVerifiedAt, now())
                .set(SalonDouyinVoucher::getPlanId, row.getPlanId())
                .set(SalonDouyinVoucher::getMemberId,row.getMemberId())
                .set(SalonDouyinVoucher::getGiftAmount,row.getGiftAmount())
                .set(SalonDouyinVoucher::getStaffId, row.getStaffId())
                .set(SalonDouyinVoucher::getAssistantId, row.getAssistantId())
                .set(SalonDouyinVoucher::getExpectedAmount, row.getExpectedAmount());
        else update.isNull(SalonDouyinVoucher::getSettledAt).set(SalonDouyinVoucher::getCancelReason, reason)
                .set(SalonDouyinVoucher::getCancelBy, SecurityUtils.getUserId());
        try {
            if (mapper.update(null, update) != 1) throw new BizException("记录已变更，请刷新台账");
        } catch (DuplicateKeyException duplicate) {
            throw new BizException("券码或验券批次已提交，请核对台账");
        }
        row.setStatus(state);
    }

    private DouyinVoucherVO finish(SalonDouyinVoucher row, DouyinVoucherClient.Outcome outcome) {
        String next = outcome.status();
        if ("VERIFIED".equals(next) && row.getPlanId() != null) next = "POSTING";
        if ("CANCELLED".equals(next) && row.getOrderId() != null) next = "REVERSING";
        var update = Wrappers.<SalonDouyinVoucher>lambdaUpdate()
                .eq(SalonDouyinVoucher::getTenantId, tenant())
                .eq(SalonDouyinVoucher::getId, row.getId())
                .eq(SalonDouyinVoucher::getStatus, row.getStatus())
                .set(SalonDouyinVoucher::getStatus, next)
                .set(SalonDouyinVoucher::getTokenCipher, null)
                .set(outcome.verifyId()!=null, SalonDouyinVoucher::getVerifyId, outcome.verifyId())
                .set("CANCELLED".equals(outcome.status()), SalonDouyinVoucher::getCancelledAt, now());
        if (mapper.update(null, update) != 1) throw new BizException("核销状态已变更，请刷新台账");
        if (Set.of("POSTING","REVERSING").contains(next)) return orders.post(row);
        return converter.toVO(load(row.getId()));
    }

    @Override
    public List<DouyinLineVO> options(Long storeId) {
        staffAccess(storeId);
        return orders.options(tenant(), null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DouyinVoucherVO bind(Long id, DouyinPlanForm form) {
        var row = load(id);
        if (!row.getCreateBy().equals(SecurityUtils.getUserId()) || !"PREPARED".equals(row.getStatus())
                || !row.getCreateTime().plusMinutes(5).isAfter(now())) throw new BizException("请本人重新验券");
        return orders.bind(row, form);
    }

    @Override
    @Transactional(rollbackFor=Exception.class)
    public DouyinVoucherVO credit(Long id, DouyinCreditForm form) {
        var row=load(id);
        if (!row.getCreateBy().equals(SecurityUtils.getUserId()) || !"PREPARED".equals(row.getStatus())
                || !row.getCreateTime().plusMinutes(5).isAfter(now())) throw new BizException("请本人重新验券");
        return orders.credit(row,form);
    }

    @Override
    @Transactional(propagation = Propagation.NEVER)
    public DouyinVoucherVO verify(Long id, DouyinVerifyForm form) {
        var row = load(id);
        if (!row.getCreateBy().equals(SecurityUtils.getUserId())) throw new BizException("请本人重新验券");
        if ("VERIFIED".equals(row.getStatus())) return view(row);
        if (!"PREPARED".equals(row.getStatus()) || !row.getCreateTime().plusMinutes(5).isAfter(now()))
            throw new BizException("当前记录不可核销，请刷新台账或重新验券");
        orders.assign(row, form);
        claim(row, "VERIFYING", null);
        DouyinVoucherClient.Outcome result;
        try {
            result = client.verify(row);
        } catch (RuntimeException e) {
            result = new DouyinVoucherClient.Outcome("UNKNOWN", null);
        }
        return finish(row, result);
    }

    @Override
    @Transactional(propagation = Propagation.NEVER)
    public DouyinVoucherVO cancel(Long id, String reason) {
        var row = load(id);
        if ("CANCELLED".equals(row.getStatus())) return converter.toVO(row);
        if (row.getMemberId()!=null) throw new BizException("已充值，禁止直接撤销，请先核查会员权益");
        if (row.getSettledAt() != null) throw new BizException("已核对到账，不可撤销");
        if (!"VERIFIED".equals(row.getStatus()) || !row.getVerifiedAt().plusHours(1).isAfter(now()))
            throw new BizException("仅支持撤销一小时内核销成功的券");
        claim(row, "CANCELLING", reason);
        String state = "CANCELLED";
        try {
            client.cancel(row);
        } catch (RuntimeException e) {
            state = "CANCEL_UNKNOWN";
        }
        return finish(row, new DouyinVoucherClient.Outcome(state, row.getVerifyId()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DouyinVoucherVO settle(Long id, DouyinSettlementForm form) {
        var row = mapper.selectOne(Wrappers.<SalonDouyinVoucher>lambdaQuery()
                .eq(SalonDouyinVoucher::getTenantId, tenant()).eq(SalonDouyinVoucher::getId, id).last("FOR UPDATE"));
        if (row == null) throw new BizException("记录不存在");
        staffAccess(row.getStoreId());
        if (!"VERIFIED".equals(row.getStatus()) || row.getOrderId() == null )
            throw new BizException("仅可核对已开单的有效核销");
        boolean correcting=row.getSettledAt()!=null;
        if (correcting && (!row.getSettlementVersion().equals(form.getVersion()) || form.getReason()==null || form.getReason().isBlank()))
            throw new BizException("已到账，请刷新并填写更正原因");
        if (!correcting && form.getVersion()!=null) throw new BizException("请先核对到账");
        if (form.getSettledGross().subtract(form.getSettledFee()).compareTo(form.getSettledNet()) != 0)
            throw new BizException("费前分账减手续费必须等于实际到账");
        if (form.getReceivedDate().isBefore(row.getVerifiedAt().toLocalDate()) || form.getReceivedDate().isAfter(now().toLocalDate()))
            throw new BizException("到账日期须在核销日至今天之间");
        row.setStatementRef(form.getStatementRef());
        row.setSettledGross(form.getSettledGross());
        row.setSettledNet(form.getSettledNet());
        row.setSettledFee(form.getSettledFee());
        row.setReceivedDate(form.getReceivedDate());
        row.setSettledBy(SecurityUtils.getUserId());
        row.setSettledAt(now());
        row.setSettlementVersion(row.getSettlementVersion()+1);
        if (row.getMemberId()!=null) batches.confirmNetValue(row.getOrderId(),row.getSettledNet());
        if (correcting) mapper.revision(row,form.getReason().trim(),IdUtil.getSnowflakeNextId());
        try {
            mapper.updateById(row);
        } catch (DuplicateKeyException e) {
            throw new BizException("此账单明细已被核对，请核实编号");
        }
        return converter.toVO(row);
    }

    @Override
    public DouyinSyncVO probe(Long store) {
        staffAccess(store);
        var result=new DouyinSyncVO();
        result.setMessage(client.probe(tenant(),client.poi(tenant(),store)));
        return result;
    }

    @Override
    public DouyinSyncVO sync(DouyinSyncForm form) {
        staffAccess(form.getStoreId());
        return pull(new Scope(tenant(),form.getStoreId(),form.getBillDate()),true);
    }

    // 每次调度只处理一个指定门店的一页。滚动续取昨日账单，跨日未完成的页可由界面续取。
    @Override
    public void syncConfigured() {
        String[] scope=env.getProperty("SALON_DOUYIN_SYNC_STORE","").split("/");
        if (scope.length!=2) throw new BizException("请配置同步租户与门店");
        Long t=Long.valueOf(scope[0]), store=Long.valueOf(scope[1]);
        TenantContextRunner.run(t,()->{
            var target=stores.selectById(store);
            if (target!=null && t.equals(target.getTenantId()) && Integer.valueOf(1).equals(target.getStatus()))
                pull(new Scope(t,store,now().toLocalDate().minusDays(1)),false);
        });
    }

    private DouyinSyncVO pull(Scope q,boolean interactive) {
        String poi=client.poi(q.tenant(),q.store());
        var result=new DouyinSyncVO();
        var progress=mapper.cursor(q);
        String previous=progress==null?null:progress.pageCursor();
        List<Bill> bills=new ArrayList<>();
        String next="0";
        if ("DEMO".equals(poi)) {
            for (var row:mapper.selectList(Wrappers.<SalonDouyinVoucher>lambdaQuery()
                    .eq(SalonDouyinVoucher::getTenantId,q.tenant()).eq(SalonDouyinVoucher::getStoreId,q.store())
                    .eq(SalonDouyinVoucher::getPoiId,poi).eq(SalonDouyinVoucher::getStatus,"VERIFIED")
                    .ge(SalonDouyinVoucher::getVerifiedAt,q.day().atStartOfDay())
                    .lt(SalonDouyinVoucher::getVerifiedAt,q.day().plusDays(1).atStartOfDay()))) {
                if (row.getPlatformOrder()!=null) bills.add(new Bill("DEMO-"+row.getId(),row.getCertificateId(),
                        row.getPlatformOrder(),row.getBuyerPaid(),"DEMO"));
            }
        } else {
            var data=client.ledger(q.tenant(),q.day().toString(),previous==null?"0":previous);
            if (!data.path("ledger_records").isArray() || !data.path("has_more").isBoolean())
                throw new BizException("账单结构异常，请检查平台响应");
            for (var b:data.path("ledger_records")) {
                if (!poi.equals(b.path("poi_id").asText())) continue;
                String id=b.path("ledger_id").asText(""), order=b.path("order_id").asText("");
                String cert=b.path("certificate").path("certificate_id").asText("");
                if (id.isBlank() || cert.isBlank() || order.isBlank()) throw new BizException("账单缺少唯一标识");
                var cents=b.path("amount").path("pay");
                bills.add(new Bill(id,cert,order,cents.isIntegralNumber()&&cents.canConvertToLong()
                        ?BigDecimal.valueOf(cents.asLong(),2):null,b.path("status").asText()));
            }
            if (data.path("has_more").asBoolean()) {
                next=data.path("cursor").asText("");
                if (next.isBlank() || next.equals(previous) || "0".equals(next)) throw new BizException("账单游标异常");
                result.setMore(true);
            }
        }
        String cursor=next;
        transactions.executeWithoutResult(tx->{
            if (mapper.progress(q,cursor,progress==null?null:progress.updatedAt())!=1)
                throw new BizException("账单进度已更新，请重新同步");
            if (!bills.isEmpty()) mapper.bills(q,bills);
        });
        result.setMessage(("DEMO".equals(poi)?"本地演示 · ":"")+"本页同步 "+bills.size()+" 条"+(result.isMore()?"，请继续拉取":"，仅作核对"));
        if (interactive) result.setRecords(mapper.compare(q));
        return result;
    }

    @Override
    public DouyinVoucherVO check(Long id) {
        var row = load(id);
        if (Set.of("POSTING", "REVERSING").contains(row.getStatus())) return orders.post(row);
        if (!Set.of("VERIFYING","UNKNOWN","CANCELLING","CANCEL_UNKNOWN").contains(row.getStatus()))
            throw new BizException("仅允许核对待确认记录");
        return finish(row, client.check(row));
    }
}
