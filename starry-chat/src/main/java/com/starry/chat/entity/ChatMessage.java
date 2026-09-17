package com.starry.chat.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.starry.common.dto.ChatRequest;
import com.starry.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * 消息实体，对应表 chat_message。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ChatMessage extends BaseEntity {

    /**
     * 所属会话 ID
     */
    private Long sessionId;

    /**
     * 角色：user / assistant / system
     */
    private String role;

    /**
     * 消息内容
     */
    private String content;

    /**
     * 生成 token 数
     */
    private Integer tokens;

    /**
     * 结束原因：stop / length / error
     */
    private String finishReason;

    /**
     * LLM 响应耗时（毫秒）
     */
    private Integer latencyMs;

    /**
     * 工具调用列表（assistant 工具轮消息）。仅存 Redis 上下文，不落库
     */
    @TableField(exist = false)
    private List<ChatRequest.ToolCall> toolCalls;

    /**
     * 工具结果消息对应的工具调用 id（role=tool）。仅存 Redis 上下文，不落库
     */
    @TableField(exist = false)
    private String toolCallId;
}
