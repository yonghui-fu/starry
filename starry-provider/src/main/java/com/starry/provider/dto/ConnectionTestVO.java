package com.starry.provider.dto;

import com.starry.provider.entity.ModelConfig;

import java.util.List;

/**
 * 连接测试结果数据
 */
public record ConnectionTestVO(
        boolean success,
        long latencyMs,
        int modelCount,
        List<ModelConfig> modelList,
        String errorMessage
) {
    public static ConnectionTestVO success(long latencyMs, int modelCount, List<ModelConfig> modelList) {
        return new ConnectionTestVO(true, latencyMs, modelCount, modelList, null);
    }

    public static ConnectionTestVO failure(String errorMessage) {
        return new ConnectionTestVO(false, 0, 0, null, errorMessage);
    }
}
