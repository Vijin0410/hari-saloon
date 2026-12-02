package com.wangjin.salon.service.scheduling;

import com.wangjin.salon.service.service.OrderPendingExpireService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 每30分钟归档到期散客挂单；查询和写入即时拦截，不依赖任务运行时点。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderPendingExpireJob {

    private final OrderPendingExpireService pendingExpireService;

    @Scheduled(cron = "${wj.salon.order-pending-expire-cron:0 */30 * * * ?}")
    public void expireOrders() {
        int count = pendingExpireService.expireDueOrders();
        if (count > 0) log.info("散客挂单过期清理完成，订单数={}", count);
    }
}
