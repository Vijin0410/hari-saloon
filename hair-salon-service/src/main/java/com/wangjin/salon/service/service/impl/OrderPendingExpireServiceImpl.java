package com.wangjin.salon.service.service.impl;

import com.wangjin.salon.service.mapper.SalonOrderMapper;
import com.wangjin.salon.service.model.entity.SalonOrder;
import com.wangjin.salon.service.service.OrderPendingExpireService;
import com.wangjin.salon.system.model.entity.SysTenant;
import com.wangjin.salon.system.service.SysTenantService;
import com.wangjin.salon.system.util.TenantContextRunner;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;

/** 散客挂单到期取消归档；不删除支付事实，未决扫码流水交给既有查单补偿。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderPendingExpireServiceImpl implements OrderPendingExpireService {

    private final SalonOrderMapper orderMapper;
    private final SysTenantService sysTenantService;
    private final PlatformTransactionManager transactionManager;

    @Override
    public int expireDueOrders() {
        LocalDateTime cutoff = LocalDateTime.now().minusHours(SalonOrder.GUEST_PENDING_HOURS);
        List<Long> tenants = sysTenantService.lambdaQuery().select(SysTenant::getId)
                .eq(SysTenant::getStatus, 1).list().stream().map(SysTenant::getId).toList();
        TransactionTemplate transactions = new TransactionTemplate(transactionManager);
        int total = 0;
        for (Long tenantId : tenants) {
            try {
                total += TenantContextRunner.run(tenantId, () -> {
                    long afterId = 0;
                    int count = 0;
                    while (true) {
                        long cursor = afterId;
                        ExpiredBatch batch = transactions.execute(status -> {
                            List<Long> ids = orderMapper.lockExpiredGuestPending(cutoff, cursor).stream()
                                    .map(SalonOrder::getId).sorted().toList();
                            if (ids.isEmpty()) return new ExpiredBatch(cursor, 0, 0);
                            int changed = orderMapper.expireGuestPending(ids, cutoff);
                            return new ExpiredBatch(ids.get(ids.size() - 1), changed, ids.size());
                        });
                        if (batch == null || batch.size() == 0) break;
                        afterId = batch.cursor();
                        count += batch.changed();
                    }
                    return count;
                });
            } catch (Exception error) {
                log.warn("散客挂单过期清理失败 tenantId={}", tenantId, error);
            }
        }
        return total;
    }

    private record ExpiredBatch(long cursor, int changed, int size) { }
}
