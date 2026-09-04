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
 * OpenAI / OpenAI Compatible 适配器。
 * 认证方式：Bearer Token，模型列表接口：GET /v1/models，模型数组：response.data
 */
@Slf4j
@Component
public class OpenAiAdapter implements ProviderAdapter {

    private static final String CHAT_PATH = "/v1/chat/completions";

    @Autowired
    LlmHttpClient llmHttpClient;
    @Autowired
    ObjectMapper objectMapper;

    @Override
    public List<String> supportedTypes() {
        return List.of("OPENAI");
    }

    @Override
    public ConnectionTestVO testConnection(Provider provider, OkHttpClient shortTimeoutClient) {
        long start = System.currentTimeMillis();
        try {
            String url = buildUrl(provider.getBaseUrl(), "/v1/models");

            Map<String, String> headers = Map.of(
                    "Authorization", "Bearer " + getApiKey(provider),
                    "Content-Type", "application/json"
            );

            String response = llmHttpClient.get(url, headers, shortTimeoutClient);
            long latency = System.currentTimeMillis() - start;

            List<ModelConfig> modelList = parseModels(response);
            int modelCount = modelList.size();
            return ConnectionTestVO.success(latency, modelCount, modelList);

        } catch (Exception e) {
            log.warn("[ConnectionTest] OpenAI test failed for provider {}: {}",
                    provider.getName(), e.getMessage());
            return ConnectionTestVO.failure(e.getMessage());
        }
    }

    protected String buildUrl(String baseUrl, String path) {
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

    private int parseModelCount(String response) {
        try {
            JsonNode root = objectMapper.readTree(response);
            JsonNode data = root.get("data");
            return data != null && data.isArray() ? data.size() : 0;
        } catch (Exception e) {
            log.warn("[ConnectionTest] OpenAI failed to parse model count: {}", e.getMessage());
            return 0;
        }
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
            log.warn("[ConnectionTest] OpenAI failed to parse models: {}", e.getMessage());
        }
        return result;
    }

    @Override
    public List<ModelConfig> listModels(Provider provider, OkHttpClient shortTimeoutClient) {
        try {
            String url = buildUrl(provider.getBaseUrl(), "/v1/models");
            Map<String, String> headers = Map.of(
                    "Authorization", "Bearer " + getApiKey(provider),
                    "Content-Type", "application/json"
            );
            String response = llmHttpClient.get(url, headers, shortTimeoutClient);
            return parseModels(response);
        } catch (Exception e) {
            log.warn("[listModels] OpenAI failed for provider {}: {}", provider.getName(), e.getMessage());
            return List.of();
        }
    }

    // ── Chat 接口实现 ─────────────────────────────────────────

    @Override
    public ChatResponse chat(ChatRequest request, Provider provider) {
        String url = buildUrl(provider.getBaseUrl(), CHAT_PATH);
        String body = buildChatBody(request, false);
        log.info("历史对话:{}",body);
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
        // 是否已收到流结束标记（[DONE]）：LlmHttpClient 读到 EOF 后还会再回调一次 null，
        // 用该标志避免结束回调触发两次
        boolean[] ended = {false};

        llmHttpClient.stream(url, headers, body, line -> {
            if (line == null) {
                // EOF 兜底：流读完但未收到 [DONE]（流被截断），仅此时补一次结束回调
                if (ended[0]) {
                    return;
                }
                onChunk.accept(null, ChatResponse.of(fullContent.toString(), finishReason[0], completionTokens[0]));
                return;
            }
            // 解析 SSE data 行
            ParseResult r = parseStreamLine(line);
            if (r == null) {
                return;
            }
            if (r.isEnd()) {
                // [DONE] 行：流正常结束，用累积的 usage 更新 token 计数
                ended[0] = true;
                if (r.completionTokens > 0) {
                    completionTokens[0] = r.completionTokens;
                }
                onChunk.accept(null, ChatResponse.of(fullContent.toString(), finishReason[0], completionTokens[0]));
                return;
            }
            if (r.content != null && !r.content.isEmpty()) {
                fullContent.append(r.content);
                onChunk.accept(r.content, null);
            }
            if (r.finishReason != null) {
                finishReason[0] = r.finishReason;
            }
            if (r.completionTokens > 0) {
                completionTokens[0] = r.completionTokens;
            }
        });
    }

    private record ParseResult(String content, ChatResponse.FinishReason finishReason,
                               int completionTokens, boolean isEnd) {
        static ParseResult delta(String content) {
            return new ParseResult(content, null, 0, false);
        }
        static ParseResult end() {
            return new ParseResult(null, null, 0, true);
        }
    }

