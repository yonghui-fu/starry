package com.starry.provider.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import com.starry.provider.entity.Provider;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * OpenAI Compatible 适配器，继承 OpenAiAdapter。
 * <p>
 * 根据 baseUrl 精准匹配厂商，调用对应的 embedding 接口参数：
 * - MiniMax（api.minimax.chat / api.minimaxi.com）：使用 texts + type 参数
 * - 其他厂商：使用 OpenAI 标准 input 参数
 * <p>
 * 其他方法（Chat、StreamChat、listModels 等）保持与 OpenAiAdapter 一致。
 */
@Slf4j
@Component
public class OpenCompatibleAdapter extends OpenAiAdapter {

    private static final String DEFAULT_TYPE = "db";
    private static final String MINIMAX_HOST = "https://api.minimaxi.com";

    @Override
    public List<String> supportedTypes() {
        return List.of("OPENAI_COMPATIBLE");
    }

    /**
     * 重写 Embedding 方法，根据 baseUrl 判断调用格式：
     * - MiniMax：{"model":"xxx","texts":["text1","text2"],"type":"db"}
     * - 其他：{"model":"xxx","input":["text1","text2"]}
     */
    @Override
    public List<float[]> embed(List<String> texts, String modelId, Provider provider) {
        String url = buildUrl(provider.getBaseUrl(), EMBED_PATH);
        String body = isMiniMax(provider.getBaseUrl())
                ? buildMiniMaxEmbedBody(texts, modelId)
                : buildOpenAiEmbedBody(texts, modelId);
        Map<String, String> headers = authHeaders(provider);

        String response = llmHttpClient.post(url, headers, body);
        return parseEmbedResponse(response, texts.size());
    }

    private boolean isMiniMax(String baseUrl) {
        return baseUrl != null && baseUrl.contains(MINIMAX_HOST);
    }

    /**
     * 重写解析方法，根据 baseUrl 判断响应格式：
     * - MiniMax：{"vectors":[[...], [...]],"base_resp":{...}}
     * - 其他：{"data":[{index, embedding}, ...]}
     */
    @Override
    protected List<float[]> parseEmbedResponse(String response, int inputSize) {
        if (response != null && response.contains("\"vectors\"")) {
            return parseMiniMaxResponse(response);
        }
        return super.parseEmbedResponse(response, inputSize);
    }

    private List<float[]> parseMiniMaxResponse(String response) {
        try {
            JsonNode root = objectMapper.readTree(response);

            // 检查业务状态码
            JsonNode baseResp = root.path("base_resp");
            if (!baseResp.isMissingNode()) {
                int statusCode = baseResp.path("status_code").asInt(-1);
                if (statusCode != 0) {
                    String msg = baseResp.path("status_msg").asText("unknown error");
                    throw new RuntimeException("MiniMax embedding failed: " + msg);
                }
            }

            JsonNode vectors = root.path("vectors");
            if (vectors == null || !vectors.isArray()) {
                throw new RuntimeException("embedding 响应中缺少 vectors 字段");
            }

            List<float[]> result = new ArrayList<>();
            for (JsonNode vecNode : vectors) {
                if (!vecNode.isArray()) {
                    throw new RuntimeException("embedding 向量格式错误，期望数组");
                }
                float[] vec = new float[vecNode.size()];
                for (int i = 0; i < vecNode.size(); i++) {
                    vec[i] = (float) vecNode.get(i).asDouble();
                }
                result.add(vec);
            }
            return result;
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            log.error("[MiniMax] failed to parse embed response: {}", e.getMessage());
            throw new RuntimeException("解析 embedding 响应失败: " + e.getMessage(), e);
        }
    }

    private String buildMiniMaxEmbedBody(List<String> texts, String modelId) {
        StringBuilder sb = new StringBuilder();
        //minimax的embeddings接口使用固定的embo-01进行解析
        sb.append("{\"model\":\"").append(escapeJson("embo-01")).append("\",");
        sb.append("\"texts\":[");
        for (int i = 0; i < texts.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append("\"").append(escapeJson(texts.get(i))).append("\"");
        }
        sb.append("],");
        sb.append("\"type\":\"").append(DEFAULT_TYPE).append("\"");
        sb.append("}");
        return sb.toString();
    }

    private String buildOpenAiEmbedBody(List<String> texts, String modelId) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"model\":\"").append(escapeJson(modelId)).append("\",");
        sb.append("\"input\":[");
        for (int i = 0; i < texts.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append("\"").append(escapeJson(texts.get(i))).append("\"");
        }
        sb.append("]}");
        return sb.toString();
    }
}
