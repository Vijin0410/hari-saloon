package com.wangjin.salon.config;

import com.wangjin.salon.system.cache.SystemCacheService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * 启动时刷新系统缓存；账户及密码仅由初始化脚本或用户管理服务写入。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DevDataInitializer implements ApplicationRunner {

    private final SystemCacheService systemCacheService;

    @Override
    public void run(ApplicationArguments args) {
        try {
            systemCacheService.refreshAll();
        } catch (Exception e) {
            log.warn("系统缓存初始化失败（可稍后手动刷新）: {}", e.getMessage());
        }
    }
}
