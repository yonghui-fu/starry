package com.starry.mcp.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.starry.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * MCP Server 实体
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "mcp_server")
public class McpServer extends BaseEntity {

    /**
     * 名称，唯一
     */
    private String name;

    /**
     * 服务端点地址：以 /sse 结尾走 SSE 传输，否则视为 Streamable HTTP 基地址（自动补 /mcp）
     */
    private String endpoint;

    /**
     * 描述
     */
    private String description;

    /**
     * 是否启用：0=禁用 1=启用
     */
    private Integer enabled;
}
