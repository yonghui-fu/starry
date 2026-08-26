package com.starry.chat.entity;

import com.starry.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 会话实体，对应表 chat_session。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ChatSession extends BaseEntity {

    /**
     * 所属 Agent ID
     */
    private Long agentId;

    /**
     * 会话标题
     */
    private String title;

    /**
     * 状态：ACTIVE / ARCHIVED
     */
    private String status;
}
