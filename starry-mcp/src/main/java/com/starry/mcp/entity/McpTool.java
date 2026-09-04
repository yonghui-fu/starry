package com.starry.mcp.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.starry.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.Map;

/**
 * MCP 工具实体（连通性测试时从 tools/list 同步）
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "mcp_tool", autoResultMap = true)
public class McpTool extends BaseEntity {

    /**
     * 所属 MCP Server ID
     */
    private Long serverId;

    /**
     * 工具名称
     */
    private String name;

    /**
     * 工具描述
     */
    private String description;

    /**
     * 入参 JSON Schema
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> inputSchema;
}
