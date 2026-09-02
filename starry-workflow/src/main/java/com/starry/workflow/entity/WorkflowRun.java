package com.starry.workflow.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.starry.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 工作流执行记录
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "workflow_run", autoResultMap = true)
public class WorkflowRun extends BaseEntity {

    /**
     * 所属工作流 ID
     */
    private Long workflowId;

    /**
     * 状态：RUNNING / SUCCESS / FAILED
     */
    private String status;

    /**
     * 输入参数 JSON
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private Object input;

    /**
     * 输出结果 JSON
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private Object output;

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
