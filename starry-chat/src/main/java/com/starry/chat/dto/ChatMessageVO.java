package com.starry.chat.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 消息 VO。
 */
@Data
public class ChatMessageVO {
    private Long id;
    private Long sessionId;
    private String role;
    private String content;
    private Integer tokens;
    private String finishReason;
    private Integer latencyMs;
    private LocalDateTime createdAt;
}
