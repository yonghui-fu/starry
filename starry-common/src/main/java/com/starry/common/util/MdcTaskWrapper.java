package com.starry.common.util;

import org.slf4j.MDC;

import java.util.Map;

/**
 * 将主线程 MDC 上下文传播到子线程。
 * 用法：executor.execute(MdcTaskWrapper.wrap(() -> doWork()));
 */
public class MdcTaskWrapper implements Runnable {

    private final Runnable delegate;
    /** 提交线程（业务线程）的 MDC 上下文，在 wrap() 时捕获 */
    private final Map<String, String> context;

    private MdcTaskWrapper(Runnable delegate) {
        this.delegate = delegate;
        this.context = MDC.getCopyOfContextMap();
    }

    @Override
    public void run() {
        if (context == null) {
            delegate.run();
            return;
        }
        Map<String, String> previous = MDC.getCopyOfContextMap();
        MDC.setContextMap(context);
        try {
            delegate.run();
        } finally {
            // 恢复 worker 线程原有 MDC（通常为空），避免污染线程池中其他任务
            if (previous == null) {
                MDC.clear();
            } else {
                MDC.setContextMap(previous);
            }
        }
    }

    public static Runnable wrap(Runnable runnable) {
        return new MdcTaskWrapper(runnable);
    }
}
