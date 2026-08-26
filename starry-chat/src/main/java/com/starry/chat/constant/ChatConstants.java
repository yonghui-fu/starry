package com.starry.chat.constant;

/**
 * Chat 模块常量。
 */
public final class ChatConstants {

    private ChatConstants() {}

    /** 会话状态 */
    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_ARCHIVED = "ARCHIVED";

    /** 消息角色 */
    public static final String ROLE_USER = "user";
    public static final String ROLE_ASSISTANT = "assistant";
    public static final String ROLE_SYSTEM = "system";

    /** Redis 上下文缓存 key 前缀 */
    public static final String CONTEXT_KEY_PREFIX = "chat:context:";

    /** Redis 上下文缓存 TTL（小时） */
    public static final long TTL_HOURS = 2;
}
