package com.starry.knowledge.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.starry.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 知识库实体
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "knowledge_base")
public class KnowledgeBase extends BaseEntity {

    /**
     * 知识库名称
     */
    private String name;

    /**
     * 知识库描述
     */
    private String description;

    /**
     * 是否启用：0=禁用 1=启用
     */
    private Integer enabled;
}
