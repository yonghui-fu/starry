package com.starry.mcp.controller;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.starry.common.dto.PageResult;
import com.starry.common.dto.Result;
import com.starry.mcp.dto.McpDebugVO;
import com.starry.mcp.dto.McpServerDetailDTO;
import com.starry.mcp.dto.McpServerListDTO;
import com.starry.mcp.dto.McpServerTestVO;
import com.starry.mcp.entity.McpServer;
import com.starry.mcp.service.McpServerService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/**
 * MCP Server Controller
 */
@Validated
@RestController
@RequestMapping("/api/v1/mcp-servers")
public class McpServerController {

    @Autowired
    McpServerService mcpServerService;

    /**
     * 创建 MCP Server
     */
    @PostMapping
    public Result<McpServer> create(@Valid @RequestBody McpServerCreateRequest request) {
        McpServer server = request.toEntity();
        McpServer created = mcpServerService.create(server);
        return Result.ok(created);
    }

    /**
     * 分页列表查询
     */
    @GetMapping
    public Result<PageResult<McpServerListDTO>> page(
            @RequestParam(defaultValue = "1") @Min(1) Integer page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) Integer pageSize,
            @RequestParam(required = false) @Size(max = 30) String name,
            @RequestParam(required = false) Integer enabled
    ) {
        PageResult<McpServerListDTO> result = mcpServerService.page(page, pageSize, name, enabled);
        return Result.ok(result);
    }

    /**
     * 详情查询（含工具列表）
     */
    @GetMapping("/{id}")
    public Result<McpServerDetailDTO> getById(@PathVariable Long id) {
        McpServerDetailDTO detail = mcpServerService.getById(id);
        return Result.ok(detail);
    }

    /**
     * 更新 MCP Server
     */
    @PutMapping("/{id}")
    public Result<McpServer> update(@PathVariable Long id,
                                    @Valid @RequestBody McpServerUpdateRequest request) {
        McpServer server = request.toEntity();
        McpServer updated = mcpServerService.update(id, server);
        return Result.ok(updated);
    }

    /**
     * 删除 MCP Server
     */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        mcpServerService.delete(id);
        return Result.ok();
    }

    /**
     * 连通性测试（调 tools/list，成功则同步工具列表）
     */
    @PostMapping("/{id}/test")
    public Result<McpServerTestVO> test(@PathVariable Long id) {
        return mcpServerService.testConnection(id);
    }

    /**
     * 调试调用工具（复用 McpClientService.callTool）
     */
    @PostMapping("/{id}/debug")
    public Result<McpDebugVO> debug(@PathVariable Long id, @Valid @RequestBody McpDebugRequest request) {
        return Result.ok(mcpServerService.debugTool(id, request.toolName(), request.arguments()));
    }

    // ========== Request DTO ==========

    public record McpServerCreateRequest(
            @NotBlank(message = "名称不能为空") @Size(max = 100, message = "名称最多100字符") String name,
            @NotBlank(message = "端点地址不能为空") @Size(max = 500, message = "端点地址最多500字符") String endpoint,
            @Size(max = 500, message = "描述最多500字符") String description,
            @Min(0) @Max(1) Integer enabled
    ) {
        public McpServer toEntity() {
            McpServer server = new McpServer();
            server.setName(name);
            server.setEndpoint(endpoint);
            server.setDescription(description);
            server.setEnabled(enabled);
            return server;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record McpServerUpdateRequest(
            @Size(max = 100, message = "名称最多100字符") String name,
            @Size(max = 500, message = "端点地址最多500字符") String endpoint,
            @Size(max = 500, message = "描述最多500字符") String description,
            @Min(0) @Max(1) Integer enabled
    ) {
        public McpServer toEntity() {
            McpServer server = new McpServer();
            server.setName(name);
            server.setEndpoint(endpoint);
            server.setDescription(description);
            server.setEnabled(enabled);
            return server;
        }
    }

    /**
     * 调试调用工具请求
     */
    public record McpDebugRequest(
            @NotBlank(message = "工具名称不能为空") @Size(max = 200, message = "工具名称最多200字符") String toolName,
            @NotNull(message = "工具参数不能为空") Map<String, Object> arguments
    ) {
    }
}
