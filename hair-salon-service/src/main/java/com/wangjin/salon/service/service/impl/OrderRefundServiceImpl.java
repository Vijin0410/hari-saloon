package com.wangjin.salon.service.service.impl;

import cn.hutool.core.lang.Assert;
import cn.hutool.core.util.IdUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.wangjin.common.exception.BizException;
import com.wangjin.salon.service.config.PayProperties;
import com.wangjin.salon.service.converter.OrderRefundConverter;
import com.wangjin.salon.service.mapper.SalonBalanceAllocationMapper;
import com.wangjin.salon.service.mapper.SalonMemberBalanceBatchMapper;
import com.wangjin.salon.service.mapper.SalonMemberMapper;
import com.wangjin.salon.service.mapper.SalonOrderMapper;
import com.wangjin.salon.service.mapper.SalonOrderPaymentMapper;
import com.wangjin.salon.service.mapper.SalonPayRecordMapper;
import com.wangjin.salon.service.mapper.SalonRechargeRefundMapper;
import com.wangjin.salon.service.mapper.SalonRefundOrderMapper;
import com.wangjin.salon.service.mapper.SalonRefundPaymentMapper;
import com.wangjin.salon.service.model.entity.SalonBalanceAllocation;
import com.wangjin.salon.service.model.entity.SalonMember;
import com.wangjin.salon.service.model.entity.SalonMemberBalanceBatch;
import com.wangjin.salon.service.model.entity.SalonOrder;
import com.wangjin.salon.service.model.entity.SalonOrderPayment;
import com.wangjin.salon.service.model.entity.SalonPayRecord;
import com.wangjin.salon.service.model.entity.SalonRechargeRefund;
import com.wangjin.salon.service.model.entity.SalonRefundOrder;
import com.wangjin.salon.service.model.entity.SalonRefundPayment;
import com.wangjin.salon.service.model.entity.SalonTenantPayConfig;
import com.wangjin.salon.service.model.form.OrderRefundForm;
import com.wangjin.salon.service.model.vo.OrderRefundVO;
import com.wangjin.salon.service.pay.AlipayChannelService;
import com.wangjin.salon.service.pay.ChannelRefundResult;
import com.wangjin.salon.service.pay.OrderRefundConfirmExecutor;
import com.wangjin.salon.service.pay.PayChannel;
import com.wangjin.salon.service.pay.RefundCommand;
import com.wangjin.salon.service.pay.WxpayChannelService;
import com.wangjin.salon.service.service.MoneyAllocation;
import com.wangjin.salon.service.service.OrderRefundService;
import com.wangjin.salon.service.service.RefundPointService;
import com.wangjin.salon.service.service.SalonStorePermissionService;
import com.wangjin.salon.service.service.TenantPayConfigService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 订单退款（P6）：分摊、渠道调用与确认编排。
 * <p>
 * 先提交退款单与原渠道幂等单号并占额度，事务外逐行退款。
 * 成功行单独提交且不可回退；未知结果查单、失败行原单重试，全部外部行成功才生效本地权益。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderRefundServiceImpl implements OrderRefundService {

    /** 支付方式：2微信 3支付宝 5会员余额（与 OrderServiceImpl 一致） */
    private static final int METHOD_WXPAY = 2;
    private static final int METHOD_ALIPAY = 3;
    private static final int METHOD_BALANCE = 5;

    private final OrderRefundConverter refundConverter;
    private final SalonOrderMapper orderMapper;
    private final SalonOrderPaymentMapper orderPaymentMapper;
    private final SalonPayRecordMapper payRecordMapper;
    private final SalonRefundOrderMapper refundOrderMapper;
    private final SalonRefundPaymentMapper refundPaymentMapper;
    private final SalonMemberMapper memberMapper;
    private final SalonBalanceAllocationMapper allocationMapper;
    private final SalonMemberBalanceBatchMapper batchMapper;
    private final SalonRechargeRefundMapper rechargeRefundMapper;
    private final SalonStorePermissionService storePermissionService;
    private final TenantPayConfigService tenantPayConfigService;
    private final List<PayChannel> payChannels;
    private final PayProperties payProperties;
    private final OrderRefundConfirmExecutor confirmExecutor;
    private final RefundPointService refundPointService;
    private final TransactionTemplate transactions;

    @Override
    public OrderRefundVO apply(Long orderId, OrderRefundForm form) {
        assertNoOuterTransaction();
        Long refundId = transactions.execute(status -> createRefund(orderId, form));
        processChannels(refundId, false);
        return getRefundVO(refundId);
    }

    /** 仅事务内建立退款单和分摊，占住可退额度；绝不调用外部渠道。 */
    private Long createRefund(Long orderId, OrderRefundForm form) {
        SalonOrder initial = orderMapper.selectById(orderId);
        Assert.notNull(initial, "订单不存在");
        storePermissionService.assertStoreAccessible(initial.getStoreId(), "无权限退款该订单");
        if (initial.getMemberId() != null) {
            memberMapper.selectOne(Wrappers.<SalonMember>lambdaQuery().eq(SalonMember::getId, initial.getMemberId()).last("FOR UPDATE"));
        }
        SalonOrder order = orderMapper.selectOne(Wrappers.<SalonOrder>lambdaQuery().eq(SalonOrder::getId, orderId).last("FOR UPDATE"));
        Assert.notNull(order, "订单不存在");
        storePermissionService.assertStoreAccessible(order.getStoreId(), "无权限退款该订单");
        if (orderPaymentMapper.selectCount(Wrappers.<SalonOrderPayment>lambdaQuery()
                .eq(SalonOrderPayment::getOrderId, orderId).eq(SalonOrderPayment::getPayMethod, SalonOrderPayment.METHOD_DOUYIN)) > 0)
            throw new BizException("请在抖音核销台账撤销，禁止线下退款");
        Assert.isTrue(order.getStatus() == SalonOrder.STATUS_PAID || order.getStatus() == SalonOrder.STATUS_PART_REFUNDED, "仅已支付订单可退款");
        BigDecimal refundable = order.getReceivedAmount().subtract(sumOccupied(orderId));
        if (form.getRefundAmount().compareTo(refundable) > 0) throw new BizException("退款金额不能超过可退金额 " + refundable.stripTrailingZeros().toPlainString());
        if (refundOrderMapper.selectCount(Wrappers.<SalonRefundOrder>lambdaQuery().eq(SalonRefundOrder::getOrderId, orderId).eq(SalonRefundOrder::getStatus, SalonRefundOrder.STATUS_PROCESSING)) > 0) {
            throw new BizException("该订单已有处理中退款，请等待结果后重试");
        }
        boolean pointsOnly = order.getReceivedAmount().signum() == 0 && order.getPointDeductPoints() != null && order.getPointDeductPoints() > 0;
        if (form.getRefundAmount().signum() < 0 || (!pointsOnly && form.getRefundAmount().signum() == 0)) throw new BizException("资金退款金额必须大于0；纯积分订单请提交0元全单退积分");
        List<Allocation> allocations = allocate(orderId, form.getRefundAmount());
        if (allocations.isEmpty() && !pointsOnly) throw new BizException("无可退款的支付方式");
        BigDecimal balanceRefund = allocations.stream().filter(a -> a.payMethod == METHOD_BALANCE).map(a -> a.amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (balanceRefund.signum() > 0) assertRefundableSources(order);
        SalonRefundOrder refund = new SalonRefundOrder();
        refund.setStoreId(order.getStoreId()); refund.setRefundNo("SR" + IdUtil.getSnowflakeNextIdStr());
        refund.setOrderId(orderId); refund.setOrderNo(order.getOrderNo()); refund.setMemberId(order.getMemberId()); refund.setRefundAmount(form.getRefundAmount());
        refundPointService.preview(order, refund);
        refund.setBalanceRefundAmount(balanceRefund);
        refund.setReason(form.getReason()); refund.setStatus(SalonRefundOrder.STATUS_PROCESSING); refundOrderMapper.insert(refund);
        for (Allocation alloc : allocations) {
            SalonRefundPayment row = new SalonRefundPayment(); row.setRefundId(refund.getId()); row.setPayMethod(alloc.payMethod); row.setAmount(alloc.amount); row.setChannelStatus(SalonRefundPayment.CHANNEL_STATUS_PROCESSING);
            if (alloc.payMethod == METHOD_WXPAY || alloc.payMethod == METHOD_ALIPAY) {
                String channel = alloc.payMethod == METHOD_WXPAY ? WxpayChannelService.CHANNEL : AlipayChannelService.CHANNEL;
                SalonPayRecord boundRecord = payRecordMapper.selectOne(Wrappers.<SalonPayRecord>lambdaQuery().eq(SalonPayRecord::getBizType, SalonPayRecord.BIZ_TYPE_ORDER).eq(SalonPayRecord::getBizId, orderId).eq(SalonPayRecord::getChannel, channel).eq(SalonPayRecord::getStatus, SalonPayRecord.STATUS_PAID).last("LIMIT 1"));
                if (boundRecord != null) { row.setChannel(channel); row.setPayRecordId(boundRecord.getId()); row.setOutRefundNo(refund.getRefundNo()); }
                else row.setRemark("线下退款-无系统支付流水");
            }
            refundPaymentMapper.insert(row);
        }
        return refund.getId();
    }

    @Override
    public OrderRefundVO retry(Long refundId) {
        assertNoOuterTransaction();
        SalonRefundOrder refund = requireRefund(refundId);
        storePermissionService.assertStoreAccessible(refund.getStoreId(), "无权限重试该订单退款");
        if (refund.getStatus() == SalonRefundOrder.STATUS_SUCCESS) return getRefundVO(refundId);
        if (refund.getStatus() != SalonRefundOrder.STATUS_PROCESSING) throw new BizException("历史失败退款已释放额度，不能直接重试，请人工核对资金");
        processChannels(refundId, true);
        return getRefundVO(refundId);
    }

    /** 事务外按行调用渠道；成功行永不重试，失败行复用原 outRefundNo。 */
    private void processChannels(Long refundId, boolean failedOnly) {
        SalonRefundOrder refund = refundOrderMapper.selectById(refundId);
        if (refund == null) throw new BizException("退款单不存在");
        if (refund.getStatus() == SalonRefundOrder.STATUS_SUCCESS) return;
        if (refund.getStatus() != SalonRefundOrder.STATUS_PROCESSING) return;
        List<SalonRefundPayment> rows = refundPaymentMapper.selectList(Wrappers.<SalonRefundPayment>lambdaQuery().eq(SalonRefundPayment::getRefundId, refundId).orderByAsc(SalonRefundPayment::getId));
        for (SalonRefundPayment row : rows) {
            if (row.getChannel() == null) continue;
            if (failedOnly ? !SalonRefundPayment.CHANNEL_STATUS_FAILED.equals(row.getChannelStatus()) : !SalonRefundPayment.CHANNEL_STATUS_PROCESSING.equals(row.getChannelStatus())) continue;
            submitPayment(row, refund);
        }
        finalizeIfReady(refundId);
    }

    @Override
    public void retryPayment(Long paymentId) {
        assertNoOuterTransaction();
        SalonRefundPayment row = refundPaymentMapper.selectById(paymentId);
        if (row == null || row.getChannel() == null || SalonRefundPayment.CHANNEL_STATUS_SUCCESS.equals(row.getChannelStatus())) return;
        SalonRefundOrder refund = requireRefund(row.getRefundId());
        if (refund.getStatus() != SalonRefundOrder.STATUS_PROCESSING) return;
        submitPayment(row, refund);
        finalizeIfReady(refund.getId());
    }

    private void submitPayment(SalonRefundPayment row, SalonRefundOrder refund) {
        // 重读成功终态，重复工作进程最多以同一渠道幂等键发起，不生成新退款单号。
        SalonRefundPayment current = refundPaymentMapper.selectById(row.getId());
        if (current == null || SalonRefundPayment.CHANNEL_STATUS_SUCCESS.equals(current.getChannelStatus())) return;
        SalonPayRecord record = row.getPayRecordId() == null ? null : payRecordMapper.selectById(row.getPayRecordId());
        if (record == null) { confirmExecutor.recordPaymentResult(row.getId(), new ChannelRefundResult(ChannelRefundResult.FAILED, null, null), "原支付流水不存在"); return; }
        ChannelRefundResult result;
        try {
            result = invokeChannelRefund(row, record, refund.getTenantId(), refund.getReason());
        } catch (RuntimeException exception) {
            confirmExecutor.recordPaymentResult(row.getId(), new ChannelRefundResult(ChannelRefundResult.PROCESSING, null, null), "渠道结果未知，等待查单或以原单号重试");
            log.warn("渠道退款结果未知，保留原单号待查 refundId={} rowId={}", refund.getId(), row.getId(), exception);
            return;
        }
        confirmExecutor.recordPaymentResult(row.getId(), result, ChannelRefundResult.FAILED.equals(result.status()) ? "渠道确认失败，请以原单号重试" : null);
    }

    private void finalizeIfReady(Long refundId) {
        List<SalonRefundPayment> rows = refundPaymentMapper.selectList(Wrappers.<SalonRefundPayment>lambdaQuery().eq(SalonRefundPayment::getRefundId, refundId));
        List<SalonRefundPayment> external = rows.stream().filter(r -> r.getChannel() != null).toList();
        if (external.stream().anyMatch(r -> !SalonRefundPayment.CHANNEL_STATUS_SUCCESS.equals(r.getChannelStatus()))) return;
        confirmExecutor.confirm(refundId);
    }

    private SalonRefundOrder requireRefund(Long refundId) {
        SalonRefundOrder refund = refundOrderMapper.selectById(refundId);
        if (refund == null) throw new BizException("退款单不存在");
        return refund;
    }

    /** 编排入口不建立贯穿HTTP的事务同步会话，避免旧查询会话跨短事务复用。 */
    private void assertNoOuterTransaction() {
        if (TransactionSynchronizationManager.isActualTransactionActive()
                || TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new BizException("退款编排必须在数据库事务之外调用");
        }
    }

    /** 调用渠道前锁住会员和所有原消费批次，与退卡申请互斥。 */
    private void assertRefundableSources(SalonOrder order) {
        List<Long> batchIds = allocationMapper.selectList(Wrappers.<SalonBalanceAllocation>lambdaQuery()
                        .eq(SalonBalanceAllocation::getMemberId, order.getMemberId()).eq(SalonBalanceAllocation::getOrderId, order.getId())
                        .eq(SalonBalanceAllocation::getDirection, "CONSUME"))
                .stream().map(SalonBalanceAllocation::getBatchId).distinct().toList();
        if (batchIds.isEmpty()) throw new BizException("订单缺少储值批次原分配，不能退款");
        List<SalonMemberBalanceBatch> sourceBatches = batchMapper.selectList(Wrappers.<SalonMemberBalanceBatch>lambdaQuery().in(SalonMemberBalanceBatch::getId, batchIds).last("FOR UPDATE"));
        if (sourceBatches.size() != batchIds.size() || sourceBatches.stream().anyMatch(batch -> "REVERSED".equals(batch.getStatus()))) throw new BizException("原消费批次已退卡或缺失，不能恢复权益退款");
        if (rechargeRefundMapper.selectCount(Wrappers.<SalonRechargeRefund>lambdaQuery().in(SalonRechargeRefund::getBatchId, batchIds)
                .in(SalonRechargeRefund::getStatus, "REQUESTED", "PROCESSING", "FAILED")) > 0) throw new BizException("原消费批次正在退卡，请先完成退卡处理");
    }

    @Override
    public List<OrderRefundVO> listByOrder(Long orderId) {
        SalonOrder order = orderMapper.selectById(orderId);
        Assert.notNull(order, "订单不存在");
        storePermissionService.assertStoreAccessible(order.getStoreId(), "无权限查看该订单退款");
        List<SalonRefundOrder> refunds = refundOrderMapper.selectList(
                Wrappers.<SalonRefundOrder>lambdaQuery()
                        .eq(SalonRefundOrder::getOrderId, orderId)
                        .orderByDesc(SalonRefundOrder::getCreateTime));
        if (refunds.isEmpty()) {
            return List.of();
        }
        List<Long> refundIds = refunds.stream().map(SalonRefundOrder::getId).toList();
        Map<Long, List<SalonRefundPayment>> rowsByRefund = refundPaymentMapper.selectList(
                        Wrappers.<SalonRefundPayment>lambdaQuery().in(SalonRefundPayment::getRefundId, refundIds))
                .stream().collect(Collectors.groupingBy(SalonRefundPayment::getRefundId));
        return refunds.stream()
                .map(r -> toVO(r, rowsByRefund.getOrDefault(r.getId(), List.of())))
                .toList();
    }

    /** 只做事务外 HTTP；异常由编排保留原单号与处理中状态。 */
    private ChannelRefundResult invokeChannelRefund(SalonRefundPayment row, SalonPayRecord record,
                                                    Long tenantId, String reason) {
        PayChannel payChannel = payChannels.stream()
                .filter(c -> c.channel().equals(row.getChannel()))
                .findFirst()
                .orElseThrow(() -> new BizException("支付渠道未接入：" + row.getChannel()));
        SalonTenantPayConfig cfg = tenantPayConfigService.requireActiveConfig(row.getChannel());
        String notifyUrl = AlipayChannelService.CHANNEL.equals(row.getChannel()) ? null
                : payProperties.buildNotifyUrl("wxpay-refund", tenantId);
        try {
            ChannelRefundResult result = payChannel.refund(new RefundCommand(
                    record.getOutTradeNo(), row.getOutRefundNo(), row.getAmount(),
                    record.getAmount(), reason, notifyUrl), cfg);
            return result;
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.error("渠道退款调用异常 refundNo={} channel={}", row.getOutRefundNo(), row.getChannel(), e);
            throw new BizException("渠道退款失败：" + e.getMessage());
        }
    }

    /**
     * 按原支付方式累计比例分摊，处理中与成功退款均占用原额度。
     * 手动结算的同方式多行按容量聚合，不逐行绑定。
     */
    private List<Allocation> allocate(Long orderId, BigDecimal refundAmount) {
        // 原支付行按方式聚合（7 积分抵扣不参与资金分摊）
        Map<Integer, BigDecimal> paidByMethod = orderPaymentMapper.selectList(
                        Wrappers.<SalonOrderPayment>lambdaQuery().eq(SalonOrderPayment::getOrderId, orderId))
                .stream()
                .filter(p -> p.getPayMethod() != null && p.getPayMethod() != SalonOrderPayment.METHOD_POINT)
                .collect(Collectors.groupingBy(SalonOrderPayment::getPayMethod,
                        Collectors.reducing(BigDecimal.ZERO, SalonOrderPayment::getAmount, BigDecimal::add)));
        if (paidByMethod.isEmpty()) {
            return List.of();
        }
        // 已退占用按方式聚合
        List<Long> refundIds = refundOrderMapper.selectList(Wrappers.<SalonRefundOrder>lambdaQuery()
                        .select(SalonRefundOrder::getId)
                        .eq(SalonRefundOrder::getOrderId, orderId)
                        .in(SalonRefundOrder::getStatus, SalonRefundOrder.STATUS_PROCESSING, SalonRefundOrder.STATUS_SUCCESS))
                .stream().map(SalonRefundOrder::getId).toList();
        Map<Integer, BigDecimal> refundedByMethod = refundIds.isEmpty() ? Map.of()
                : refundPaymentMapper.selectList(Wrappers.<SalonRefundPayment>lambdaQuery()
                                .in(SalonRefundPayment::getRefundId, refundIds))
                        .stream()
                        .collect(Collectors.groupingBy(SalonRefundPayment::getPayMethod,
                                Collectors.reducing(BigDecimal.ZERO, SalonRefundPayment::getAmount, BigDecimal::add)));
        List<Integer> methods = paidByMethod.keySet().stream().sorted().toList();
        BigDecimal already = refundedByMethod.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal cumulative = already.add(refundAmount);
        BigDecimal paid = paidByMethod.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        if (cumulative.compareTo(paid) > 0) throw new BizException("退款金额超过原支付额度");
        List<BigDecimal> increments = MoneyAllocation.incremental(refundAmount,
                methods.stream().map(paidByMethod::get).toList(),
                methods.stream().map(m -> refundedByMethod.getOrDefault(m, BigDecimal.ZERO)).toList());
        List<Allocation> result = new ArrayList<>();
        for (int i = 0; i < methods.size(); i++) {
            int method = methods.get(i);
            BigDecimal take = increments.get(i);
            if (take.signum() > 0) result.add(new Allocation(method, take));
            else if (take.signum() < 0) throw new BizException("原支付比例分配发生逆向差额，请先处理历史退款");
        }
        return result;
    }

    /** 订单已占用退款额度（处理中+成功退款单汇总，防并发/处理中超退） */
    private BigDecimal sumOccupied(Long orderId) {
        return refundOrderMapper.selectList(Wrappers.<SalonRefundOrder>lambdaQuery()
                        .select(SalonRefundOrder::getRefundAmount)
                        .eq(SalonRefundOrder::getOrderId, orderId)
                        .in(SalonRefundOrder::getStatus, SalonRefundOrder.STATUS_PROCESSING, SalonRefundOrder.STATUS_SUCCESS))
                .stream()
                .map(SalonRefundOrder::getRefundAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Override
    public OrderRefundVO preview(Long orderId, BigDecimal amount) {
        SalonOrder order = orderMapper.selectById(orderId);
        Assert.notNull(order, "订单不存在");
        storePermissionService.assertStoreAccessible(order.getStoreId(), "无权限退款该订单");
        if (orderPaymentMapper.selectCount(Wrappers.<SalonOrderPayment>lambdaQuery()
                .eq(SalonOrderPayment::getOrderId, orderId).eq(SalonOrderPayment::getPayMethod, SalonOrderPayment.METHOD_DOUYIN)) > 0)
            throw new BizException("请在抖音核销台账撤销，禁止线下退款");
        Assert.isTrue(order.getStatus() == SalonOrder.STATUS_PAID || order.getStatus() == SalonOrder.STATUS_PART_REFUNDED, "仅已支付订单可退款");
        BigDecimal available = order.getReceivedAmount().subtract(sumOccupied(orderId));
        Assert.isTrue(amount.signum() >= 0 && amount.compareTo(available) <= 0, "退款金额超出可退范围");
        SalonRefundOrder refund = new SalonRefundOrder();
        refund.setOrderId(orderId); refund.setRefundAmount(amount);
        refundPointService.preview(order, refund);
        return toVO(refund, List.of());
    }

    private OrderRefundVO getRefundVO(Long refundId) {
        SalonRefundOrder refund = refundOrderMapper.selectById(refundId);
        List<SalonRefundPayment> rows = refundPaymentMapper.selectList(
                Wrappers.<SalonRefundPayment>lambdaQuery().eq(SalonRefundPayment::getRefundId, refundId));
        return toVO(refund, rows);
    }

    private OrderRefundVO toVO(SalonRefundOrder refund, List<SalonRefundPayment> rows) {
        OrderRefundVO vo = refundConverter.entity2Vo(refund);
        vo.setPayments(rows.stream()
                .sorted(Comparator.comparing(SalonRefundPayment::getId))
                .map(refundConverter::payment2Vo).toList());
        return vo;
    }

    /** 分摊结果（方式 + 金额） */
    private record Allocation(int payMethod, BigDecimal amount) {
    }
}
