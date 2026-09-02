package com.starry.workflow.entity;

import com.starry.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 工作流连线实体
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class WorkflowEdge extends BaseEntity {

    /**
     * 所属工作流 ID
     */
    private Long workflowId;

    /**
     * 源节点 key
     */
    private String sourceNodeKey;

    /**
     * 目标节点 key
     */
    private String targetNodeKey;

    /**
     * 条件表达式
     */
    private String conditionExpr;
}