    /**
     * 解析一行 SSE data 行，返回解析结果。
     * 返回 null 表示跳过此行。
     */
    private ParseResult parseStreamLine(String line) {
        if (!line.startsWith("data:")) {
            return null;
        }
        String json = line.substring(5).trim();
        if (json.isEmpty() || "[DONE]".equals(json)) {
            return ParseResult.end();
        }
        try {
            JsonNode node = objectMapper.readTree(json);
            // 处理 usage 统计块（无 delta 内容）
            JsonNode usage = node.path("usage");
            int usageTokens = 0;
            if (!usage.isMissingNode()) {
                usageTokens = usage.path("completion_tokens").asInt(0);
            }
            // 处理 delta 块
            JsonNode delta = node.path("choices").path(0).path("delta").path("content");
            if (!delta.isMissingNode()) {
                String content = delta.asText();
                ChatResponse.FinishReason fr = null;
                String finish = node.path("choices").path(0).path("finish_reason").asText(null);
                if (finish != null && !finish.isEmpty() && !"null".equals(finish)) {
                    fr = "length".equals(finish)
                            ? ChatResponse.FinishReason.LENGTH
                            : ChatResponse.FinishReason.STOP;
                }
                return new ParseResult(content, fr, usageTokens, false);
            }
            // 有 usage 但无 delta 的统计块
            if (usageTokens > 0) {
                return new ParseResult(null, null, usageTokens, false);
            }
            return null;
        } catch (Exception e) {
            log.warn("[OpenAI] stream parse error: {} | line: {}", e.getMessage(), line);
            return null;
        }
    }

    protected Map<String, String> authHeaders(Provider provider) {
        return Map.of(
                "Authorization", "Bearer " + getApiKey(provider),
                "Content-Type", "application/json"
        );
    }

    private String buildChatBody(ChatRequest request, boolean stream) {
        StringBuilder sb = new StringBuilder();
        sb.append("{");
        sb.append("\"model\":\"").append(escapeJson(request.modelId())).append("\",");
        sb.append("\"messages\":[");
        for (int i = 0; i < request.messages().size(); i++) {
            ChatRequest.Message msg = request.messages().get(i);
            if (i > 0) sb.append(",");
            appendMessageJson(sb, msg);
        }
        sb.append("]");
        if (request.temperature() != null) {
            sb.append(",\"temperature\":").append(request.temperature());
        }
        if (request.maxTokens() != null) {
            sb.append(",\"max_tokens\":").append(request.maxTokens());
        } else {
            // OpenAI 不传 maxTokens 时默认不限制
        }
        if (request.tools() != null && !request.tools().isEmpty()) {
            sb.append(",\"tools\":[");
            for (int i = 0; i < request.tools().size(); i++) {
                ChatRequest.Tool tool = request.tools().get(i);
                if (i > 0) sb.append(",");
                sb.append("{\"type\":\"function\",\"function\":{");
                sb.append("\"name\":\"").append(escapeJson(tool.name())).append("\",");
                sb.append("\"description\":\"").append(escapeJson(tool.description())).append("\",");
                sb.append("\"parameters\":").append(writeJson(tool.inputSchema()));
                sb.append("}}");
            }
            sb.append("]");
        }
        if (stream) {
            sb.append(",\"stream\":true");
        }
        // minimax不返回think
        sb.append(",\"thinking\": {\n" +
                "    \"type\": \"disabled\"\n" +
                "  }");
        sb.append("}");
        return sb.toString();
    }

    /**
     * 序列化单条消息。支持三种形态：
     * <ul>
     *   <li>assistant 携带 toolCalls：content 可空，附 tool_calls 数组</li>
     *   <li>role=tool：附 tool_call_id 关联工具调用</li>
     *   <li>普通消息：只有 role + content</li>
     * </ul>
     */
    private void appendMessageJson(StringBuilder sb, ChatRequest.Message msg) {
        sb.append("{\"role\":\"").append(escapeJson(msg.role())).append("\"");
        if (msg.toolCalls() != null && !msg.toolCalls().isEmpty()) {
            sb.append(",\"content\":")
                    .append(msg.content() != null ? "\"" + escapeJson(msg.content()) + "\"" : "null");
            sb.append(",\"tool_calls\":[");
            for (int i = 0; i < msg.toolCalls().size(); i++) {
                ChatRequest.ToolCall tc = msg.toolCalls().get(i);
                if (i > 0) sb.append(",");
                sb.append("{\"id\":\"").append(escapeJson(tc.id())).append("\",");
                sb.append("\"type\":\"function\",");
                sb.append("\"function\":{\"name\":\"").append(escapeJson(tc.name())).append("\",");
                sb.append("\"arguments\":\"").append(escapeJson(tc.arguments() != null ? tc.arguments() : "{}"))
                        .append("\"}}");
            }
            sb.append("]");
        } else if ("tool".equals(msg.role())) {
            sb.append(",\"tool_call_id\":\"").append(escapeJson(msg.toolCallId())).append("\"");
            sb.append(",\"content\":\"").append(escapeJson(msg.content())).append("\"");
        } else {
            sb.append(",\"content\":\"").append(escapeJson(msg.content())).append("\"");
        }
        sb.append("}");
    }

    /**
     * 用 ObjectMapper 序列化 JSON 结构（工具入参 schema 等），失败时返回 "{}"。
     */
    protected String writeJson(Object value) {
        if (value == null) {
            return "{}";
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            log.warn("[OpenAI] json serialize failed: {}", e.getMessage());
            return "{}";
        }
    }

