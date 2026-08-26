package com.starry.provider.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.starry.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.Map;

/**
 * 模型配置实体
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "model_config", autoResultMap = true)
public class ModelConfig extends BaseEntity {

    /**
     * 所属供应商 ID
     */
    private Long providerId;

    /**
     * 展示名，如 GPT-4o
     */
    private String name;

    /**
     * 调用时传给 API 的值
     */
    private String modelId;

    /**
     * 上下文窗口大小（token 数）
     */
    private Integer contextSize;

    /**
     * 模型级别扩展参数
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> extraParams;

    /**
     * 是否启用：0=禁用 1=启用
     */
    private Integer enabled;
}