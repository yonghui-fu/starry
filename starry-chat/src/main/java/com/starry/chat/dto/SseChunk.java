package com.starry.chat.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * SSE 流式推送的数据块。
 * content 非空时为增量文本帧；finishReason 非空时为结束帧。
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
        String errorMessage
) {
    public static SseChunk delta(String text) {
        return new SseChunk(text, null, null, null);
    }

    public static SseChunk done(String finishReason, Integer completionTokens) {
        return new SseChunk("", finishReason, completionTokens, null);
    }

    public static SseChunk error(String errorMessage) {
        return new SseChunk("", "ERROR", null, errorMessage);
    }
}
