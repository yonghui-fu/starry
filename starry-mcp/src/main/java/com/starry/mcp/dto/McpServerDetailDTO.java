package com.starry.mcp.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.starry.mcp.entity.McpServer;
import com.starry.mcp.entity.McpTool;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * MCP Server 详情 DTO，包含工具列表
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class McpServerDetailDTO implements Serializable {

    private McpServer server;
    private List<McpTool> tools;
}
