package com.starry.common.dto;

import java.util.List;

/**
 * LLM Chat 响应。
 *
 * @param content          完整回复文本（流式场景下为累积文本）
 * @param finishReason     结束原因
 * @param completionTokens 生成的 token 数量（估算值，null 表示无法统计）
 * @param errorMessage     错误信息（有值时表示本次请求失败）
 * @param toolCalls        模型请求的工具调用列表（finishReason=TOOL_CALLS 时有值）
 */
public record ChatResponse(
        String content,
        FinishReason finishReason,
        Integer completionTokens,
        String errorMessage,
        List<ChatRequest.ToolCall> toolCalls
) {

    public enum FinishReason {
        /** 模型正常生成完毕或被 stop 序列终止 */
        STOP,
        /** 达到 maxTokens 上限 */
        LENGTH,
        /** 模型请求工具调用，等待工具结果 */
        TOOL_CALLS,
        /** 请求失败 */
        ERROR
    }

    private ChatResponse(Builder builder) {
        this(
                builder.content != null ? builder.content : "",
                builder.finishReason != null ? builder.finishReason : FinishReason.ERROR,
                builder.completionTokens,
                builder.errorMessage,
                builder.toolCalls
        );
    }

    public static Builder builder() {
        return new Builder();
    }

    public static ChatResponse error(String errorMessage) {
        return new Builder()
                .finishReason(FinishReason.ERROR)
                .errorMessage(errorMessage)
                .build();
    }

    public static ChatResponse of(String content, FinishReason finishReason, Integer completionTokens) {
        return new Builder()
                .content(content)
                .finishReason(finishReason)
                .completionTokens(completionTokens)
                .build();
    }

    public boolean isError() {
        return finishReason == FinishReason.ERROR || errorMessage != null;
    }

    public static class Builder {
        private String content;
        private FinishReason finishReason;
        private Integer completionTokens;
        private String errorMessage;
        private List<ChatRequest.ToolCall> toolCalls;

        public Builder content(String content) {
            this.content = content;
            return this;
        }

        public Builder finishReason(FinishReason finishReason) {
            this.finishReason = finishReason;
            return this;
        }

        public Builder completionTokens(Integer completionTokens) {
            this.completionTokens = completionTokens;
            return this;
        }

        public Builder errorMessage(String errorMessage) {
            this.errorMessage = errorMessage;
            return this;
        }

        public Builder toolCalls(List<ChatRequest.ToolCall> toolCalls) {
            this.toolCalls = toolCalls;
            return this;
        }

        public ChatResponse build() {
            return new ChatResponse(this);
        }
    }
}
