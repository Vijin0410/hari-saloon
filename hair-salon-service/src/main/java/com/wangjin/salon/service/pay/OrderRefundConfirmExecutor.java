package com.wangjin.salon.service.pay;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.wangjin.salon.service.mapper.SalonMemberMapper;
import com.wangjin.salon.service.mapper.SalonOrderMapper;
import com.wangjin.salon.service.mapper.SalonPayRecordMapper;
import com.wangjin.salon.service.mapper.SalonRefundOrderMapper;
import com.wangjin.salon.service.mapper.SalonRefundPaymentMapper;
import com.wangjin.salon.service.model.entity.SalonMember;
import com.wangjin.salon.service.model.entity.SalonOrder;
import com.wangjin.salon.service.model.entity.SalonOrderPayment;
import com.wangjin.salon.service.model.entity.SalonPayRecord;
import com.wangjin.salon.service.model.entity.SalonRefundOrder;
import com.wangjin.salon.service.model.entity.SalonRefundPayment;
import com.wangjin.salon.service.service.CommissionService;
import com.wangjin.salon.service.service.MemberAssetService;
import com.wangjin.salon.service.service.MemberBalanceBatchService;
import com.wangjin.salon.service.service.RefundPointService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * 订单退款确认执行器（P6，微信退款回调 / 渠道退款查单兜底 / 同步退款发起共用，渠道无关）。
 * <p>
 * 独立 bean 保证 {@code @Transactional} 生效（退款单占坑与系统内生效须同事务，防自调用失效）；
 * 渠道结果独立按行提交，成功不可回退；全部外部行成功后条件更新 status 0->1 确认整单。
 * 本地余额按原构成退回，积分与订单状态同一事务生效。
 * 须在租户上下文内调用。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderRefundConfirmExecutor {

    private final SalonRefundOrderMapper refundOrderMapper;
    private final SalonRefundPaymentMapper refundPaymentMapper;
    private final SalonOrderMapper orderMapper;
    private final SalonPayRecordMapper payRecordMapper;
    private final SalonMemberMapper memberMapper;
    private final MemberAssetService memberAssetService;
    private final CommissionService commissionService;
    private final MemberBalanceBatchService memberBalanceBatchService;
    private final RefundPointService refundPointService;

    /**
     * 确认退款并生效（幂等：重复回调/回调与查单竞争时只生效一次）。
     *
     * @param refundId 退款单ID
     * @return true=本次生效；false=此前已处理（幂等跳过）
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean confirm(Long refundId) {
        SalonRefundOrder refund = refundOrderMapper.selectById(refundId);
        if (refund == null) {
            throw new IllegalArgumentException("退款单不存在：" + refundId);
        }
        if (refund.getMemberId() != null) memberMapper.selectOne(Wrappers.<SalonMember>lambdaQuery()
                .eq(SalonMember::getId, refund.getMemberId()).last("FOR UPDATE"));
        SalonOrder order = orderMapper.selectOne(Wrappers.<SalonOrder>lambdaQuery()
                .eq(SalonOrder::getId, refund.getOrderId()).last("FOR UPDATE"));
        refund = refundOrderMapper.selectById(refundId);
        if (refund.getStatus() != SalonRefundOrder.STATUS_PROCESSING) return false;
        List<SalonRefundPayment> rows = refundPaymentMapper.selectList(
                Wrappers.<SalonRefundPayment>lambdaQuery().eq(SalonRefundPayment::getRefundId, refundId));
        // 任何单条外部成功都不能代表整单成功；明确失败和未知结果均继续占额度。
        if (rows.stream().anyMatch(row -> row.getChannel() != null
                && !SalonRefundPayment.CHANNEL_STATUS_SUCCESS.equals(row.getChannelStatus()))) return false;
        refundPointService.preview(order, refund);
        // 占坑：status 0->1 条件更新（并发/重试只成功一次）
        int claimed = refundOrderMapper.update(null, Wrappers.<SalonRefundOrder>lambdaUpdate()
                .set(SalonRefundOrder::getStatus, SalonRefundOrder.STATUS_SUCCESS)
                .set(SalonRefundOrder::getSuccessTime, LocalDateTime.now())
                .eq(SalonRefundOrder::getId, refundId)
                .eq(SalonRefundOrder::getStatus, SalonRefundOrder.STATUS_PROCESSING));
        if (claimed == 0) {
            log.info("退款单已确认过，幂等跳过 refundId={} refundNo={}", refundId, refund.getRefundNo());
            return false;
        }
        // 仅系统内行在整单确认时置成功；外部行由独立的结果事务持久化。
        refundPaymentMapper.update(null, Wrappers.<SalonRefundPayment>lambdaUpdate()
                .set(SalonRefundPayment::getChannelStatus, SalonRefundPayment.CHANNEL_STATUS_SUCCESS)
                .eq(SalonRefundPayment::getRefundId, refundId)
                .isNull(SalonRefundPayment::getChannel)
                .eq(SalonRefundPayment::getChannelStatus, SalonRefundPayment.CHANNEL_STATUS_PROCESSING));

        refundPointService.confirm(order, refund);
        refundOrderMapper.update(null, Wrappers.<SalonRefundOrder>lambdaUpdate()
                .set(SalonRefundOrder::getPointRefundPoints, refund.getPointRefundPoints())
                .set(SalonRefundOrder::getPointRefundAmount, refund.getPointRefundAmount())
                .set(SalonRefundOrder::getPointClawbackPoints, refund.getPointClawbackPoints())
                .set(SalonRefundOrder::getPointClawbackDeducted, refund.getPointClawbackDeducted())
                .set(SalonRefundOrder::getPointClawbackExpired, refund.getPointClawbackExpired())
                .set(SalonRefundOrder::getPointClawbackDebt, refund.getPointClawbackDebt())
                .eq(SalonRefundOrder::getId, refundId));

        // 2) 余额退回：按原消费批次和分摊构成累计恢复本金/赠送。
        for (SalonRefundPayment row : rows) {
            if (Objects.equals(row.getPayMethod(), SalonOrderPayment.METHOD_BALANCE)
                    && row.getAmount() != null && row.getAmount().compareTo(BigDecimal.ZERO) > 0) {
                refundBalance(refund, order, row.getAmount());
            }
        }

        // 3) 订单状态流转：累计退款（成功退款单汇总，含本次）达 received 即已退款，否则部分退款
        BigDecimal refundedTotal = sumRefunded(order.getId());
        int newStatus = refundedTotal.compareTo(order.getReceivedAmount()) >= 0
                ? SalonOrder.STATUS_REFUNDED : SalonOrder.STATUS_PART_REFUNDED;
        orderMapper.update(null, Wrappers.<SalonOrder>lambdaUpdate()
                .set(SalonOrder::getStatus, newStatus)
                .eq(SalonOrder::getId, order.getId())
                .in(SalonOrder::getStatus, SalonOrder.STATUS_PAID, SalonOrder.STATUS_PART_REFUNDED));

        // 4) 渠道支付流水 refunded：该流水累计成功退款达下单金额时置 refunded（部分退保持 paid，P8 对账区分）
        for (SalonRefundPayment row : rows) {
            if (row.getPayRecordId() != null) {
                markRecordRefunded(row.getPayRecordId(), refundId);
            }
        }
        log.info("订单退款确认生效 refundId={} refundNo={} orderId={} 退款总额={} 积分退回={} 订单状态={}",
                refundId, refund.getRefundNo(), order.getId(), refund.getRefundAmount(),
                refund.getPointRefundPoints(), newStatus);
        commissionService.reverseRefund(refundId);
        return true;
    }

    /**
     * 渠道分摊结果先独立提交。即使后续本地权益事务失败，已退款的证据与幂等键仍在。
     * SUCCESS 为不可回退终态，迟到的失败/处理中响应不能覆盖回调成功。
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public boolean recordPaymentResult(Long paymentId, ChannelRefundResult result, String reason) {
        SalonRefundPayment row = refundPaymentMapper.selectById(paymentId);
        if (row == null || row.getChannel() == null) throw new IllegalArgumentException("渠道退款分摊行不存在：" + paymentId);
        String state = result != null && result.isSuccess() ? SalonRefundPayment.CHANNEL_STATUS_SUCCESS
                : result != null && ChannelRefundResult.FAILED.equals(result.status()) ? SalonRefundPayment.CHANNEL_STATUS_FAILED
                : SalonRefundPayment.CHANNEL_STATUS_PROCESSING;
        var update = Wrappers.<SalonRefundPayment>lambdaUpdate()
                .set(SalonRefundPayment::getChannelStatus, state)
                .eq(SalonRefundPayment::getId, paymentId)
                .ne(SalonRefundPayment::getChannelStatus, SalonRefundPayment.CHANNEL_STATUS_SUCCESS);
        if (result != null && result.channelRefundNo() != null) update.set(SalonRefundPayment::getChannelRefundNo, result.channelRefundNo());
        if (result != null && result.rawPayload() != null) update.set(SalonRefundPayment::getRawPayload, result.rawPayload());
        if (SalonRefundPayment.CHANNEL_STATUS_SUCCESS.equals(state)) update.set(SalonRefundPayment::getChannelSuccessTime, LocalDateTime.now());
        update.set(SalonRefundPayment::getRemark, reason);
        int changed = refundPaymentMapper.update(null, update);
        if (SalonRefundPayment.CHANNEL_STATUS_SUCCESS.equals(state) && row.getPayRecordId() != null) markRecordRefunded(row.getPayRecordId(), row.getRefundId());
        return changed > 0;
    }

    /**
     * 兼容旧调用方的失败留痕；保留整单处理中与额度，仅标记未成功外部行。
     *
     * @param refundId 退款单ID
     * @param reason   失败原因（留痕 remark）
     * @return true=本次置失败；false=此前已处理（幂等跳过）
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean fail(Long refundId, String reason) {
        SalonRefundOrder refund = refundOrderMapper.selectById(refundId);
        if (refund == null) {
            throw new IllegalArgumentException("退款单不存在：" + refundId);
        }
        orderMapper.selectOne(Wrappers.<SalonOrder>lambdaQuery()
                .eq(SalonOrder::getId, refund.getOrderId()).last("FOR UPDATE"));
        int claimed = refundOrderMapper.update(null, Wrappers.<SalonRefundOrder>lambdaUpdate()
                .set(SalonRefundOrder::getRemark, "渠道退款失败：" + reason)
                .eq(SalonRefundOrder::getId, refundId)
                .eq(SalonRefundOrder::getStatus, SalonRefundOrder.STATUS_PROCESSING));
        if (claimed == 0) {
            return false;
        }
        log.warn("退款未完成，保留原单占额待重试 refundId={} refundNo={} 原因={}", refundId, refund.getRefundNo(), reason);
        return true;
    }

    /** 按原消费批次及原订单行恢复构成，缺失来源不得按旧算法猜测。 */
    private void refundBalance(SalonRefundOrder refund, SalonOrder order, BigDecimal amount) {
        memberBalanceBatchService.refund(refund.getMemberId(), order.getId(), refund.getId(), amount);
    }

    /** 订单累计成功退款总额（refund_amount 汇总，资金口径） */
    private BigDecimal sumRefunded(Long orderId) {
        List<SalonRefundOrder> refunds = refundOrderMapper.selectList(Wrappers.<SalonRefundOrder>lambdaQuery()
                .select(SalonRefundOrder::getRefundAmount)
                .eq(SalonRefundOrder::getOrderId, orderId)
                .eq(SalonRefundOrder::getStatus, SalonRefundOrder.STATUS_SUCCESS));
        return refunds.stream()
                .map(SalonRefundOrder::getRefundAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** 渠道支付流水退款全额退光时置 refunded（关联首次触发的退款单；精确分摊见 salon_refund_payment.pay_record_id） */
    private void markRecordRefunded(Long payRecordId, Long refundId) {
        SalonPayRecord record = payRecordMapper.selectById(payRecordId);
        if (record == null || !SalonPayRecord.STATUS_PAID.equals(record.getStatus())) {
            return;
        }
        List<SalonRefundPayment> rowsOnRecord = refundPaymentMapper.selectList(
                Wrappers.<SalonRefundPayment>lambdaQuery()
                        .select(SalonRefundPayment::getAmount)
                        .eq(SalonRefundPayment::getPayRecordId, payRecordId)
                        .eq(SalonRefundPayment::getChannelStatus, SalonRefundPayment.CHANNEL_STATUS_SUCCESS));
        BigDecimal refundedOnRecord = rowsOnRecord.stream()
                .map(SalonRefundPayment::getAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (refundedOnRecord.compareTo(record.getAmount()) >= 0) {
            payRecordMapper.update(null, Wrappers.<SalonPayRecord>lambdaUpdate()
                    .set(SalonPayRecord::getStatus, SalonPayRecord.STATUS_REFUNDED)
                    .set(SalonPayRecord::getRefundId, refundId)
                    .eq(SalonPayRecord::getId, payRecordId)
                    .eq(SalonPayRecord::getStatus, SalonPayRecord.STATUS_PAID));
        }
    }
}
