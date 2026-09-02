package com.starry.workflow.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.starry.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 工作流节点执行记录
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "workflow_node_run", autoResultMap = true)
public class WorkflowNodeRun extends BaseEntity {

    /**
     * 所属工作流执行 ID
     */
    private Long workflowRunId;

    /**
     * 节点 key
     */
    private String nodeKey;

    /**
     * 节点类型
     */
    private String nodeType;

    /**
     * 状态：RUNNING / SUCCESS / FAILED
     */
    private String status;

    /**
     * 节点输出 JSON
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private Object outputs;

    /**
     * 错误信息
     */
    private String error;

    /**
     * 执行耗时 ms
     */
    private Integer elapsedMs;

    /**
     * 完成时间
     */
    private LocalDateTime finishedAt;

    /**
     * 逻辑删除
     */
    private Integer deleted;
}
