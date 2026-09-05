package com.starry.provider.util;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * authConfig 打码工具。
 *
 * <p>对外响应（分页/详情/创建/更新）时调用，对 authConfig Map 中
 * 字段名包含敏感关键词（apikey/token/secret/password 等）的值做打码：
 * <ul>
 *   <li>null / 空字符串 → 原样返回</li>
 *   <li>长度 &lt;= 8 → {@code ***}</li>
 *   <li>其余 → {@code 前 6 + *** + 后 4}（保留头部用于辨认 Key 类型，后 4 位用于身份校验）</li>
 * </ul>
 *
 * <p>不修改入参；返回新 Map，原 authConfig 不变。
 */
public final class AuthConfigMasker {

    private AuthConfigMasker() {}

    /** 字段名（忽略大小写）包含以下任一关键词即视为敏感字段 */
    private static final Set<String> SENSITIVE_KEYWORDS = Set.of(
            "apikey", "token", "password", "secret", "accesskey", "secretkey"
    );

    /**
     * 复制并打码 authConfig；入参为 null/空时直接返回原引用。
     */
    public static Map<String, Object> mask(Map<String, Object> authConfig) {
        if (authConfig == null || authConfig.isEmpty()) {
            return authConfig;
        }
        Map<String, Object> masked = new LinkedHashMap<>(authConfig.size());
        for (Map.Entry<String, Object> entry : authConfig.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            if (isSensitive(key) && value instanceof String s) {
                masked.put(key, maskValue(s));
            } else {
                masked.put(key, value);
            }
        }
        return masked;
    }

    private static boolean isSensitive(String key) {
        if (key == null) {
            return false;
        }
        String lower = key.toLowerCase();
        for (String kw : SENSITIVE_KEYWORDS) {
            if (lower.contains(kw)) {
                return true;
            }
        }
        return false;
    }

    private static String maskValue(String value) {
        if (value.isEmpty()) {
            return value;
        }
        if (value.length() <= 8) {
            return "***";
        }
        return value.substring(0, 6) + "***" + value.substring(value.length() - 4);
    }
}