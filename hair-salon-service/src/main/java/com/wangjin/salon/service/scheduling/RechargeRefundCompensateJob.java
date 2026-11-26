package com.wangjin.salon.service.scheduling;

import com.wangjin.salon.service.service.RechargeRefundService;
import com.wangjin.salon.system.model.entity.SysTenant;
import com.wangjin.salon.system.service.SysTenantService;
import com.wangjin.salon.system.util.TenantContextRunner;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 逐启用租户补偿充值退款，使用内部查单链路，无需登录身份。 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "wj.salon.pay", name = "query-enabled", havingValue = "true", matchIfMissing = true)
public class RechargeRefundCompensateJob {
    private final RechargeRefundService rechargeRefundService;
    private final SysTenantService tenantService;

    @Scheduled(cron = "${wj.salon.pay.query-cron:0 */2 * * * ?}")
    public void compensate() {
        for (Long tenantId : tenantService.lambdaQuery().select(SysTenant::getId)
                .eq(SysTenant::getStatus, 1).list().stream().map(SysTenant::getId).toList()) {
            try {
                TenantContextRunner.run(tenantId, rechargeRefundService::compensateTenant);
            } catch (RuntimeException exception) {
                log.warn("充值退款补偿失败，保留原单下轮查单 tenantId={}", tenantId, exception);
            }
        }
    }
}
