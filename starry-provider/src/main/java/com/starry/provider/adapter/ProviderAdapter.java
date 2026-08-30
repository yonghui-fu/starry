package com.starry.provider.adapter;

import com.starry.common.dto.ChatRequest;
import com.starry.common.dto.ChatResponse;
import com.starry.provider.dto.ConnectionTestVO;
import com.starry.provider.entity.ModelConfig;
import com.starry.provider.entity.Provider;
import okhttp3.OkHttpClient;

import java.util.List;
import java.util.function.BiConsumer;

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

    /**
     * 同步 Chat，返回完整响应。
     * 出错时抛出 LlmApiException，不返回 null。
     *
     * @param request  Chat 请求
     * @param provider 提供商实体
     * @return 完整响应
     */
    ChatResponse chat(ChatRequest request, Provider provider);

    /**
     * 流式 Chat，每收到一个文本片段就回调 onChunk。
     * <p>
     * 协议约定：
     * <ul>
     *   <li>每收到一个文本 delta，调用 {@code onChunk.accept(deltaText, null)}</li>
     *   <li>流正常结束时，调用 {@code onChunk.accept(null, finalResponse)}，finalResponse 含精确统计</li>
     *   <li>流异常终止时，调用 {@code onChunk.accept(null, errorResponse)}，再抛 LlmApiException</li>
     * </ul>
     *
     * @param request  Chat 请求
     * @param provider 提供商实体
     * @param onChunk  回调：deltaText 非空=文本块，finalResponse 非空=流结束
     */
    void streamChat(ChatRequest request, Provider provider, BiConsumer<String, ChatResponse> onChunk);

    /**
     * 文本向量化（Embedding）。
     * 调用 /v1/embeddings 接口，返回 float 向量数组。
     * 返回的数组顺序与输入文本列表顺序一一对应。
     *
     * @param texts    文本列表
     * @param modelId  模型 ID
     * @param provider 提供商实体
     * @return 向量列表，每个元素对应输入文本的向量
     */
    default List<float[]> embed(List<String> texts, String modelId, Provider provider) {
        // 默认走 OpenAI-compatible 路径，子类可覆盖
        return new OpenAiAdapter().embed(texts, modelId, provider);
    }
}
