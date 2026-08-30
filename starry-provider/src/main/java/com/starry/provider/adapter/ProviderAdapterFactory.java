package com.starry.provider.adapter;

import com.starry.common.exception.BizException;
import com.starry.common.exception.ErrorCode;
import com.starry.provider.dto.ConnectionTestVO;
import com.starry.provider.entity.Provider;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import okhttp3.OkHttpClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 提供商适配器工厂，按类型路由到对应的 Adapter。
 * Spring 自动注入所有 ProviderAdapter 实现，按 supportedTypes() 注册。
 */
@Slf4j
@Component
public class ProviderAdapterFactory {

    @Autowired
    List<ProviderAdapter> adapters;

    private final Map<String, ProviderAdapter> adapterMap = new HashMap<>();

    @PostConstruct
    public void init() {
        for (ProviderAdapter adapter : adapters) {
            for (String type : adapter.supportedTypes()) {
                adapterMap.put(type.toUpperCase(), adapter);
                log.info("[ProviderAdapterFactory] Registered adapter for type: {}", type);
            }
        }
    }

    /**
     * 获取指定类型的 Adapter。
     *
     * @param provider 提供商实体（用于获取 type）
     * @return 对应的 Adapter
     * @throws IllegalArgumentException 不支持的类型
     */
    public ProviderAdapter getAdapter(Provider provider) {
        return getAdapter(provider.getType());
    }

    /**
     * 获取指定类型的 Adapter。
     *
     * @param type 提供商类型字符串
     * @return 对应的 Adapter
     * @throws IllegalArgumentException 不支持的类型
     */
    public ProviderAdapter getAdapter(String type) {
        ProviderAdapter adapter = adapterMap.get(type.toUpperCase());
        if (adapter == null) {
            throw new BizException(ErrorCode.PROVIDER_TYPE_UNSUPPORTED);
        }
        return adapter;
    }

    /**
     * 测试指定提供商的连通性。
     */
    public ConnectionTestVO testConnection(Provider provider, OkHttpClient httpClient) {
        return getAdapter(provider).testConnection(provider, httpClient);
    }

    /**
     * 调用提供商的文本向量化接口。
     *
     * @param texts    文本列表
     * @param modelId  模型 ID
     * @param provider 提供商实体
     * @return 向量列表，顺序与输入文本一致
     */
    public List<float[]> embed(List<String> texts, String modelId, Provider provider) {
        return getAdapter(provider).embed(texts, modelId, provider);
    }
}
