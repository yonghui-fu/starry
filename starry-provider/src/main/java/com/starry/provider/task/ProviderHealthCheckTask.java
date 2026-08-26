package com.starry.provider.task;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.starry.provider.entity.Provider;
import com.starry.provider.entity.ProviderHealth;
import com.starry.provider.mapper.ProviderHealthMapper;
import com.starry.provider.mapper.ProviderMapper;
import com.starry.provider.service.ProviderService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 供应商健康检查定时任务
 */
@Slf4j
@Component
public class ProviderHealthCheckTask {

    private static final int FAIL_THRESHOLD = 3;
    private static final String STATUS_UP = "UP";
    private static final String STATUS_DOWN = "DOWN";

    @Autowired
    ProviderMapper providerMapper;
    @Autowired
    ProviderHealthMapper providerHealthMapper;

    @Autowired
    ProviderService providerService;

    /**
     * 每分钟执行一次，遍历所有 enabled 的 provider 进行健康检查
     */
    @Scheduled(fixedRate = 60000)
    public void checkProviderHealth() {
        // 查询所有启用的 provider
        List<Provider> providers = providerMapper.selectList(
                new LambdaQueryWrapper<Provider>()
                        .eq(Provider::getEnabled, 1)
                        .eq(Provider::getDeleted, 0)
        );

        if (providers.isEmpty()) {
            return;
        }

        // 异步执行每个 provider 的健康检查
        for (Provider provider : providers) {
            checkProviderAsync(provider);
        }
    }

    private void checkProviderAsync(Provider provider) {
        doCheckProvider(provider);
    }

    @org.springframework.scheduling.annotation.Async("asyncExecutor")
    public void doCheckProvider(Provider provider) {
        try {
            // 调用 testConnection(Long) 会自动同步模型列表
            var result = providerService.testConnection(provider.getId());

            if (result.getCode() == 200 && result.getData() != null && result.getData().success()) {
                updateHealthUp(provider.getId(), result.getData().latencyMs());
            } else {
                updateHealthDown(provider.getId(), result.getMessage());
            }
        } catch (Exception e) {
            log.error("[HealthCheck] Unexpected error for provider {}: {}",
                    provider.getName(), e.getMessage());
            updateHealthDown(provider.getId(), e.getMessage());
        }
    }

    private void updateHealthUp(Long providerId, long latencyMs) {
        ProviderHealth health = getOrCreateHealth(providerId);

        health.setStatus(STATUS_UP);
        health.setLatencyMs((int) latencyMs);
        health.setLastSuccessAt(LocalDateTime.now());
        health.setLastCheckAt(LocalDateTime.now());
        health.setFailCount(0);
        health.setErrorMessage(null);

        providerHealthMapper.updateById(health);
        log.info("[HealthCheck] Provider {} is UP, latency={}ms", providerId, latencyMs);
    }

    private void updateHealthDown(Long providerId, String errorMessage) {
        ProviderHealth health = getOrCreateHealth(providerId);

        int failCount = health.getFailCount() + 1;
        health.setFailCount(failCount);
        health.setLastCheckAt(LocalDateTime.now());
        health.setErrorMessage(errorMessage);

        if (failCount >= FAIL_THRESHOLD) {
            health.setStatus(STATUS_DOWN);
            log.warn("[HealthCheck] Provider {} is DOWN after {} failures: {}",
                    providerId, failCount, errorMessage);
        } else {
            log.warn("[HealthCheck] Provider {} failed ({}/{}): {}",
                    providerId, failCount, FAIL_THRESHOLD, errorMessage);
        }

        providerHealthMapper.updateById(health);
    }

    private ProviderHealth getOrCreateHealth(Long providerId) {
        ProviderHealth health = providerHealthMapper.selectOne(
                new LambdaQueryWrapper<ProviderHealth>()
                        .eq(ProviderHealth::getProviderId, providerId)
        );

        if (health == null) {
            health = new ProviderHealth();
            health.setProviderId(providerId);
            health.setFailCount(0);
            providerHealthMapper.insert(health);
        }

        return health;
    }
}
