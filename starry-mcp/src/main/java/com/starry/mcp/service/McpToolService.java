package com.starry.mcp.service;

import com.starry.mcp.dto.McpToolListItemDTO;
import com.starry.mcp.entity.McpTool;

import java.util.List;

/**
 * MCP 工具 Service 接口（mcp_tool 表）
 */
public interface McpToolService {

    /**
     * 校验工具列表可用：工具存在且所属 MCP Server 处于启用状态，否则抛 BizException
     */
    void checkToolsAvailable(List<Long> toolIds);

    /**
     * 按 id 批量查询工具（已删除的自动过滤，工具下线后返回的列表可能比入参短）
     */
    List<McpTool> listByIds(List<Long> toolIds);

    /**
     * 查询某 Server 下的全部工具
     */
    List<McpTool> listByServerId(Long serverId);

    /**
     * 查询所有启用 Server 下的可用工具（含 Server 名称，供工具绑定选择）
     */
    List<McpToolListItemDTO> listAvailable();
}
