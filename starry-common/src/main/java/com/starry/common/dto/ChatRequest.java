package com.starry.common.dto;

import java.util.List;
import java.util.Map;

/**
 * LLM Chat 请求。
 *
 * @param modelId        模型 ID（非 providerId，chat 时由 Agent 配置决定用哪个模型）
 * @param messages       消息列表，每条含 role 和 content，role 仅支持 system/user/assistant/tool
 * @param temperature    采样温度，0~2 之间，null 表示用模型默认
 * @param maxTokens      最大生成 token 数，null 表示不限制（由模型 context 决定）
 * @param tools          工具定义列表，null/空表示无工具调用
 */
public record ChatRequest(
        String modelId,
        List<Message> messages,
        Double temperature,
        Integer maxTokens,
        List<Tool> tools
) {

    /** 无工具调用的便捷构造，保持既有调用方不变 */
    public ChatRequest(String modelId, List<Message> messages, Double temperature, Integer maxTokens) {
        this(modelId, messages, temperature, maxTokens, null);
    }

    /**
     * 单条消息。
     *
     * @param role       system/user/assistant/tool
     * @param content    文本内容。assistant 消息携带 toolCalls 时可为 null
     * @param toolCallId tool 结果消息对应的工具调用 id（role=tool 时必填）
     * @param toolCalls  assistant 消息请求的工具调用列表
     */
    public record Message(String role, String content, String toolCallId, List<ToolCall> toolCalls) {
        public Message(String role, String content) {
            this(role, content, null, null);
        }

        public Message {
            if (role == null || role.isBlank()) {
                throw new IllegalArgumentException("message role cannot be null or blank");
            }
            boolean hasToolCalls = toolCalls != null && !toolCalls.isEmpty();
            if (content == null && !hasToolCalls) {
                throw new IllegalArgumentException("message content cannot be null");
            }
        }
    }

    /**
     * 传给 LLM 的工具定义。
     *
     * @param name        工具名称
     * @param description 工具描述
     * @param inputSchema 入参 JSON Schema
     */
    public record Tool(String name, String description, Map<String, Object> inputSchema) {
    }

    /**
     * LLM 返回的工具调用请求。
     *
     * @param id        工具调用 id（对应 tool 结果消息的 toolCallId；无 id 的协议可用工具名代替）
     * @param name      工具名称
     * @param arguments 入参 JSON 字符串
     */
    public record ToolCall(String id, String name, String arguments) {
    }

    public ChatRequest {
        if (modelId == null || modelId.isBlank()) {
            throw new IllegalArgumentException("modelId cannot be null or blank");
        }
    }
}
