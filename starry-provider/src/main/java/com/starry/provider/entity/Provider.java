package com.starry.provider.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.starry.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.Map;

/**
 * 模型提供商实体
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "provider", autoResultMap = true)
public class Provider extends BaseEntity {

    /**
     * 供应商名称，唯一
     */
    private String name;

    /**
     * 类型：OPENAI/ANTHROPIC/OLLAMA/OPENAI_COMPATIBLE
     */
    private String type;

    /**
     * API 基础地址
     */
    private String baseUrl;

    /**
     * 鉴权配置，结构按 type 不同
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> authConfig;

    /**
     * 是否启用：0=禁用 1=启用
     */
    private Integer enabled;
}
