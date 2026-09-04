package com.starry.mcp.controller;

import com.starry.common.dto.Result;
import com.starry.mcp.dto.McpToolListItemDTO;
import com.starry.mcp.service.McpToolService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * MCP 工具 Controller
 */
@RestController
@RequestMapping("/api/v1/mcp-tools")
public class McpToolController {

    @Autowired
    McpToolService mcpToolService;

    /**
     * 可用工具列表（启用 Server 下的全部工具，供 Agent 工具绑定选择）
     */
    @GetMapping
    public Result<List<McpToolListItemDTO>> listAvailable() {
        return Result.ok(mcpToolService.listAvailable());
    }
}
