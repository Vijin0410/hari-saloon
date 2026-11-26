package com.wangjin.salon.service.scheduling;

import com.wangjin.salon.service.pay.PayQueryCompensateService;
import com.wangjin.salon.service.pay.RefundQueryCompensateService;
import com.wangjin.salon.service.pay.PayInboxCompensateService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 支付查单兜底定时任务（防回调丢失卡死待支付单/处理中退款单；微信/支付宝等渠道统一覆盖）。
 * <p>
 * 逐启用租户扫各渠道 pending 支付流水主动查渠道：支付成功走与回调同一确认链路（幂等占坑），
 * 渠道明确关闭/超时未支付的流水置 failed，已有成功通知和查单未知结果继续补偿；
 * 另扫渠道退款分摊行，成功走退款确认链路，失败保留占额并按原幂等号重试。
 * 多实例重复执行由条件更新、行锁和渠道幂等号保护。
 * <p>
 * 开关：wj.salon.pay.query-enabled（默认启用）；cron：wj.salon.pay.query-cron（默认每 2 分钟）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "wj.salon.pay", name = "query-enabled", havingValue = "true", matchIfMissing = true)
public class PayQueryCompensateJob {

    private final PayQueryCompensateService compensateService;
    private final RefundQueryCompensateService refundCompensateService;
    private final PayInboxCompensateService inboxCompensateService;

    @Scheduled(cron = "${wj.salon.pay.query-cron:0 */2 * * * ?}")
    public void compensate() {
        inboxCompensateService.compensateAll();
        int count = compensateService.compensateAll();
        if (count > 0) {
            log.info("支付查单兜底完成，本轮确认支付笔数={}", count);
        }
        int refundCount = refundCompensateService.compensateAll();
        if (refundCount > 0) {
            log.info("退款查单兜底完成，本轮生效退款笔数={}", refundCount);
        }
    }
}
