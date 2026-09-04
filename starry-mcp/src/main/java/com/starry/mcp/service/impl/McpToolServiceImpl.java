package com.starry.mcp.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.starry.common.exception.BizException;
import com.starry.common.exception.ErrorCode;
import com.starry.mcp.dto.McpToolListItemDTO;
import com.starry.mcp.entity.McpServer;
import com.starry.mcp.entity.McpTool;
import com.starry.mcp.mapper.McpServerMapper;
import com.starry.mcp.mapper.McpToolMapper;
import com.starry.mcp.service.McpToolService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * MCP 工具 Service 实现
 */
@Service
public class McpToolServiceImpl implements McpToolService {

    @Autowired
    McpToolMapper mcpToolMapper;
    @Autowired
    McpServerMapper mcpServerMapper;

    @Override
    public void checkToolsAvailable(List<Long> toolIds) {
        if (toolIds == null || toolIds.isEmpty()) {
            return;
        }

        // 工具必须存在（逻辑删除的自动过滤）
        List<McpTool> tools = mcpToolMapper.selectBatchIds(toolIds);
        if (tools.size() != toolIds.size()) {
            Set<Long> existingIds = tools.stream().map(McpTool::getId).collect(Collectors.toSet());
            Long missing = toolIds.stream()
                    .filter(id -> !existingIds.contains(id))
                    .findFirst()
                    .orElse(null);
            throw new BizException(ErrorCode.MCP_TOOL_NOT_FOUND, "工具不存在: " + missing);
        }

        // 对应 MCP Server 必须存在且启用
        Set<Long> serverIds = tools.stream().map(McpTool::getServerId).collect(Collectors.toSet());
        List<McpServer> servers = mcpServerMapper.selectBatchIds(serverIds);
        if (servers.size() != serverIds.size()) {
            throw new BizException(ErrorCode.MCP_SERVER_NOT_FOUND);
        }
        boolean anyDisabled = servers.stream()
                .anyMatch(s -> s.getEnabled() == null || s.getEnabled() == 0);
        if (anyDisabled) {
            throw new BizException(ErrorCode.MCP_SERVER_NOT_ENABLED);
        }
    }

    @Override
    public List<McpTool> listByIds(List<Long> toolIds) {
        if (toolIds == null || toolIds.isEmpty()) {
            return List.of();
        }
        return mcpToolMapper.selectBatchIds(toolIds);
    }

    @Override
    public List<McpTool> listByServerId(Long serverId) {
        return mcpToolMapper.selectList(
                new LambdaQueryWrapper<McpTool>()
                        .eq(McpTool::getServerId, serverId)
        );
    }

    @Override
    public List<McpToolListItemDTO> listAvailable() {
        // 启用中的 Server（工具绑定时要求 Server 启用，保持一致）
        List<McpServer> servers = mcpServerMapper.selectList(
                new LambdaQueryWrapper<McpServer>()
                        .eq(McpServer::getEnabled, 1)
        );
        if (servers.isEmpty()) {
            return List.of();
        }
        Map<Long, String> serverNames = servers.stream()
                .collect(Collectors.toMap(McpServer::getId, McpServer::getName));

        List<McpTool> tools = mcpToolMapper.selectList(
                new LambdaQueryWrapper<McpTool>()
                        .in(McpTool::getServerId, serverNames.keySet())
                        .orderByAsc(McpTool::getName)
        );

        return tools.stream()
                .map(t -> new McpToolListItemDTO(
                        t.getId(),
                        t.getServerId(),
                        serverNames.get(t.getServerId()),
                        t.getName(),
                        t.getDescription()))
                .collect(Collectors.toList());
    }
}
