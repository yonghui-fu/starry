package com.starry.agent.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.starry.agent.entity.AgentTool;
import com.starry.agent.mapper.AgentToolMapper;
import com.starry.mcp.entity.McpTool;
import com.starry.mcp.service.McpServerBindingChecker;
import com.starry.mcp.service.McpToolService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * MCP Server 绑定检查实现：agent_tool.tool_id 关联 mcp_tool.id，
 * 通过 mcp_tool.server_id 反查是否有 Agent 绑定了该 Server 下的工具。
 * 接口定义在 starry-mcp（starry-agent 依赖 starry-mcp，反向不能依赖），实现放在 agent 模块。
 */
@Service
public class McpServerBindingCheckerImpl implements McpServerBindingChecker {

    @Autowired
    AgentToolMapper agentToolMapper;
    @Autowired
    McpToolService mcpToolService;

    @Override
    public boolean hasAgentBinding(Long mcpServerId) {
        List<Long> toolIds = mcpToolService.listByServerId(mcpServerId).stream()
                .map(McpTool::getId)
                .toList();
        if (toolIds.isEmpty()) {
            return false;
        }
        Long count = agentToolMapper.selectCount(
                new LambdaQueryWrapper<AgentTool>()
                        .in(AgentTool::getToolId, toolIds)
        );
        return count != null && count > 0;
    }
}
