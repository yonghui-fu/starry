package com.hify.provider.adapter;

import com.hify.provider.dto.ConnectionTestVO;
import com.hify.provider.entity.ModelConfig;
import com.hify.provider.entity.Provider;
import okhttp3.OkHttpClient;

import java.util.List;

/**
 * 模型提供商适配器接口。
 * 每种 Provider 类型实现该接口，Factory 按类型路由。
 */
public interface ProviderAdapter {

    /**
     * 该 Adapter 支持的供应商类型（可多个，如 OPENAI_COMPATIBLE 也走 OpenAI 逻辑）。
     */
    List<String> supportedTypes();

    /**
     * 测试供应商连通性。
     *
     * @param provider 提供商实体
     * @param httpClient HTTP 客户端（用于连通性测试，timeout=10s）
     * @return 测试结果（含延迟ms和模型数）
     */
    ConnectionTestVO testConnection(Provider provider, OkHttpClient httpClient);

    /**
     * 拉取供应商下的模型列表。
     * 连通性测试成功后调用，将返回的模型批量保存到 model_config 表。
     *
     * @param provider 提供商实体
     * @param httpClient HTTP 客户端（用于连通性测试，timeout=10s）
     * @return 模型配置列表（只填充 name、modelId、contextSize、enabled=1）
     */
    List<ModelConfig> listModels(Provider provider, OkHttpClient httpClient);
}
