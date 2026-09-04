package com.starry.mcp.service;

/**
 * MCP Server 绑定检查接口。
 * agent_tool 表在 starry-agent 模块（starry-agent 依赖 starry-mcp，反向不能依赖），
 * 故接口定义在 mcp 侧，由 agent 模块提供实现。
 */
public interface McpServerBindingChecker {

    /**
     * 是否有 Agent 绑定了该 Server 的工具
     */
    boolean hasAgentBinding(Long mcpServerId);
}
