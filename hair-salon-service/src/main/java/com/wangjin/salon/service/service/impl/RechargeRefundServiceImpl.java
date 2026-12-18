package com.wangjin.salon.service.service.impl;

import cn.hutool.core.util.IdUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.wangjin.common.exception.BizException;
import com.wangjin.salon.service.converter.RechargeRefundConverter;
import com.wangjin.salon.service.mapper.*;
import com.wangjin.salon.service.model.entity.*;
import com.wangjin.salon.service.model.form.RechargeRefundForm;
import com.wangjin.salon.service.model.vo.RechargeRefundVO;
import com.wangjin.salon.service.pay.ChannelRefundResult;
import com.wangjin.salon.service.pay.PayChannel;
import com.wangjin.salon.service.pay.RefundCommand;
import com.wangjin.salon.service.config.PayProperties;
import com.wangjin.salon.service.service.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** 外部退款调用位于数据库事务之外；持久化单号、批次占用和终态确认均可安全重放。 */
@Service
@RequiredArgsConstructor
public class RechargeRefundServiceImpl implements RechargeRefundService {
    private final SalonRechargeRefundMapper refundMapper;
    private final SalonRechargeOrderMapper rechargeMapper;
    private final SalonMemberBalanceBatchMapper batchMapper;
    private final SalonMemberMapper memberMapper;
    private final SalonPayRecordMapper payMapper;
    private final SalonBalanceAllocationMapper allocationMapper;
    private final SalonRefundOrderMapper orderRefundMapper;
    private final SalonStorePermissionService permission;
    private final TenantPayConfigService payConfig;
    private final List<PayChannel> channels;
    private final MemberBalanceBatchService batches;
    private final RechargeRefundConverter converter;
    private final TransactionTemplate transactions;
    private final PayProperties payProperties;
    private final CommissionService commissionService;

    @Override public RechargeRefundVO preview(Long rechargeId, String type) {
        return converter.entity2Vo(build(rechargeId, type, false));
    }

    @Override public RechargeRefundVO apply(Long rechargeId, RechargeRefundForm form) {
        assertNoOuterTransaction();
        Long id = transactions.execute(status -> {
            SalonRechargeRefund refund = build(rechargeId, form.getRefundType(), true);
            refund.setRefundNo("RR" + IdUtil.getSnowflakeNextIdStr()); refund.setReason(form.getReason());
            refund.setStatus("REQUESTED"); refundMapper.insert(refund); return refund.getId();
        });
        return execute(id);
    }

