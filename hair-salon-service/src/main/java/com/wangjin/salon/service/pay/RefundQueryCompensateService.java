package com.wangjin.salon.service.pay;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.wangjin.salon.service.mapper.SalonRefundPaymentMapper;
import com.wangjin.salon.service.mapper.SalonTenantPayConfigMapper;
import com.wangjin.salon.service.mapper.SalonRefundOrderMapper;
import com.wangjin.salon.service.model.entity.SalonRefundPayment;
import com.wangjin.salon.service.model.entity.SalonTenantPayConfig;
import com.wangjin.salon.service.model.entity.SalonRefundOrder;
import com.wangjin.salon.service.service.OrderRefundService;
import com.wangjin.salon.system.model.entity.SysTenant;
import com.wangjin.salon.system.service.SysTenantService;
import com.wangjin.salon.system.util.TenantContextRunner;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

/**
 * 退款查单兜底（P6，防微信退款回调丢失卡死退款单；渠道无关编排）。
 * <p>
 * 定时逐渠道扫本租户 processing 退款分摊行（渠道行）主动查退款状态：成功走与回调同一确认链路（幂等），
 * 明确失败保留原退款单占额并重试失败行；未知结果查原单，渠道明确不存在时用原幂等号重发。
 * 同步渠道 HTTP 超时也可能产生 processing，使用原渠道请求号重放。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RefundQueryCompensateService {

    /** 发起后等待回调的静默期（分钟）：期内不查单，优先等实时回调 */
    private static final int QUERY_AFTER_MINUTES = 2;
    /** 单租户单渠道单轮最大处理条数（防积压拖慢调度） */
    private static final int BATCH_LIMIT = 100;

    private final SalonTenantPayConfigMapper payConfigMapper;
    private final SalonRefundPaymentMapper refundPaymentMapper;
    private final List<PayChannel> payChannels;
    private final OrderRefundConfirmExecutor confirmExecutor;
    private final SysTenantService sysTenantService;
    private final OrderRefundService orderRefundService;
    private final SalonRefundOrderMapper refundOrderMapper;

    /**
     * 跨租户编排（定时任务入口）：逐启用租户切换上下文执行 {@link #compensateTenant()}。
     *
     * @return 全租户本轮生效退款笔数
     */
    public int compensateAll() {
        List<Long> tenantIds = sysTenantService.lambdaQuery()
                .select(SysTenant::getId)
                .eq(SysTenant::getStatus, 1)
                .list()
                .stream().map(SysTenant::getId).toList();
        int total = 0;
        for (Long tenantId : tenantIds) {
            try {
                total += TenantContextRunner.run(tenantId, this::compensateTenant);
            } catch (Exception e) {
                log.warn("退款查单兜底租户处理异常 tenantId={}", tenantId, e);
            }
        }
        return total;
    }

    /**
     * 本租户退款查单补偿（须在租户上下文内）：逐渠道扫 processing 渠道退款行查状态。
     *
     * @return 本轮生效退款笔数
     */
    public int compensateTenant() {
        int confirmed = 0;
        for (PayChannel channel : payChannels) {
            try {
                confirmed += compensateChannel(channel);
            } catch (Exception e) {
                log.warn("退款查单兜底渠道处理异常 channel={}", channel.channel(), e);
            }
        }
        // 全部渠道成功后本地事务若曾失败，下轮仍须重放本地确认；纯线下落单后中断亦可补偿。
        for (SalonRefundOrder refund : refundOrderMapper.selectList(Wrappers.<SalonRefundOrder>lambdaQuery()
                .eq(SalonRefundOrder::getStatus, SalonRefundOrder.STATUS_PROCESSING)
                .orderByAsc(SalonRefundOrder::getCreateTime).last("LIMIT " + BATCH_LIMIT))) {
            try { if (confirmExecutor.confirm(refund.getId())) confirmed++; }
            catch (RuntimeException exception) { log.warn("退款本地确认待补偿 refundId={}", refund.getId(), exception); }
        }
        return confirmed;
    }

    /** 单渠道补偿：租户启用该渠道且有 processing 渠道退款行才逐笔查状态 */
    private int compensateChannel(PayChannel channel) {
        SalonTenantPayConfig cfg = payConfigMapper.selectOne(Wrappers.<SalonTenantPayConfig>lambdaQuery()
                .eq(SalonTenantPayConfig::getChannel, channel.channel())
                .eq(SalonTenantPayConfig::getEnabled, 1)
                .eq(SalonTenantPayConfig::getStatus, "active")
                .last("LIMIT 1"));
        if (cfg == null) {
            return 0;
        }
        List<SalonRefundPayment> pendings = refundPaymentMapper.selectList(
                Wrappers.<SalonRefundPayment>lambdaQuery()
                        .eq(SalonRefundPayment::getChannel, channel.channel())
                        .in(SalonRefundPayment::getChannelStatus, SalonRefundPayment.CHANNEL_STATUS_PROCESSING, SalonRefundPayment.CHANNEL_STATUS_FAILED)
                        .and(w -> w.isNull(SalonRefundPayment::getUpdateTime).or()
                                .lt(SalonRefundPayment::getUpdateTime, LocalDateTime.now().minusMinutes(QUERY_AFTER_MINUTES)))
                        .orderByAsc(SalonRefundPayment::getUpdateTime)
                        .last("LIMIT " + BATCH_LIMIT));
        int confirmed = 0;
        for (SalonRefundPayment row : pendings) {
            try {
                SalonRefundOrder refund = refundOrderMapper.selectById(row.getRefundId());
                if (refund == null || refund.getStatus() != SalonRefundOrder.STATUS_PROCESSING) continue;
                if (SalonRefundPayment.CHANNEL_STATUS_FAILED.equals(row.getChannelStatus())) {
                    orderRefundService.retryPayment(row.getId());
                    continue;
                }
                ChannelRefundResult result = channel.queryRefundStatus(row.getOutRefundNo(), cfg);
                confirmExecutor.recordPaymentResult(row.getId(), result,
                        ChannelRefundResult.FAILED.equals(result.status()) ? "渠道查单确认失败，将按原单号重试" : null);
                if (confirmExecutor.confirm(row.getRefundId())) confirmed++;
            } catch (UnsupportedOperationException e) {
                // 同步渠道超时后使用相同 out_request_no 重放，渠道幂等返回已退款结果。
                retryOriginal(row);
            } catch (Exception e) {
                if (WxpayChannelService.CHANNEL.equals(channel.channel()) && isRefundNotFound(e)) retryOriginal(row);
                else log.warn("退款查单失败，下轮重试 channel={} outRefundNo={}", channel.channel(), row.getOutRefundNo(), e);
            }
        }
        return confirmed;
    }

    private void retryOriginal(SalonRefundPayment row) {
        try { orderRefundService.retryPayment(row.getId()); }
        catch (RuntimeException exception) { log.warn("退款原单重试待下轮 outRefundNo={}", row.getOutRefundNo(), exception); }
    }

    private boolean isRefundNotFound(Throwable exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            String message = cause.getMessage() == null ? "" : cause.getMessage().toUpperCase(Locale.ROOT);
            if (message.contains("NOT_FOUND") || message.contains("RESOURCE_NOT_EXISTS")
                    || message.contains("ORDER_NOT_EXIST") || message.contains("退款单不存在") || message.contains("退款订单不存在")) return true;
        }
        return false;
    }
}
