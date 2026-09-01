package com.starry.agent.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.starry.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * Agent 实体
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "agent")
public class Agent extends BaseEntity {

    /**
     * Agent 名称，唯一
     */
    private String name;

    /**
     * Agent 描述
     */
    private String description;

    /**
     * System Prompt，角色指令
     */
    private String systemPrompt;

    /**
     * 绑定的模型配置 ID
     */
    private Long modelConfigId;

    /**
     * 温度参数 0.00~1.00
     */
    private BigDecimal temperature;

    /**
     * 最大 token 数
     */
    private Integer maxTokens;

    /**
     * 保留最近几轮上下文
     */
    private Integer maxContextTurns;

    /**
     * 绑定的知识库 ID
     */
    private Long knowledgeBaseId;

    /**
     * 绑定的工作流 ID
     */
    private Long workflowId;

    /**
     * 是否启用：0=禁用 1=启用
     */
    private Integer enabled;
}
