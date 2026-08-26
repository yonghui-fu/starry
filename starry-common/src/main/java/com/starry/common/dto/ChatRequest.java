package com.starry.common.dto;

import java.util.List;

/**
 * LLM Chat 请求。
 *
 * @param modelId        模型 ID（非 providerId，chat 时由 Agent 配置决定用哪个模型）
 * @param messages       消息列表，每条含 role 和 content，role 仅支持 system/user/assistant
 * @param temperature    采样温度，0~2 之间，null 表示用模型默认
 * @param maxTokens      最大生成 token 数，null 表示不限制（由模型 context 决定）
 */
public record ChatRequest(
        String modelId,
        List<Message> messages,
        Double temperature,
        Integer maxTokens
) {

    public record Message(String role, String content) {
        public Message {
            if (role == null || role.isBlank()) {
                throw new IllegalArgumentException("message role cannot be null or blank");
            }
            if (content == null) {
                throw new IllegalArgumentException("message content cannot be null");
            }
        }
    }

    public ChatRequest {
        if (modelId == null || modelId.isBlank()) {
            throw new IllegalArgumentException("modelId cannot be null or blank");
        }
    }
}
