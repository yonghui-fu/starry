package com.starry.common.http;

/**
 * 客户端已断开连接。
 * 当 emitter.send() 失败时由上层抛出，沿调用栈向上穿透，停止 LLM 读流循环。
 */
public class ClientDisconnectedException extends RuntimeException {

    public ClientDisconnectedException(String message) {
        super(message);
    }

    public ClientDisconnectedException(String message, Throwable cause) {
        super(message, cause);
    }
}
