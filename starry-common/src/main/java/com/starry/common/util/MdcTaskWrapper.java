package com.starry.common.util;

import org.slf4j.MDC;

import java.util.Map;

/**
 * 将主线程 MDC 上下文传播到子线程。
 * 用法：executor.execute(MdcTaskWrapper.wrap(() -> doWork()));
 */
public class MdcTaskWrapper implements Runnable {

    private final Runnable delegate;

    private MdcTaskWrapper(Runnable delegate) {
        this.delegate = delegate;
    }

    @Override
    public void run() {
        Map<String, String> context = MDC.getCopyOfContextMap();
        try {
            delegate.run();
        } finally {
            MDC.setContextMap(context);
        }
    }

    public static Runnable wrap(Runnable runnable) {
        return new MdcTaskWrapper(runnable);
    }
}
