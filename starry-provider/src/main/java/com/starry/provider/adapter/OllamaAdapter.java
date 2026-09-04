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
            appendMessageJson(sb, msg);
        }
        sb.append("]");
        if (request.temperature() != null) {
            sb.append(",\"temperature\":").append(request.temperature());
        }
        if (request.maxTokens() != null) {
            sb.append(",\"options\":{\"num_predict\":").append(request.maxTokens()).append("}");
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
        sb.append("}");
        return sb.toString();
    }

    /**
     * 序列化单条消息。工具调用相关的两种特殊形态：
     * <ul>
     *   <li>assistant 携带 toolCalls：arguments 是对象而非字符串</li>
     *   <li>role=tool：用 tool_name 关联工具调用（Ollama 工具调用无 id）</li>
     * </ul>
     */
    private void appendMessageJson(StringBuilder sb, ChatRequest.Message msg) {
        sb.append("{\"role\":\"").append(escapeJson(msg.role())).append("\"");
        if (msg.toolCalls() != null && !msg.toolCalls().isEmpty()) {
            sb.append(",\"content\":\"").append(escapeJson(msg.content() != null ? msg.content() : "")).append("\"");
            sb.append(",\"tool_calls\":[");
            for (int i = 0; i < msg.toolCalls().size(); i++) {
                ChatRequest.ToolCall tc = msg.toolCalls().get(i);
                if (i > 0) sb.append(",");
                sb.append("{\"function\":{\"name\":\"").append(escapeJson(tc.name())).append("\",");
                sb.append("\"arguments\":").append(parseJsonObject(tc.arguments()));
                sb.append("}}");
            }
            sb.append("]");
        } else if ("tool".equals(msg.role())) {
            // Ollama 用 tool_name 关联工具结果，内部用工具名作为 toolCallId
            sb.append(",\"tool_name\":\"").append(escapeJson(msg.toolCallId())).append("\"");
            sb.append(",\"content\":\"").append(escapeJson(msg.content())).append("\"");
        } else {
            sb.append(",\"content\":\"").append(escapeJson(msg.content())).append("\"");
        }
        sb.append("}");
    }

    /**
     * 把 arguments JSON 字符串解析为 JSON 对象（Ollama 要求对象格式），失败时返回 "{}"。
     */
    private String parseJsonObject(String arguments) {
        if (arguments == null || arguments.isBlank()) {
            return "{}";
        }
        try {
            return objectMapper.writeValueAsString(objectMapper.readTree(arguments));
        } catch (Exception e) {
            log.warn("[Ollama] arguments parse failed: {}", e.getMessage());
            return "{}";
        }
    }

    /**
     * 用 ObjectMapper 序列化 JSON 结构（工具入参 schema 等），失败时返回 "{}"。
     */
    private String writeJson(Object value) {
        if (value == null) {
            return "{}";
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            log.warn("[Ollama] json serialize failed: {}", e.getMessage());
            return "{}";
        }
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
            JsonNode message = root.path("message");
            String content = message.path("content").asText("");
            boolean done = root.path("done").asBoolean(false);
            int tokens = root.path("eval_count").asInt(0);

            // Ollama 工具调用通过 message.tool_calls 判断（done_reason 仍为 stop）
            List<ChatRequest.ToolCall> toolCalls = parseToolCalls(message.path("tool_calls"));

            ChatResponse.FinishReason reason;
            if (!toolCalls.isEmpty()) {
                reason = ChatResponse.FinishReason.TOOL_CALLS;
            } else {
                reason = done
                        ? ChatResponse.FinishReason.STOP
                        : ChatResponse.FinishReason.LENGTH;
            }

            ChatResponse.Builder builder = ChatResponse.builder()
                    .content(content)
                    .finishReason(reason)
                    .completionTokens(tokens);
            if (reason == ChatResponse.FinishReason.TOOL_CALLS) {
                builder.toolCalls(toolCalls);
            }
            return builder.build();
        } catch (Exception e) {
            log.error("[Ollama] failed to parse chat response: {}", e.getMessage());
            return ChatResponse.error("解析响应失败: " + e.getMessage());
        }
    }

    /**
     * 解析 Ollama tool_calls 数组。Ollama 工具调用无 id，
     * 用工具名代替 id（工具结果消息按 tool_name 关联）。
     */
    private List<ChatRequest.ToolCall> parseToolCalls(JsonNode toolCallsNode) {
        List<ChatRequest.ToolCall> result = new ArrayList<>();
        if (toolCallsNode == null || !toolCallsNode.isArray()) {
            return result;
        }
        for (JsonNode node : toolCallsNode) {
            JsonNode fn = node.path("function");
            String name = fn.path("name").asText("");
            JsonNode arguments = fn.path("arguments");
            String argumentsJson;
            if (arguments.isMissingNode() || arguments.isNull()) {
                argumentsJson = "{}";
            } else if (arguments.isTextual()) {
                argumentsJson = arguments.asText();
            } else {
                argumentsJson = writeJson(arguments);
            }
            result.add(new ChatRequest.ToolCall(name, name, argumentsJson));
        }
        return result;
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
