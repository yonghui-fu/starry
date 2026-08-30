package com.starry.chat.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 会话列表查询结果（含 Agent 名称）。
 */
@Data
public class SessionWithAgentName {
    private Long id;
    private Long agentId;
    private String title;
    private String status;
    private LocalDateTime createdAt;
    private String agentName;
}
