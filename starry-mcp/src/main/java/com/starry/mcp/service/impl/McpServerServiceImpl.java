package com.starry.mcp.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.starry.common.dto.PageResult;
import com.starry.common.dto.Result;
import com.starry.common.exception.BizException;
import com.starry.common.exception.ErrorCode;
import com.starry.mcp.dto.McpDebugVO;
import com.starry.mcp.dto.McpServerDetailDTO;
import com.starry.mcp.dto.McpServerListDTO;
import com.starry.mcp.dto.McpServerTestVO;
import com.starry.mcp.entity.McpServer;
import com.starry.mcp.entity.McpTool;
import com.starry.mcp.mapper.McpServerMapper;
import com.starry.mcp.mapper.McpToolMapper;
import com.starry.mcp.service.McpClientService;
import com.starry.mcp.service.McpServerBindingChecker;
import com.starry.mcp.service.McpServerService;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.spec.McpSchema;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * MCP Server Service 实现
 */
@Slf4j
@Service
public class McpServerServiceImpl implements McpServerService {

    @Autowired
    McpServerMapper mcpServerMapper;
    @Autowired
    McpToolMapper mcpToolMapper;
    @Autowired
    McpClientService mcpClientService;
    @Autowired
    McpServerBindingChecker mcpServerBindingChecker;

    @Override
    public McpServer create(McpServer server) {
        // 校验名称不重复
        Long count = mcpServerMapper.selectCount(
                new LambdaQueryWrapper<McpServer>()
                        .eq(McpServer::getName, server.getName())
                        .eq(McpServer::getDeleted, 0)
        );
        if (count > 0) {
            throw new BizException(ErrorCode.MCP_SERVER_NAME_DUPLICATE);
        }
        mcpServerMapper.insert(server);
        return server;
    }

    @Override
    public PageResult<McpServerListDTO> page(Integer page, Integer pageSize, String name, Integer enabled) {
        LambdaQueryWrapper<McpServer> wrapper = new LambdaQueryWrapper<>();
        if (name != null && !name.isEmpty()) {
            wrapper.like(McpServer::getName, name);
        }
        if (enabled != null) {
            wrapper.eq(McpServer::getEnabled, enabled);
        }
        wrapper.eq(McpServer::getDeleted, 0);
        wrapper.orderByDesc(McpServer::getCreatedAt);

        Page<McpServer> p = new Page<>(page, pageSize);
        Page<McpServer> result = mcpServerMapper.selectPage(p, wrapper);

        List<McpServerListDTO> dtoList = result.getRecords().stream().map(server -> {
            Long toolCount = mcpToolMapper.selectCount(
                    new LambdaQueryWrapper<McpTool>()
                            .eq(McpTool::getServerId, server.getId())
                            .eq(McpTool::getDeleted, 0)
            );
            return new McpServerListDTO(server, toolCount.intValue());
        }).toList();

        return PageResult.of(
                dtoList,
                result.getTotal(),
                (int) result.getCurrent(),
                (int) result.getSize()
        );
    }

    @Override
    public McpServerDetailDTO getById(Long id) {
        McpServer server = requireServer(id);
        List<McpTool> tools = mcpToolMapper.selectList(
                new LambdaQueryWrapper<McpTool>()
                        .eq(McpTool::getServerId, id)
                        .eq(McpTool::getDeleted, 0)
                        .orderByDesc(McpTool::getCreatedAt)
        );
        return new McpServerDetailDTO(server, tools);
    }

    @Override
    public McpServer update(Long id, McpServer server) {
        requireServer(id);

        // 校验名称不重复（排除自身）
        Long count = mcpServerMapper.selectCount(
                new LambdaQueryWrapper<McpServer>()
                        .eq(McpServer::getName, server.getName())
                        .ne(McpServer::getId, id)
                        .eq(McpServer::getDeleted, 0)
        );
        if (count > 0) {
            throw new BizException(ErrorCode.MCP_SERVER_NAME_DUPLICATE);
        }

        server.setId(id);
        mcpServerMapper.updateById(server);
        return mcpServerMapper.selectById(id);
    }

    @Override
    public void delete(Long id) {
        requireServer(id);
        // 有 Agent 绑定该 Server 的工具则拒绝删除
        if (mcpServerBindingChecker.hasAgentBinding(id)) {
            throw new BizException(ErrorCode.MCP_SERVER_BOUND_BY_AGENT);
        }
        mcpServerMapper.deleteById(id);
    }

    @Override
    public Result<McpServerTestVO> testConnection(Long id) {
        requireServer(id);
        long start = System.currentTimeMillis();
        try {
            List<McpSchema.Tool> tools = mcpClientService.fetchTools(id);
            List<McpTool> toolEntities = tools.stream()
                    .map(tool -> toMcpTool(id, tool))
                    .toList();
            syncTools(id, toolEntities);
            return Result.ok(McpServerTestVO.success(
                    System.currentTimeMillis() - start, toolEntities.size(), toolEntities));
        } catch (Exception e) {
            log.warn("MCP Server 连通性测试失败, id={}, error={}", id, e.getMessage());
            String message = e instanceof BizException biz ? biz.getMessage() : e.getMessage();
            return Result.ok(McpServerTestVO.failure(message));
        }
    }

    @Override
    public McpDebugVO debugTool(Long id, String toolName, Map<String, Object> arguments) {
        requireServer(id);
        long start = System.currentTimeMillis();
        String result = mcpClientService.callTool(id, toolName, arguments);
        return new McpDebugVO(result, System.currentTimeMillis() - start);
    }

    /**
     * 同步 Server 下的工具：按名称匹配，已存在的保留原 id 原地更新（否则 Agent 绑定会因
     * 主键变化失效），新增的插入，远端已下线的物理删除。
     * 同步失败时工具列表可能不完整，重新测试连通性即可恢复。
     */
    private void syncTools(Long serverId, List<McpTool> incoming) {
        List<McpTool> existing = mcpToolMapper.selectList(
                new LambdaQueryWrapper<McpTool>()
                        .eq(McpTool::getServerId, serverId)
        );
        Map<String, McpTool> existingByName = existing.stream()
                .collect(Collectors.toMap(McpTool::getName, t -> t, (a, b) -> a));

        Set<String> incomingNames = new HashSet<>();
        for (McpTool tool : incoming) {
            incomingNames.add(tool.getName());
            McpTool old = existingByName.get(tool.getName());
            if (old != null) {
                tool.setId(old.getId());
                mcpToolMapper.updateById(tool);
            } else {
                mcpToolMapper.insert(tool);
            }
        }

        List<Long> staleIds = existing.stream()
                .filter(t -> !incomingNames.contains(t.getName()))
                .map(McpTool::getId)
                .toList();
        if (!staleIds.isEmpty()) {
            mcpToolMapper.deleteByIdsPhysical(staleIds);
        }
    }

    private McpServer requireServer(Long id) {
        McpServer server = mcpServerMapper.selectById(id);
        if (server == null) {
            throw new BizException(ErrorCode.MCP_SERVER_NOT_FOUND);
        }
        return server;
    }

    /**
     * tools/list 返回的 Tool 转 mcp_tool 实体，inputSchema 序列化为 Map 存 JSON 列
     */
    @SuppressWarnings("unchecked")
    private McpTool toMcpTool(Long serverId, McpSchema.Tool tool) {
        McpTool entity = new McpTool();
        entity.setServerId(serverId);
        entity.setName(tool.name());
        entity.setDescription(tool.description());
        entity.setInputSchema((Map<String, Object>) McpJsonDefaults.getMapper()
                .convertValue(tool.inputSchema(), Map.class));
        return entity;
    }
}
