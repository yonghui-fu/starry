package com.starry.mcp.service;

import com.starry.common.dto.PageResult;
import com.starry.common.dto.Result;
import com.starry.mcp.dto.McpDebugVO;
import com.starry.mcp.dto.McpServerDetailDTO;
import com.starry.mcp.dto.McpServerListDTO;
import com.starry.mcp.dto.McpServerTestVO;
import com.starry.mcp.entity.McpServer;

import java.util.Map;

/**
 * MCP Server Service 接口
 */
public interface McpServerService {

    /**
     * 创建 MCP Server
     */
    McpServer create(McpServer server);

    /**
     * 分页列表查询，支持按 name（模糊）和 enabled 筛选
     */
    PageResult<McpServerListDTO> page(Integer page, Integer pageSize, String name, Integer enabled);

    /**
     * 详情查询，返回工具列表
     */
    McpServerDetailDTO getById(Long id);

    /**
     * 更新 MCP Server
     */
    McpServer update(Long id, McpServer server);

    /**
     * 删除 MCP Server（有 Agent 绑定则拒绝）
     */
    void delete(Long id);

    /**
     * 连通性测试：调 tools/list，成功则同步工具到 mcp_tool 表
     */
    Result<McpServerTestVO> testConnection(Long id);

    /**
     * 调试调用工具：复用 McpClientService.callTool()，返回结果文本与耗时
     */
    McpDebugVO debugTool(Long id, String toolName, Map<String, Object> arguments);
}