    private SalonRechargeRefund build(Long rechargeId, String type, boolean lock) {
        if (!List.of("REVERSAL", "RETURN_CARD").contains(type)) throw new BizException("退款类型不正确");
        SalonRechargeOrder recharge = rechargeMapper.selectById(rechargeId);
        if (recharge == null || !Integer.valueOf(1).equals(recharge.getStatus())) throw new BizException("仅已支付充值可以撤销或退卡");
        permission.assertStoreAccessible(recharge.getStoreId(), "无权限退款该充值");
        if (Integer.valueOf(9).equals(recharge.getPayMethod())) throw new BizException("抖音储值券禁止普通退卡，请核对平台与会员权益");
        if (lock) memberMapper.selectOne(Wrappers.<SalonMember>lambdaQuery().eq(SalonMember::getId, recharge.getMemberId()).last("FOR UPDATE"));
        SalonMemberBalanceBatch batch = batchMapper.selectOne(Wrappers.<SalonMemberBalanceBatch>lambdaQuery()
                .eq(SalonMemberBalanceBatch::getRechargeOrderId, rechargeId));
        if (batch == null || !"ACTIVE".equals(batch.getStatus())) throw new BizException("该充值没有可退权益批次");
        if (refundMapper.selectCount(Wrappers.<SalonRechargeRefund>lambdaQuery().eq(SalonRechargeRefund::getBatchId, batch.getId())) > 0) {
            throw new BizException("该批次已有退款单，请查看并重试原退款单");
        }
        boolean consumed = allocationMapper.selectCount(Wrappers.<SalonBalanceAllocation>lambdaQuery().eq(SalonBalanceAllocation::getBatchId, batch.getId())) > 0;
        if ("REVERSAL".equals(type) && consumed) throw new BizException("充值权益已使用，请按剩余本金退卡");
        if (orderRefundMapper.selectCount(Wrappers.<SalonRefundOrder>lambdaQuery()
                .eq(SalonRefundOrder::getMemberId, recharge.getMemberId()).eq(SalonRefundOrder::getStatus, 0)) > 0) {
            throw new BizException("会员存在处理中消费退款，请待终态后再退卡");
        }
        SalonRechargeRefund refund = new SalonRechargeRefund(); refund.setRechargeOrderId(rechargeId);
        refund.setBatchId(batch.getId()); refund.setMemberId(recharge.getMemberId()); refund.setStoreId(recharge.getStoreId());
        refund.setRefundType(type); refund.setPrincipalAmount(batch.getPrincipalRemaining());
        refund.setGiftAmount(batch.getGiftRemaining()); refund.setFrozenAmount(batch.getFrozenGiftRemaining());
        refund.setNetValueAmount(batch.getNetValueRemaining()); refund.setPayMethod(recharge.getPayMethod());
        SalonPayRecord record = payMapper.selectOne(Wrappers.<SalonPayRecord>lambdaQuery().eq(SalonPayRecord::getBizType, 1)
                .eq(SalonPayRecord::getBizId, rechargeId).in(SalonPayRecord::getStatus, "paid", "refunded"));
        if (record != null) { refund.setPayRecordId(record.getId()); refund.setChannel(record.getChannel()); }
        return refund;
    }

    @Override public RechargeRefundVO detail(Long id) { return converter.entity2Vo(require(id, true)); }

    @Override public List<RechargeRefundVO> listByRecharge(Long rechargeId) {
        SalonRechargeOrder recharge = rechargeMapper.selectById(rechargeId);
        if (recharge == null) throw new BizException("充值单不存在");
        permission.assertStoreAccessible(recharge.getStoreId(), "无权限查看该充值退款");
        return refundMapper.selectList(Wrappers.<SalonRechargeRefund>lambdaQuery()
                .eq(SalonRechargeRefund::getRechargeOrderId, rechargeId).orderByDesc(SalonRechargeRefund::getCreateTime))
                .stream().map(converter::entity2Vo).toList();
    }

    @Override public RechargeRefundVO execute(Long id) {
        assertNoOuterTransaction();
        require(id, true);
        return executeInternal(id);
    }

