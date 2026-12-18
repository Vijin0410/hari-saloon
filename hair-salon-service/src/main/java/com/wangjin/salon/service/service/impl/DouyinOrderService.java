package com.wangjin.salon.service.service.impl;

import cn.hutool.core.util.IdUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wangjin.common.exception.BizException;
import com.wangjin.common.security.util.SecurityUtils;
import com.wangjin.salon.service.converter.DouyinVoucherConverter;
import com.wangjin.salon.service.mapper.*;
import com.wangjin.salon.service.mapper.SalonDouyinVoucherMapper.Plan;
import com.wangjin.salon.service.model.entity.*;
import com.wangjin.salon.service.model.form.DouyinCreditForm;
import com.wangjin.salon.service.model.form.DouyinPlanForm;
import com.wangjin.salon.service.model.form.DouyinVerifyForm;
import com.wangjin.salon.service.model.vo.DouyinLineVO;
import com.wangjin.salon.service.model.vo.DouyinVoucherVO;
import com.wangjin.salon.service.service.CommissionService;
import com.wangjin.salon.service.service.RechargeOrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 普通单次服务券。套餐版本只追加，平台请求前固定分项价格与服务人员。 */
@Service
@RequiredArgsConstructor
public class DouyinOrderService {
    private final SalonDouyinVoucherMapper vouchers;
    private final SalonServiceItemMapper services;
    private final SalonOrderMapper orders;
    private final SalonOrderItemMapper items;
    private final SalonOrderPaymentMapper payments;
    private final SalonRefundOrderMapper refunds;
    private final SalonRefundPaymentMapper refundPayments;
    private final CommissionService commission;
    private final SalonMemberMapper members;
    private final SalonMemberBalanceMapper balances;
    private final SalonRechargeOrderMapper recharges;
    private final RechargeOrderService rechargeService;
    private final DouyinVoucherConverter converter;
    private final ObjectMapper json;

    List<DouyinLineVO> options(Long tenant, Set<Long> ids) {
        return services.selectList(Wrappers.<SalonServiceItem>lambdaQuery()
                .eq(SalonServiceItem::getTenantId, tenant).eq(SalonServiceItem::getStatus, 1)
                .in(ids != null, SalonServiceItem::getId, ids).orderByAsc(SalonServiceItem::getSort, SalonServiceItem::getId))
                .stream().map(converter::line).toList();
    }

    private void requireSku(SalonDouyinVoucher v) {
        if (v.getSkuId() == null || v.getSkuId().isBlank() || v.getProductId() == null || v.getProductId().isBlank())
            throw new BizException("平台缺少商品或规格标识，无法匹配服务");
    }

    DouyinVoucherVO bind(SalonDouyinVoucher v, DouyinPlanForm form) {
        requireSku(v);
        var ids = form.getItems().stream().map(x -> x.getServiceId()).collect(Collectors.toSet());
        var catalog = index(v, ids);
        var lines = form.getItems().stream().map(x -> {
            var line = catalog.get(x.getServiceId());
            if (line == null) throw new BizException("服务不存在或已停用");
            // 同一服务可重复出现，每次独立分配金额。
            return converter.priced(line, x.getAmount());
        }).toList();
        return save(v,lines);
    }

    DouyinVoucherVO credit(SalonDouyinVoucher v,DouyinCreditForm form) {
        requireSku(v);
        var line=new DouyinLineVO();
        line.setName("会员储值");
        line.setAmount(form.getPrincipal());
        line.setGift(form.getGift());
        return save(v,List.of(line));
    }

    private DouyinVoucherVO save(SalonDouyinVoucher v,List<DouyinLineVO> lines) {
        try {
            var plan = new Plan(IdUtil.getSnowflakeNextId(), json.writeValueAsString(lines));
            vouchers.bind(v, plan, SecurityUtils.getUserId());
            return describe(v, plan);
        } catch (JsonProcessingException e) {
            throw new BizException("套餐保存失败");
        }
    }

    private Map<Long,DouyinLineVO> index(SalonDouyinVoucher v, Set<Long> ids) {
        return options(v.getTenantId(), ids).stream().collect(Collectors.toMap(DouyinLineVO::getServiceId, Function.identity()));
    }

