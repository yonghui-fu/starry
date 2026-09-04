package com.starry.mcp.dto;

import com.starry.mcp.entity.McpTool;

import java.util.List;

/**
 * 连通性测试结果数据
 */
public record McpServerTestVO(
        boolean success,
        long latencyMs,
        int toolCount,
        List<McpTool> toolList,
        String errorMessage
) {
    public static McpServerTestVO success(long latencyMs, int toolCount, List<McpTool> toolList) {
        return new McpServerTestVO(true, latencyMs, toolCount, toolList, null);
    }

    public static McpServerTestVO failure(String errorMessage) {
        return new McpServerTestVO(false, 0, 0, null, errorMessage);
    }
}