    /** 调度任务和查单补偿复用原退款单号，租户上下文已由调用方设置，无需登录门店权限。 */
    private RechargeRefundVO executeInternal(Long id) {
        SalonRechargeRefund refund = require(id, false);
        if ("SUCCESS".equals(refund.getStatus())) return converter.entity2Vo(refund);
        if (refund.getPrincipalAmount().signum() == 0) {
            // 本金已消费完毕时只撤回剩余赠送，不向渠道发起无效的0元退款。
            accept(id, new ChannelRefundResult(ChannelRefundResult.SUCCESS, null, "ZERO_CASH_RIGHTS_REVERSAL"));
            return converter.entity2Vo(require(id, false));
        }
        if (refund.getChannel() == null) return converter.entity2Vo(refund);
        Integer claimed = transactions.execute(status -> refundMapper.update(null, Wrappers.<SalonRechargeRefund>lambdaUpdate()
                .set(SalonRechargeRefund::getStatus, "PROCESSING").set(SalonRechargeRefund::getLastError, null)
                .eq(SalonRechargeRefund::getId, id).ne(SalonRechargeRefund::getStatus, "SUCCESS")));
        if (claimed == null || claimed == 0) return converter.entity2Vo(require(id, false));
        ChannelRefundResult result;
        try {
            SalonPayRecord payment = payMapper.selectById(refund.getPayRecordId());
            if (payment == null) throw new BizException("原支付流水不存在，请核对原充值资金");
            PayChannel channel = channel(refund.getChannel());
            String notifyUrl = "wxpay".equals(refund.getChannel())
                    ? payProperties.buildNotifyUrl("wxpay-refund", refund.getTenantId()) : null;
            result = channel.refund(new RefundCommand(payment.getOutTradeNo(), refund.getRefundNo(),
                    refund.getPrincipalAmount(), payment.getAmount(), refund.getReason(), notifyUrl), payConfig.requireActiveConfig(refund.getChannel()));
        } catch (Exception exception) {
            // HTTP超时无法断言资金失败：保留PROCESSING，同幂等单号重试或查单，不能释放权益占用。
            transactions.executeWithoutResult(status -> refundMapper.update(null, Wrappers.<SalonRechargeRefund>lambdaUpdate()
                    .set(SalonRechargeRefund::getLastError, "退款结果未知，请查单或以原单重试")
                    .eq(SalonRechargeRefund::getId, id).ne(SalonRechargeRefund::getStatus, "SUCCESS")));
            return converter.entity2Vo(require(id, false));
        }
        // 本地权益确认失败不伪装成HTTP失败；保留原单处理中，由渠道查单/原幂等请求补偿。
        accept(id, result);
        return converter.entity2Vo(require(id, false));
    }

    @Override public RechargeRefundVO query(Long id) {
        assertNoOuterTransaction();
        require(id, true);
        return queryInternal(id);
    }

    @Override public RechargeRefundVO confirmOffline(Long id, String evidence) {
        assertNoOuterTransaction();
        SalonRechargeRefund refund = require(id, true);
        if (refund.getChannel() != null) throw new BizException("原路渠道退款不能凭线下凭证直接确认");
        if ("SUCCESS".equals(refund.getStatus())) return converter.entity2Vo(refund);
        if (evidence == null || evidence.isBlank()) throw new BizException("退款凭证不能为空");
        transactions.executeWithoutResult(status -> refundMapper.update(null, Wrappers.<SalonRechargeRefund>lambdaUpdate()
                .set(SalonRechargeRefund::getEvidenceReference, evidence).eq(SalonRechargeRefund::getId, id)));
        accept(id, new ChannelRefundResult("SUCCESS", null, null)); return detail(id);
    }

    private void accept(Long id, ChannelRefundResult result) {
        transactions.executeWithoutResult(status -> {
            SalonRechargeRefund initial = refundMapper.selectById(id);
            memberMapper.selectOne(Wrappers.<SalonMember>lambdaQuery().eq(SalonMember::getId, initial.getMemberId()).last("FOR UPDATE"));
            SalonRechargeRefund refund = refundMapper.selectOne(Wrappers.<SalonRechargeRefund>lambdaQuery().eq(SalonRechargeRefund::getId, id).last("FOR UPDATE"));
            if ("SUCCESS".equals(refund.getStatus())) return;
            if (result.channelRefundNo() != null) refund.setChannelRefundNo(result.channelRefundNo());
            if (result.rawPayload() != null) refund.setRawPayload(result.rawPayload());
            if (result.isSuccess()) {
                batches.reverseBatch(refund.getBatchId(), refund.getId()); refund.setStatus("SUCCESS"); refund.setSuccessTime(LocalDateTime.now(ZoneId.of("Asia/Shanghai")));
                refund.setLastError(null);
                if (refund.getPrincipalAmount().signum() == 0) refund.setEvidenceReference("零现金权益撤回（无需资金退款）");
                memberMapper.update(null, Wrappers.<SalonMember>lambdaUpdate().setSql("total_recharge_amount = GREATEST(COALESCE(total_recharge_amount,0) - " + refund.getPrincipalAmount().toPlainString() + ", 0)").eq(SalonMember::getId, refund.getMemberId()));
            } else if (ChannelRefundResult.FAILED.equals(result.status())) { refund.setStatus("FAILED"); refund.setLastError("渠道确认退款失败，可按原单重试"); }
            else refund.setStatus("PROCESSING");
            refundMapper.updateById(refund);
            if (result.isSuccess()) commissionService.reverseRecharge(refund.getId());
        });
    }

