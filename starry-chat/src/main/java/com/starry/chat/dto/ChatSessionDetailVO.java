package com.starry.chat.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 会话详情 VO，包含 Agent 信息。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ChatSessionDetailVO extends ChatSessionVO {
    private String agentName;
    private String systemPrompt;
}
