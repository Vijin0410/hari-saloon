package com.wangjin.salon.service.pay;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.wangjin.salon.service.mapper.SalonPayTaskMapper;
import com.wangjin.salon.service.model.entity.SalonPayTask;
import com.wangjin.salon.system.model.entity.SysTenant;
import com.wangjin.salon.system.service.SysTenantService;
import com.wangjin.salon.system.util.TenantContextRunner;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
/** 已持久化支付确认任务的跨租户退避重试。 */
@Slf4j @Service @RequiredArgsConstructor
public class PayInboxCompensateService {
    private final SalonPayTaskMapper taskMapper;
    private final PayInboxExecutor executor;
    private final PayInboxService inboxService;
    private final SysTenantService tenantService;
    public int compensateAll() {
        int total = 0;
        for (Long tenantId : tenantService.lambdaQuery().select(SysTenant::getId).eq(SysTenant::getStatus, 1).list().stream().map(SysTenant::getId).toList()) {
            try { total += TenantContextRunner.run(tenantId, () -> {
                int count = 0;
                var tasks = taskMapper.selectList(Wrappers.<SalonPayTask>lambdaQuery().eq(SalonPayTask::getTenantId, tenantId)
                        .eq(SalonPayTask::getStatus, "PENDING").le(SalonPayTask::getNextRetryTime, LocalDateTime.now())
                        .orderByAsc(SalonPayTask::getId).last("LIMIT 100"));
                for (SalonPayTask task : tasks) {
                    try { if (executor.execute(task.getId())) count++; }
                    catch (Exception e) { inboxService.failed(task.getId()); log.warn("支付持久化任务重试失败 taskId={}", task.getId()); }
                }
                return count;
            }); } catch (Exception e) { log.warn("支付持久化任务租户处理失败 tenantId={}", tenantId); }
        }
        return total;
    }
}