    @Override public boolean handleVerifiedResult(String refundNo, ChannelRefundResult result) {
        SalonRechargeRefund refund = refundMapper.selectOne(Wrappers.<SalonRechargeRefund>lambdaQuery().eq(SalonRechargeRefund::getRefundNo, refundNo));
        if (refund == null) return false; accept(refund.getId(), result); return true;
    }
    @Override public int compensateTenant() {
        assertNoOuterTransaction();
        List<SalonRechargeRefund> rows = refundMapper.selectList(Wrappers.<SalonRechargeRefund>lambdaQuery()
                .in(SalonRechargeRefund::getStatus, "REQUESTED", "PROCESSING", "FAILED")
                .and(w -> w.isNotNull(SalonRechargeRefund::getChannel).or().eq(SalonRechargeRefund::getPrincipalAmount, BigDecimal.ZERO))
                .orderByAsc(SalonRechargeRefund::getUpdateTime).last("LIMIT 100"));
        int count = 0;
        for (SalonRechargeRefund row : rows) {
            try { queryInternal(row.getId()); count++; } catch (RuntimeException ignored) { /* 保持持久化待处理，下轮重试。 */ }
        }
        return count;
    }
    private RechargeRefundVO queryInternal(Long id) {
        SalonRechargeRefund refund = require(id, false);
        if ("SUCCESS".equals(refund.getStatus())) return converter.entity2Vo(refund);
        if ("REQUESTED".equals(refund.getStatus()) || "FAILED".equals(refund.getStatus())
                || refund.getPrincipalAmount().signum() == 0) return executeInternal(id);
        if (refund.getChannel() != null) {
            ChannelRefundResult result;
            try {
                result = channel(refund.getChannel()).queryRefundStatus(refund.getRefundNo(), payConfig.requireActiveConfig(refund.getChannel()));
            } catch (UnsupportedOperationException exception) {
                // 支付宝等同步渠道超时后，以相同out_request_no重放，渠道幂等返回已退款结果。
                return executeInternal(id);
            } catch (RuntimeException exception) {
                // 微信明确不存在原退款单（含提交后HTTP前中断），才允许以原幂等键重发。
                if ("wxpay".equals(refund.getChannel()) && isRefundNotFound(exception)) return executeInternal(id);
                throw exception;
            }
            accept(id, result);
        }
        return converter.entity2Vo(require(id, false));
    }

    private boolean isRefundNotFound(Throwable exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            String message = cause.getMessage() == null ? "" : cause.getMessage().toUpperCase(Locale.ROOT);
            if (message.contains("NOT_FOUND") || message.contains("RESOURCE_NOT_EXISTS")
                    || message.contains("ORDER_NOT_EXIST") || message.contains("退款单不存在") || message.contains("退款订单不存在")) return true;
        }
        return false;
    }

    private void assertNoOuterTransaction() {
        if (TransactionSynchronizationManager.isActualTransactionActive()
                || TransactionSynchronizationManager.isSynchronizationActive()) throw new BizException("充值退款编排必须在数据库事务之外调用");
    }
    private SalonRechargeRefund require(Long id, boolean checkPermission) {
        SalonRechargeRefund refund = refundMapper.selectById(id);
        if (refund == null) throw new BizException("充值退款单不存在");
        if (checkPermission) permission.assertStoreAccessible(refund.getStoreId(), "无权限处理该充值退款"); return refund;
    }
    private PayChannel channel(String name) { return channels.stream().filter(c -> Objects.equals(c.channel(), name)).findFirst().orElseThrow(() -> new BizException("退款渠道未接入")); }
}
