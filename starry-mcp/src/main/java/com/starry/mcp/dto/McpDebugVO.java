package com.starry.mcp.dto;

/**
 * 调试调用工具结果数据
 */
public record McpDebugVO(
        /** 工具返回文本 */
        String result,
        /** 耗时（毫秒） */
        long elapsedMs
) {
}
