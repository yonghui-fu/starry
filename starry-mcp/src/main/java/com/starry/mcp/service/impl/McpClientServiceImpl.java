package com.starry.mcp.service.impl;

import com.starry.common.exception.BizException;
import com.starry.common.exception.ErrorCode;
import com.starry.mcp.entity.McpServer;
import com.starry.mcp.mapper.McpServerMapper;
import com.starry.mcp.service.McpClientService;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientSseClientTransport;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpClientTransport;
import io.modelcontextprotocol.spec.McpSchema;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * MCP 客户端 Service 实现
 */
@Slf4j
@Service
public class McpClientServiceImpl implements McpClientService {

    @Autowired
    McpServerMapper mcpServerMapper;

    /**
     * 建立连接超时
     */
    @Value("${mcp.client.connect-timeout-ms:10000}")
    long connectTimeoutMs;

    /**
     * 单次请求（tools/list、tools/call）超时
     */
    @Value("${mcp.client.request-timeout-ms:10000}")
    long requestTimeoutMs;

    @Override
    public String callTool(Long mcpServerId, String toolName, Map<String, Object> arguments) {
        McpServer server = requireEnabledServer(mcpServerId);
        try (McpSyncClient client = createClient(server)) {
            McpSchema.CallToolResult result = client.callTool(
                    new McpSchema.CallToolRequest(toolName, arguments));
            if (Boolean.TRUE.equals(result.isError())) {
                throw new BizException(ErrorCode.MCP_TOOL_CALL_FAILED, "工具返回错误");
            }
            return result.content().stream()
                    .filter(McpSchema.TextContent.class::isInstance)
                    .map(c -> ((McpSchema.TextContent) c).text())
                    .filter(Objects::nonNull)
                    .collect(Collectors.joining("\n"));
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException(ErrorCode.MCP_TOOL_CALL_FAILED, e);
        }
    }

    @Override
    public List<String> listTools(Long mcpServerId) {
        McpServer server = requireEnabledServer(mcpServerId);
        try (McpSyncClient client = createClient(server)) {
            return client.listTools().tools().stream()
                    .map(McpSchema.Tool::name)
                    .toList();
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException(ErrorCode.MCP_SERVER_NOT_FOUND, e);
        }
    }

    @Override
    public List<McpSchema.Tool> fetchTools(Long mcpServerId) {
        McpServer server = requireEnabledServer(mcpServerId);
        try (McpSyncClient client = createClient(server)) {
            return client.listTools().tools();
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            // message 带底层异常详情（如 Connection refused），方便连通性测试定位问题
            String detail = e.getMessage() != null ? e.getMessage() : ErrorCode.MCP_SERVER_CONNECTION_FAILED.getMessage();
            throw new BizException(ErrorCode.MCP_SERVER_CONNECTION_FAILED, detail, e);
        }
    }

    /**
     * 查询 Server 并要求存在且已启用
     */
    private McpServer requireEnabledServer(Long mcpServerId) {
        McpServer server = mcpServerMapper.selectById(mcpServerId);
        if (server == null) {
            throw new BizException(ErrorCode.MCP_SERVER_NOT_FOUND);
        }
        if (server.getEnabled() == null || server.getEnabled() == 0) {
            throw new BizException(ErrorCode.MCP_SERVER_NOT_ENABLED);
        }
        return server;
    }

    /**
     * 创建并初始化 McpSyncClient。
     * 端点以 /sse 结尾走 SSE 传输（旧规范），否则走 Streamable HTTP（新规范，SDK 自动补 /mcp）。
     */
    private McpSyncClient createClient(McpServer server) {
        String endpoint = server.getEndpoint();
        McpClientTransport transport = endpoint.endsWith("/sse")
                ? HttpClientSseClientTransport.builder(endpoint)
                        .connectTimeout(Duration.ofMillis(connectTimeoutMs))
                        .build()
                : HttpClientStreamableHttpTransport.builder(endpoint)
                        .connectTimeout(Duration.ofMillis(connectTimeoutMs))
                        .build();
        McpSyncClient client = McpClient.sync(transport)
                .requestTimeout(Duration.ofMillis(requestTimeoutMs))
                .build();
        client.initialize();
        return client;
    }
}