    protected String escapeJson(String s) {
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
            JsonNode choice = root.path("choices").path(0);
            JsonNode message = choice.path("message");
            String content = message.path("content").asText("");
            String finish = choice.path("finish_reason").asText("stop");
            int tokens = root.path("usage").path("completion_tokens").asInt(0);

            ChatResponse.FinishReason reason;
            if ("length".equals(finish)) {
                reason = ChatResponse.FinishReason.LENGTH;
            } else if ("tool_calls".equals(finish)) {
                reason = ChatResponse.FinishReason.TOOL_CALLS;
            } else {
                reason = ChatResponse.FinishReason.STOP;
            }

            ChatResponse.Builder builder = ChatResponse.builder()
                    .content(content)
                    .finishReason(reason)
                    .completionTokens(tokens);
            if (reason == ChatResponse.FinishReason.TOOL_CALLS) {
                builder.toolCalls(parseToolCalls(message.path("tool_calls")));
            }
            return builder.build();
        } catch (Exception e) {
            log.error("[OpenAI] failed to parse chat response: {}", e.getMessage());
            return ChatResponse.error("解析响应失败: " + e.getMessage());
        }
    }

    /**
     * 解析 OpenAI tool_calls 数组：id + function.name + function.arguments（JSON 字符串）。
     */
    private List<ChatRequest.ToolCall> parseToolCalls(JsonNode toolCallsNode) {
        List<ChatRequest.ToolCall> result = new ArrayList<>();
        if (toolCallsNode == null || !toolCallsNode.isArray()) {
            return result;
        }
        for (JsonNode node : toolCallsNode) {
            JsonNode fn = node.path("function");
            result.add(new ChatRequest.ToolCall(
                    node.path("id").asText(""),
                    fn.path("name").asText(""),
                    fn.path("arguments").asText("{}")
            ));
        }
        return result;
    }

    /**
     * 解析流式 chunk，返回 delta 文本。
     * 返回 null 表示不是有效的 content 行（可能被跳过或已处理）。
     */
    private String parseStreamChunk(String line, int[] completionTokens, ChatResponse.FinishReason[] finishReason) {
        // 行格式：data: {"id":"...","choices":[{"delta":{"content":"..."},"finish_reason":null}]}
        if (!line.startsWith("data:") && !line.startsWith("data:")) {
            return null;
        }
        String json = line.substring(5).trim();
        if (json.isEmpty() || "[DONE]".equals(json)) {
            return null;
        }
        try {
            JsonNode node = objectMapper.readTree(json);
            JsonNode delta = node.path("choices").path(0).path("delta").path("content");
            if (delta.isMissingNode()) {
                return null;
            }
            // 累加 token 计数（近似值，每个 delta 片段当作一个 token）
            completionTokens[0]++;

            String finish = node.path("choices").path(0).path("finish_reason").asText(null);
            if (finish != null && !finish.isEmpty() && !finish.equals("null")) {
                finishReason[0] = "length".equals(finish)
                        ? ChatResponse.FinishReason.LENGTH
                        : ChatResponse.FinishReason.STOP;
            }

            return delta.asText();
        } catch (Exception e) {
            log.warn("[OpenAI] stream parse error: {} | line: {}", e.getMessage(), line);
            return null;
        }
    }

    // ── Embedding 接口实现 ────────────────────────────────────

    protected static final String EMBED_PATH = "/v1/embeddings";

    @Override
    public List<float[]> embed(List<String> texts, String modelId, Provider provider) {
        String url = buildUrl(provider.getBaseUrl(), EMBED_PATH);
        String body = buildEmbedBody(texts, modelId);
        Map<String, String> headers = authHeaders(provider);

        String response = llmHttpClient.post(url, headers, body);
        return parseEmbedResponse(response, texts.size());
    }

    private String buildEmbedBody(List<String> texts, String modelId) {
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

    protected List<float[]> parseEmbedResponse(String response, int inputSize) {
        List<float[]> result = new ArrayList<>();
        try {
            JsonNode root = objectMapper.readTree(response);
            JsonNode data = root.path("data");
            if (data == null || !data.isArray()) {
                throw new RuntimeException("embedding 响应中缺少 data 字段");
            }

            // 按 index 字段排序，确保顺序与输入文本一致
            List<JsonNode> sorted = new ArrayList<>();
            data.forEach(sorted::add);
            sorted.sort((a, b) -> Integer.compare(
                    a.path("index").asInt(0),
                    b.path("index").asInt(0)
            ));

            for (JsonNode node : sorted) {
                JsonNode embedding = node.path("embedding");
                if (embedding == null || !embedding.isArray()) {
                    throw new RuntimeException("embedding 响应中缺少 embedding 向量数组");
                }
                float[] vec = new float[embedding.size()];
                for (int i = 0; i < embedding.size(); i++) {
                    vec[i] = (float) embedding.get(i).asDouble();
                }
                result.add(vec);
            }
        } catch (Exception e) {
            log.error("[OpenAI] failed to parse embed response: {}", e.getMessage());
            throw new RuntimeException("解析 embedding 响应失败: " + e.getMessage(), e);
        }
        return result;
    }
}
