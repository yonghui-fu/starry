package com.starry.mcp.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 可用工具列表项 DTO（启用 Server 下的工具，供 Agent 工具绑定选择）
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class McpToolListItemDTO implements Serializable {

    /**
     * 工具 ID
     */
    private Long id;

    /**
     * 所属 MCP Server ID
     */
    private Long serverId;

    /**
     * 所属 MCP Server 名称（前端按此分组展示）
     */
    private String serverName;

    /**
     * 工具名称
     */
    private String name;

    /**
     * 工具描述
     */
    private String description;
}
