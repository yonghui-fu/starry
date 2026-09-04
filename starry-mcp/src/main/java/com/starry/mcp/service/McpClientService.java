package com.starry.mcp.service;

import io.modelcontextprotocol.spec.McpSchema;

import java.util.List;
import java.util.Map;

/**
 * MCP 客户端 Service：按调用创建 McpSyncClient，用完即关（try-with-resources）
 */
public interface McpClientService {

    /**
     * 调用远程工具，返回文本结果（多条 TextContent 用换行拼接）
     */
    String callTool(Long mcpServerId, String toolName, Map<String, Object> arguments);

    /**
     * 获取远程工具名称列表
     */
    List<String> listTools(Long mcpServerId);

    /**
     * 获取远程工具完整信息（连通性测试时同步到 mcp_tool 表用）
     */
    List<McpSchema.Tool> fetchTools(Long mcpServerId);
}
