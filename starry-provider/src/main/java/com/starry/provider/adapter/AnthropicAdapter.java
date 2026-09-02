package com.starry.provider.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.starry.common.dto.ChatRequest;
import com.starry.common.dto.ChatResponse;
import com.starry.common.http.LlmHttpClient;
import com.starry.provider.dto.ConnectionTestVO;
import com.starry.provider.entity.ModelConfig;
import com.starry.provider.entity.Provider;
import lombok.extern.slf4j.Slf4j;
import okhttp3.OkHttpClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * Anthropic 适配器。
 * 认证方式：x-api-key + anthropic-version
 * Chat 接口：POST /v1/messages（流式需加 "stream":true）
 */
@Slf4j
@Component
public class AnthropicAdapter implements ProviderAdapter {

    private static final String CHAT_PATH = "/v1/messages";
    private static final int DEFAULT_MAX_TOKENS = 4096;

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
            String url = buildUrl(provider.getBaseUrl(), "/v1/models");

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
            String url = buildUrl(provider.getBaseUrl(), "/v1/models");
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

    // ── Chat 接口实现 ─────────────────────────────────────────

    @Override
    public ChatResponse chat(ChatRequest request, Provider provider) {
        String url = buildUrl(provider.getBaseUrl(), CHAT_PATH);
        String body = buildChatBody(request, false);
        Map<String, String> headers = authHeaders(provider);

        String response = llmHttpClient.post(url, headers, body);
        return parseChatResponse(response);
    }

    @Override
    public void streamChat(ChatRequest request, Provider provider,
                          BiConsumer<String, ChatResponse> onChunk) {
        String url = buildUrl(provider.getBaseUrl(), CHAT_PATH);
        String body = buildChatBody(request, true);
        Map<String, String> headers = authHeaders(provider);

        StringBuilder fullContent = new StringBuilder();
        ChatResponse.FinishReason[] finishReason = {ChatResponse.FinishReason.STOP};
        int[] completionTokens = {0};
        // 是否已收到流结束标记（message_stop）：LlmHttpClient 读到 EOF 后还会再回调一次 null，
        // 用该标志避免结束回调触发两次
        boolean[] ended = {false};

        llmHttpClient.stream(url, headers, body, line -> {
            if (line == null) {
                // EOF 兜底：流读完但未收到 message_stop（流被截断），仅此时补一次结束回调
                if (ended[0]) {
                    return;
                }
                onChunk.accept(null, ChatResponse.of(fullContent.toString(), finishReason[0], completionTokens[0]));
                return;
            }
            ParseResult r = parseStreamLine(line);
            if (r == null) {
                return;
            }
            if (r.isEnd) {
                ended[0] = true;
                if (r.completionTokens > 0) {
                    completionTokens[0] = r.completionTokens;
                }
                if (r.finishReason != null) {
                    finishReason[0] = r.finishReason;
                }
                onChunk.accept(null, ChatResponse.of(fullContent.toString(), finishReason[0], completionTokens[0]));
                return;
            }
            if (r.content != null && !r.content.isEmpty()) {
                fullContent.append(r.content);
                onChunk.accept(r.content, null);
            }
            if (r.completionTokens > 0) {
                completionTokens[0] = r.completionTokens;
            }
        });
    }

    private record ParseResult(String content, ChatResponse.FinishReason finishReason,
                               int completionTokens, boolean isEnd) {}

    private Map<String, String> authHeaders(Provider provider) {
        return Map.of(
                "x-api-key", getApiKey(provider),
                "anthropic-version", "2023-06-01",
                "Content-Type", "application/json"
        );
    }

    private String buildChatBody(ChatRequest request, boolean stream) {
        StringBuilder sb = new StringBuilder();
        sb.append("{");
        sb.append("\"model\":\"").append(request.modelId()).append("\",");
        sb.append("\"messages\":[");
        for (int i = 0; i < request.messages().size(); i++) {
            ChatRequest.Message msg = request.messages().get(i);
            if (i > 0) sb.append(",");
            sb.append("{\"role\":\"").append(escapeJson(msg.role())).append("\",");
            sb.append("\"content\":\"").append(escapeJson(msg.content())).append("\"}");
        }
        sb.append("]");
        if (request.temperature() != null) {
            sb.append(",\"temperature\":").append(request.temperature());
        }
        // Anthropic max_tokens 必填，null 时使用默认值
        int maxTokens = request.maxTokens() != null ? request.maxTokens() : DEFAULT_MAX_TOKENS;
        sb.append(",\"max_tokens\":").append(maxTokens);
        if (stream) {
            sb.append(",\"stream\":true");
        }
        sb.append("}");
        return sb.toString();
    }

    private String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    private ChatResponse parseChatResponse(String response) {
        try {
            JsonNode root = objectMapper.readTree(response);
            String content = root.path("content").path(0).path("text").asText("");
            String stopReason = root.path("stop_reason").asText("end_turn");
            int tokens = root.path("usage").path("output_tokens").asInt(0);

            ChatResponse.FinishReason reason = mapFinishReason(stopReason);
            return ChatResponse.of(content, reason, tokens);
        } catch (Exception e) {
            log.error("[Anthropic] failed to parse chat response: {}", e.getMessage());
            return ChatResponse.error("解析响应失败: " + e.getMessage());
        }
    }

    /**
     * 解析 Anthropic SSE 流式块。
     * Anthropic 事件流有两类行：
     * <ul>
     *   <li>event: content_block_delta  →  后续 data 行包含 delta.text</li>
     *   <li>event: message_stop        →  流结束，后续无 data 行</li>
     * </ul>
     * 为简化实现，直接在 data 行中解析 type=content_block_delta 的 text 字段，
     * 忽略 event 行（因为同一次 HTTP 响应中顺序固定）。
     */
    private ParseResult parseStreamLine(String line) {
        if (!line.startsWith("data:")) {
            return null;
        }
        String json = line.substring(5).trim();
        if (json.isEmpty()) {
            return null;
        }
        try {
            JsonNode node = objectMapper.readTree(json);
            String type = node.path("type").asText(null);

            if ("content_block_delta".equals(type)) {
                int tokens = 1; // 每个 delta 片段算 1 token
                String content = node.path("delta").path("text").asText(null);
                return new ParseResult(content, null, tokens, false);
            }
            if ("message_stop".equals(type)) {
                int tokens = 0;
                JsonNode usage = node.path("usage");
                if (!usage.isMissingNode()) {
                    tokens = usage.path("output_tokens").asInt(0);
                }
                return new ParseResult(null, ChatResponse.FinishReason.STOP, tokens, true);
            }
            return null;
        } catch (Exception e) {
            log.warn("[Anthropic] stream parse error: {} | line: {}", e.getMessage(), line);
            return null;
        }
    }

    private ChatResponse.FinishReason mapFinishReason(String stopReason) {
        if ("max_tokens".equals(stopReason) || "length".equals(stopReason)) {
            return ChatResponse.FinishReason.LENGTH;
        }
        return ChatResponse.FinishReason.STOP;
    }
}
