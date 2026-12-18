package com.wangjin.salon.service.scheduling;

import com.wangjin.salon.service.service.DouyinVoucherService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name="wj.salon.douyin.sync-enabled",havingValue="true")
public class DouyinLedgerJob {
    private final DouyinVoucherService service;

    @Scheduled(cron="${wj.salon.douyin.sync-cron:0 */10 2-6 * * *}",zone="Asia/Shanghai")
    public void pull() {
        service.syncConfigured();
    }
}