    private List<DouyinLineVO> lines(Plan plan) {
        if (plan == null) throw new BizException("请先绑定服务套餐");
        try {
            return json.readValue(plan.itemsJson(), new TypeReference<>() {});
        } catch (JsonProcessingException e) {
            throw new BizException("套餐快照无法读取，请联系管理员");
        }
    }

    DouyinVoucherVO describe(SalonDouyinVoucher v, Plan plan) {
        var vo = converter.toVO(v);
        if (plan != null) {
            vo.setItems(lines(plan));
            vo.setPlanId(plan.id());
            vo.setGiftAmount(vo.getItems().get(0).getGift());
            vo.setExpectedAmount(vo.getItems().stream().map(DouyinLineVO::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
        }
        return vo;
    }

    void assign(SalonDouyinVoucher v, DouyinVerifyForm form) {
        requireSku(v);
        var vo = describe(v, vouchers.plan(v, null));
        if (vo.getPlanId() == null || !vo.getPlanId().equals(form.getPlanId()))
            throw new BizException("请重新查验并确认最新套餐");
        if (vo.getGiftAmount()!=null) {
            if (form.getMemberId()==null || form.getAssistantId()!=null) throw new BizException("储值券需选择会员和销售人员，不支持助理");
            if (!SecurityUtils.getPermissions().contains("biz:recharge:add"))
                throw new BizException("无会员充值权限");
            v.setMemberId(form.getMemberId());
            v.setGiftAmount(vo.getGiftAmount());
            checkMember(v,false);
        } else {
            if (form.getMemberId()!=null) throw new BizException("服务券不支持充值");
            validateServices(v,vo);
        }
        if (form.getStaffId()==null || form.getStaffId().equals(form.getAssistantId())
                || !vouchers.activeStaff(v.getTenantId(),v.getStoreId(),form.getStaffId())
                || (form.getAssistantId()!=null && !vouchers.activeStaff(v.getTenantId(),v.getStoreId(),form.getAssistantId())))
            throw new BizException("请选择不同的本店在职服务人员和助理");
        v.setStaffId(form.getStaffId());
        v.setAssistantId(form.getAssistantId());
        v.setPlanId(vo.getPlanId());
        v.setExpectedAmount(vo.getExpectedAmount());
    }

    private void validateServices(SalonDouyinVoucher v,DouyinVoucherVO vo) {
        var catalog = index(v, vo.getItems().stream().map(DouyinLineVO::getServiceId).collect(Collectors.toSet()));
        for (var line : vo.getItems()) {
            var current = catalog.get(line.getServiceId());
            if (current == null || !current.getName().equals(line.getName())
                    || !Objects.equals(current.getCommissionable(), line.getCommissionable())
                    || current.getStandardPrice().compareTo(line.getStandardPrice()) != 0)
                throw new BizException("服务已变更，请重新绑定套餐");
        }
    }

    private void checkMember(SalonDouyinVoucher v,boolean lock) {
        var member=members.selectOne(Wrappers.<SalonMember>lambdaQuery().eq(SalonMember::getTenantId,v.getTenantId())
                .eq(SalonMember::getStoreId,v.getStoreId()).eq(SalonMember::getId,v.getMemberId())
                .eq(SalonMember::getStatus,1).last(lock,"FOR UPDATE"));
        if (member==null) throw new BizException("会员已停用或不属于本店");
        if (balances.selectCount(Wrappers.<SalonMemberBalance>lambdaQuery()
                .eq(SalonMemberBalance::getTenantId,v.getTenantId()).eq(SalonMemberBalance::getMemberId,v.getMemberId()))!=1)
            throw new BizException("请先核对会员余额档案");
    }

    private void recharge(SalonDouyinVoucher v) {
        checkMember(v,true);
        var order=new SalonRechargeOrder();
        order.setStoreId(v.getStoreId());
        order.setRechargeNo("DYC"+v.getId());
        order.setMemberId(v.getMemberId());
        order.setPrincipalAmount(v.getExpectedAmount());
        order.setGiftAmount(v.getGiftAmount());
        order.setGiftSource(4);
        order.setGiftFrozen(0);
        order.setPayMethod(SalonOrderPayment.METHOD_DOUYIN);
        order.setStatus(SalonRechargeOrder.STATUS_PAID);
        order.setPayTime(v.getVerifiedAt());
        order.setOperatorId(v.getCreateBy());
        order.setSalesStaffId(v.getStaffId());
        order.setRemark("抖音储值券 "+v.getVerifyId());
        recharges.insert(order);
        rechargeService.settleRecharge(order);
        v.setOrderId(order.getId());
        v.setOrderNo(order.getRechargeNo());
    }

    /** 先持久化平台结果再独立入账。补记仅重放本地事务，行锁确保只落一次。 */
    @Transactional(rollbackFor = Exception.class)
    public DouyinVoucherVO post(SalonDouyinVoucher source) {
        var v = vouchers.selectOne(Wrappers.<SalonDouyinVoucher>lambdaQuery()
                .eq(SalonDouyinVoucher::getTenantId, source.getTenantId())
                .eq(SalonDouyinVoucher::getId, source.getId()).last("FOR UPDATE"));
        if ("POSTING".equals(v.getStatus())) {
            if (v.getMemberId()!=null) recharge(v); else create(v);
            v.setStatus("VERIFIED");
        } else if ("REVERSING".equals(v.getStatus())) {
            reverse(v);
            v.setStatus("CANCELLED");
        } else return converter.toVO(v);
        vouchers.updateById(v);
        return converter.toVO(v);
    }

    private void create(SalonDouyinVoucher v) {
        var order = new SalonOrder();
        order.setOrderNo("DY" + v.getId());
        order.setStoreId(v.getStoreId());
        order.setCreateBy(v.getCreateBy());
        order.setItemAmount(v.getExpectedAmount());
        order.setPayableAmount(v.getExpectedAmount());
        order.setReceivedAmount(v.getExpectedAmount());
        order.setPaidTime(v.getVerifiedAt());
        order.setStatus(SalonOrder.STATUS_PAID);
        order.setRemark("抖音团购 · 核销流水 " + v.getVerifyId());
        orders.insert(order);
        for (var line : lines(vouchers.plan(v, v.getPlanId()))) {
            var item = new SalonOrderItem();
            item.setOrderId(order.getId());
            item.setItemType(SalonOrderItem.TYPE_SERVICE);
            item.setItemId(line.getServiceId());
            item.setItemName(line.getName());
            item.setUnitPrice(line.getStandardPrice());
            item.setCommissionable(line.getCommissionable());
            item.setPrice(line.getAmount());
            item.setQuantity(1);
            item.setDiscountRate(BigDecimal.ONE);
            item.setSubtotal(line.getAmount());
            item.setStaffId(v.getStaffId());
            item.setAssistantId(v.getAssistantId());
            items.insert(item);
        }
        var payment = new SalonOrderPayment();
        payment.setOrderId(order.getId());
        payment.setPayMethod(SalonOrderPayment.METHOD_DOUYIN);
        payment.setAmount(v.getExpectedAmount());
        payments.insert(payment);
        commission.accrueOrder(order.getId());
        v.setOrderId(order.getId());
        v.setOrderNo(order.getOrderNo());
    }

    private void reverse(SalonDouyinVoucher v) {
        var order = orders.selectOne(Wrappers.<SalonOrder>lambdaQuery()
                .eq(SalonOrder::getTenantId, v.getTenantId()).eq(SalonOrder::getId, v.getOrderId()).last("FOR UPDATE"));
        if (order == null || order.getStatus() != SalonOrder.STATUS_PAID) throw new BizException("团购订单状态异常");
        var refund = new SalonRefundOrder();
        refund.setRefundNo("DR" + v.getId());
        refund.setOrderId(order.getId());
        refund.setOrderNo(order.getOrderNo());
        refund.setStoreId(v.getStoreId());
        refund.setRefundAmount(order.getReceivedAmount());
        refund.setReason(v.getCancelReason());
        refund.setStatus(SalonRefundOrder.STATUS_SUCCESS);
        refund.setSuccessTime(v.getCancelledAt());
        refund.setCreateBy(v.getCancelBy());
        refunds.insert(refund);
        var payment = new SalonRefundPayment();
        payment.setRefundId(refund.getId());
        payment.setPayMethod(SalonOrderPayment.METHOD_DOUYIN);
        payment.setAmount(order.getReceivedAmount());
        payment.setChannelStatus(SalonRefundPayment.CHANNEL_STATUS_SUCCESS);
        refundPayments.insert(payment);
        order.setStatus(SalonOrder.STATUS_REFUNDED);
        orders.updateById(order);
        commission.reverseRefund(refund.getId());
    }
}
