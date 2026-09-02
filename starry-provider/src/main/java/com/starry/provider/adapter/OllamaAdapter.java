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
 * Ollama 适配器。
 * 认证方式：无，模型列表接口：GET /api/tags，模型数组：response.models
 */
@Slf4j
@Component
public class OllamaAdapter implements ProviderAdapter {

    private static final String CHAT_PATH = "/api/chat";

    @Autowired
    LlmHttpClient llmHttpClient;
    @Autowired
    ObjectMapper objectMapper;

    @Override
    public List<String> supportedTypes() {
        return List.of("OLLAMA");
    }

    @Override
    public ConnectionTestVO testConnection(Provider provider, OkHttpClient shortTimeoutClient) {
        long start = System.currentTimeMillis();
        try {
            String url = buildUrl(provider.getBaseUrl(), "/api/tags");

            Map<String, String> headers = Map.of("Content-Type", "application/json");

            String response = llmHttpClient.get(url, headers, shortTimeoutClient);
            long latency = System.currentTimeMillis() - start;

            List<ModelConfig> modelList = parseModels(response);
            int modelCount = modelList.size();
            return ConnectionTestVO.success(latency, modelCount, modelList);

        } catch (Exception e) {
            log.warn("[ConnectionTest] Ollama test failed for provider {}: {}",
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

    private List<ModelConfig> parseModels(String response) {
        List<ModelConfig> result = new ArrayList<>();
        try {
            JsonNode root = objectMapper.readTree(response);
            JsonNode models = root.get("models");
            if (models != null && models.isArray()) {
                for (JsonNode node : models) {
                    ModelConfig mc = new ModelConfig();
                    String name = node.path("name").asText();
                    mc.setName(name);
                    mc.setModelId(name);
                    mc.setContextSize(0);
                    mc.setEnabled(1);
                    result.add(mc);
                }
            }
        } catch (Exception e) {
            log.warn("[ConnectionTest] Ollama failed to parse models: {}", e.getMessage());
        }
        return result;
    }

    @Override
    public List<ModelConfig> listModels(Provider provider, OkHttpClient shortTimeoutClient) {
        try {
            String url = buildUrl(provider.getBaseUrl(), "/api/tags");
            Map<String, String> headers = Map.of("Content-Type", "application/json");
            String response = llmHttpClient.get(url, headers, shortTimeoutClient);
            return parseModels(response);
        } catch (Exception e) {
            log.warn("[listModels] Ollama failed for provider {}: {}", provider.getName(), e.getMessage());
            return List.of();
        }
    }

    // ── Chat 接口实现 ─────────────────────────────────────────

    @Override
    public ChatResponse chat(ChatRequest request, Provider provider) {
        String url = buildUrl(provider.getBaseUrl(), CHAT_PATH);
        String body = buildChatBody(request, false);
        Map<String, String> headers = Map.of("Content-Type", "application/json");

        String response = llmHttpClient.post(url, headers, body);
        return parseChatResponse(response);
    }

    @Override
    public void streamChat(ChatRequest request, Provider provider,
                          BiConsumer<String, ChatResponse> onChunk) {
        String url = buildUrl(provider.getBaseUrl(), CHAT_PATH);
        String body = buildChatBody(request, true);
        Map<String, String> headers = Map.of("Content-Type", "application/json");

        StringBuilder fullContent = new StringBuilder();
        int[] completionTokens = {0};
        // 是否已收到流结束标记（done=true）：LlmHttpClient 读到 EOF 后还会再回调一次 null，
        // 用该标志避免结束回调触发两次
        boolean[] ended = {false};

        llmHttpClient.stream(url, headers, body, line -> {
            if (line == null) {
                // EOF 兜底：流读完但未收到 done=true（流被截断），仅此时补一次结束回调
                if (ended[0]) {
                    return;
                }
                onChunk.accept(null, ChatResponse.of(fullContent.toString(),
                        ChatResponse.FinishReason.ERROR, completionTokens[0]));
                return;
            }
            ParseResult r = parseStreamLine(line);
            if (r == null) {
                return;
            }
            if (r.done) {
                // 流正常结束，finalResponse 含精确统计
                ended[0] = true;
                if (r.completionTokens > 0) {
                    completionTokens[0] = r.completionTokens;
                }
                onChunk.accept(null, ChatResponse.of(fullContent.toString(),
                        ChatResponse.FinishReason.STOP, completionTokens[0]));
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

    private record ParseResult(String content, boolean done, int completionTokens) {}

    private String buildChatBody(ChatRequest request, boolean stream) {
        StringBuilder sb = new StringBuilder();
        sb.append("{");
        sb.append("\"model\":\"").append(request.modelId()).append("\",");
        sb.append("\"messages\":[");
        for (int i = 0; i < request.messages().size(); i++) {
            ChatRequest.Message msg = request.messages().get(i);
            if (i > 0) sb.append(",");
            sb.append("{\"role\":\"").append(msg.role()).append("\",");
            sb.append("\"content\":\"").append(escapeJson(msg.content())).append("\"}");
        }
        sb.append("]");
        if (request.temperature() != null) {
            sb.append(",\"temperature\":").append(request.temperature());
        }
        if (request.maxTokens() != null) {
            sb.append(",\"options\":{\"num_predict\":").append(request.maxTokens()).append("}");
        }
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
            String content = root.path("message").path("content").asText("");
            boolean done = root.path("done").asBoolean(false);
            int tokens = root.path("eval_count").asInt(0);

            ChatResponse.FinishReason reason = done
                    ? ChatResponse.FinishReason.STOP
                    : ChatResponse.FinishReason.LENGTH;

            return ChatResponse.of(content, reason, tokens);
        } catch (Exception e) {
            log.error("[Ollama] failed to parse chat response: {}", e.getMessage());
            return ChatResponse.error("解析响应失败: " + e.getMessage());
        }
    }

    private ParseResult parseStreamLine(String line) {
        try {
            JsonNode node = objectMapper.readTree(line);
            JsonNode msg = node.path("message");
            if (msg.isMissingNode()) {
                return null;
            }
            int tokens = node.path("eval_count").asInt(0);
            boolean done = node.path("done").asBoolean(false);
            String content = msg.path("content").asText(null);
            return new ParseResult(content, done, tokens);
        } catch (Exception e) {
            log.warn("[Ollama] stream parse error: {} | line: {}", e.getMessage(), line);
            return null;
        }
    }
}
