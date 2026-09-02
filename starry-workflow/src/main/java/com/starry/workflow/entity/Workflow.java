package com.starry.workflow.entity;

import com.starry.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 工作流实体
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class Workflow extends BaseEntity {

    /**
     * 工作流名称
     */
    private String name;

    /**
     * 描述
     */
    private String description;

    /**
     * 状态: DRAFT / PUBLISHED
     */
    private String status;
}
