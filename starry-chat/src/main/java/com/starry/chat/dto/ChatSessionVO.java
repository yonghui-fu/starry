package com.starry.chat.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 会话列表 VO。
 */
@Data
public class ChatSessionVO {
    private Long id;
    private Long agentId;
    private String title;
    private String status;
    private LocalDateTime createdAt;
    private String agentName;
}
