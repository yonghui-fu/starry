package com.starry.workflow.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.starry.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 工作流节点实体
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "workflow_node", autoResultMap = true)
public class WorkflowNode extends BaseEntity {

    /**
     * 所属工作流 ID
     */
    private Long workflowId;

    /**
     * 节点唯一标识
     */
    private String nodeKey;

    /**
     * 节点类型
     */
    private String type;

    /**
     * 节点名称
     */
    private String name;

    /**
     * 节点配置 JSON
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private Object config;
}
