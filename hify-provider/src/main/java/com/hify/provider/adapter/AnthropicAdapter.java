package com.hify.provider.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hify.common.http.LlmHttpClient;
import com.hify.provider.dto.ConnectionTestVO;
import com.hify.provider.entity.ModelConfig;
import com.hify.provider.entity.Provider;
import lombok.extern.slf4j.Slf4j;
import okhttp3.OkHttpClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Anthropic 适配器。
 * 认证方式：x-api-key + anthropic-version，模型列表接口：GET /v1/models，模型数组：response.data
 */
@Slf4j
@Component
public class AnthropicAdapter implements ProviderAdapter {

    private static final String BASE_PATH = "/v1/models";

    @Autowired
    LlmHttpClient llmHttpClient;
    @Autowired
    ObjectMapper objectMapper;

    @Override
    public List<String> supportedTypes() {
        return List.of("ANTHROPIC");
    }

    @Override
    public ConnectionTestVO testConnection(Provider provider, OkHttpClient shortTimeoutClient) {
        long start = System.currentTimeMillis();
        try {
            String url = buildUrl(provider.getBaseUrl(), BASE_PATH);

            Map<String, String> headers = Map.of(
                    "x-api-key", getApiKey(provider),
                    "anthropic-version", "2023-06-01",
                    "Content-Type", "application/json"
            );

            String response = llmHttpClient.get(url, headers, shortTimeoutClient);
            long latency = System.currentTimeMillis() - start;

            List<ModelConfig> modelList = parseModels(response);
            int modelCount = modelList.size();
            return ConnectionTestVO.success(latency, modelCount, modelList);

        } catch (Exception e) {
            log.warn("[ConnectionTest] Anthropic test failed for provider {}: {}",
                    provider.getName(), e.getMessage());
            return ConnectionTestVO.failure(e.getMessage());
        }
    }

    private String buildUrl(String baseUrl, String path) {
        String base = baseUrl.trim();
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + path;
    }

    private String getApiKey(Provider provider) {
        if (provider.getAuthConfig() == null) {
            return "";
        }
        Object apiKey = provider.getAuthConfig().get("apiKey");
        return apiKey != null ? apiKey.toString() : "";
    }

    private List<ModelConfig> parseModels(String response) {
        List<ModelConfig> result = new ArrayList<>();
        try {
            JsonNode root = objectMapper.readTree(response);
            JsonNode data = root.get("data");
            if (data != null && data.isArray()) {
                for (JsonNode node : data) {
                    ModelConfig mc = new ModelConfig();
                    mc.setName(node.path("id").asText());
                    mc.setModelId(node.path("id").asText());
                    mc.setContextSize(0);
                    mc.setEnabled(1);
                    result.add(mc);
                }
            }
        } catch (Exception e) {
            log.warn("[ConnectionTest] Anthropic failed to parse models: {}", e.getMessage());
        }
        return result;
    }

    @Override
    public List<ModelConfig> listModels(Provider provider, OkHttpClient shortTimeoutClient) {
        try {
            String url = buildUrl(provider.getBaseUrl(), BASE_PATH);
            Map<String, String> headers = Map.of(
                    "x-api-key", getApiKey(provider),
                    "anthropic-version", "2023-06-01",
                    "Content-Type", "application/json"
            );
            String response = llmHttpClient.get(url, headers, shortTimeoutClient);
            return parseModels(response);
        } catch (Exception e) {
            log.warn("[listModels] Anthropic failed for provider {}: {}", provider.getName(), e.getMessage());
            return List.of();
        }
    }
}
