package com.starry.chat.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * SSE 流式推送的数据块。
 * content 非空时为增量文本帧；finishReason 非空时为结束帧；
 * toolCallId 非空时为 ReAct 工具事件帧（start 帧有 toolArguments，result 帧有 toolResult）；
 * plan 非空时为慢思考计划帧（ReAct 工具轮前推送）。
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record SseChunk(
        /** 增量文本，结束帧时为空 */
        String content,
        /** 结束原因，增量帧时为 null */
        String finishReason,
        /** 生成 token 数，结束帧时有值 */
        Integer completionTokens,
        /** 错误信息，错误帧时有值 */
        String errorMessage,
        /** 工具调用 id，关联 start/result 两帧 */
        String toolCallId,
        /** 工具名称（start/result 两帧都有） */
        String toolName,
        /** 入参 JSON 字符串（start 帧有值） */
        String toolArguments,
        /** 工具执行结果（result 帧有值，可为空串） */
        String toolResult,
        /** 是否成功（result 帧有值） */
        Boolean toolSuccess,
        /** 执行耗时毫秒（result 帧有值） */
        Integer durationMs,
        /** 慢思考执行计划（plan 帧有值） */
        String plan
) {
    public static SseChunk delta(String text) {
        return new SseChunk(text, null, null, null, null, null, null, null, null, null, null);
    }

    public static SseChunk done(String finishReason, Integer completionTokens) {
        return new SseChunk("", finishReason, completionTokens, null, null, null, null, null, null, null, null);
    }

    public static SseChunk error(String errorMessage) {
        return new SseChunk("", "ERROR", null, errorMessage, null, null, null, null, null, null, null);
    }

    public static SseChunk toolCall(String id, String name, String argumentsJson) {
        return new SseChunk(null, null, null, null, id, name, argumentsJson, null, null, null, null);
    }

    public static SseChunk toolResult(String id, String name, String result,
                                      boolean success, int durationMs) {
        return new SseChunk(null, null, null, null, id, name, null, result, success, durationMs, null);
    }

    public static SseChunk plan(String text) {
        return new SseChunk(null, null, null, null, null, null, null, null, null, null, text);
    }
}
