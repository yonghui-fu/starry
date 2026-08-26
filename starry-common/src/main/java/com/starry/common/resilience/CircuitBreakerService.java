package com.starry.common.resilience;

import com.starry.common.exception.BizException;
import com.starry.common.exception.ErrorCode;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * 熔断器服务，按 providerName 获取或创建独立熔断器实例，并提供带重试逻辑的调用能力。
 * <p>
 * 重试策略：
 * <ul>
 *   <li>网络超时：最多重试 2 次，间隔 1s</li>
 *   <li>限流：退避重试 2s、4s</li>
 *   <li>认证失败：不重试，直接抛异常</li>
 * </ul>
 */
@Slf4j
@Service
public class CircuitBreakerService {

    @Autowired
    CircuitBreakerRegistry circuitBreakerRegistry;
    private final ConcurrentHashMap<String, CircuitBreaker> circuitBreakers = new ConcurrentHashMap<>();

    private static final int MAX_TIMEOUT_RETRIES = 2;
    private static final int MAX_RATE_LIMIT_RETRIES = 2;
    private static final long TIMEOUT_RETRY_INTERVAL_MS = 1000;
    private static final long[] RATE_LIMIT_RETRY_INTERVALS_MS = {2000, 4000};

    /**
     * 获取或创建指定 provider 的熔断器实例。
     */
    public CircuitBreaker getOrCreate(String providerName) {
        return circuitBreakers.computeIfAbsent(providerName, name -> {
            log.info("为 provider [{}] 创建新的熔断器实例", name);
            return circuitBreakerRegistry.circuitBreaker(name);
        });
    }

    /**
     * 带熔断和重试的调用。
     */
    public <T> T execute(String providerName, Supplier<T> call) {
        CircuitBreaker circuitBreaker = getOrCreate(providerName);
        return executeWithRetry(call, circuitBreaker);
    }

    /**
     * 带熔断和重试的无返回调用。
     */
    public void executeVoid(String providerName, Runnable runnable) {
        execute(providerName, () -> {
            runnable.run();
            return null;
        });
    }

    private <T> T executeWithRetry(Supplier<T> call, CircuitBreaker circuitBreaker) {
        BizException lastException = null;
        AtomicInteger attemptCount = new AtomicInteger(0);

        while (true) {
            try {
                return circuitBreaker.executeSupplier(call);
            } catch (BizException e) {
                lastException = e;

                if (e.getCode() == ErrorCode.LLM_AUTH_FAILED.getCode()) {
                    log.warn("LLM 认证失败，不重试: {}", e.getMessage());
                    throw e;
                }

                if (e.getCode() == ErrorCode.LLM_TIMEOUT.getCode()) {
                    int attempts = attemptCount.incrementAndGet();
                    if (attempts > MAX_TIMEOUT_RETRIES) {
                        log.warn("LLM 超时重试次数用尽: attempts={}", attempts);
                        throw e;
                    }
                    log.warn("LLM 超时，准备第 {} 次重试: {}", attempts, e.getMessage());
                    sleep(TIMEOUT_RETRY_INTERVAL_MS);
                    continue;
                }

                if (e.getCode() == ErrorCode.LLM_RATE_LIMITED.getCode()) {
                    int attempts = attemptCount.incrementAndGet();
                    if (attempts > MAX_RATE_LIMIT_RETRIES) {
                        log.warn("LLM 限流失败重试次数用尽: attempts={}", attempts);
                        throw e;
                    }
                    long interval = RATE_LIMIT_RETRY_INTERVALS_MS[attempts - 1];
                    log.warn("LLM 限流，准备第 {} 次退避重试，间隔 {}ms: {}", attempts, interval, e.getMessage());
                    sleep(interval);
                    continue;
                }

                throw e;
            }
        }
    }

    private void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new BizException(ErrorCode.LLM_SYSTEM_ERROR, "重试等待被中断");
        }
    }
}
