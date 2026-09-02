package com.starry.workflow.config;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 节点配置解析器。
 * 将 JSON 配置解析为对应的 NodeConfig sealed interface 实现类。
 */
@Component
@RequiredArgsConstructor
public class NodeConfigParser {

    private final ObjectMapper objectMapper;

    // ========== Sealed Interface ==========

    /**
     * 节点配置统一接口，所有节点配置都实现此接口。
     * 使用 sealed 限制只有本包内的 record 可以实现。
     */
    public sealed interface NodeConfig permits
            LlmNodeConfig,
            ConditionNodeConfig,
            HttpNodeConfig,
            KnowledgeBaseNodeConfig,
            EndNodeConfig {

        /**
         * 所有节点都有 outputVariable
         */
        String outputVariable();

        /**
         * 将配置转回 Map（用于存储到数据库 JSON 字段）
         */
        Map<String, Object> toMap();
    }

    // ========== Record 实现类 ==========

    /**
     * LLM 节点配置
     */
    public record LlmNodeConfig(
            Long modelConfigId,
            String prompt,
            String outputVariable
    ) implements NodeConfig {
        @Override
        public Map<String, Object> toMap() {
            return Map.of(
                    "modelConfigId", modelConfigId,
                    "prompt", prompt,
                    "outputVariable", outputVariable
            );
        }
    }

    /**
     * 条件分支节点配置
     */
    public record ConditionNodeConfig(
            String expression,
            String outputVariable
    ) implements NodeConfig {
        @Override
        public Map<String, Object> toMap() {
            return Map.of(
                    "expression", expression,
                    "outputVariable", outputVariable
            );
        }
    }

    /**
     * HTTP 节点配置
     */
    public record HttpNodeConfig(
            String url,
            String method,
            Map<String, String> headers,
            String body,
            String outputVariable
    ) implements NodeConfig {
        @Override
        public Map<String, Object> toMap() {
            return Map.of(
                    "url", url,
                    "method", method,
                    "headers", headers != null ? headers : Map.of(),
                    "body", body != null ? body : "",
                    "outputVariable", outputVariable
            );
        }
    }

    /**
     * 知识库检索节点配置
     */
    public record KnowledgeBaseNodeConfig(
            Long knowledgeBaseId,
            String query,
            Integer topK,
            String outputVariable
    ) implements NodeConfig {
        @Override
        public Map<String, Object> toMap() {
            return Map.of(
                    "knowledgeBaseId", knowledgeBaseId,
                    "query", query,
                    "topK", topK,
                    "outputVariable", outputVariable
            );
        }
    }

    /**
     * END 节点配置
     */
    public record EndNodeConfig(
            String outputVariable
    ) implements NodeConfig {
        @Override
        public Map<String, Object> toMap() {
            return Map.of(
                    "outputVariable", outputVariable != null ? outputVariable : ""
            );
        }
    }

    // ========== 解析逻辑 ==========

    /**
     * 根据节点类型和配置 JSON，解析为对应的 NodeConfig record 实例。
     *
     * @param nodeType 节点类型，如 "LLM"、"CONDITION"、"HTTP"、"KNOWLEDGE_BASE"
     * @param config   配置 JSON 对象（可以是 Map 或 JSON 字符串）
     * @return 对应的 NodeConfig 实现
     * @throws IllegalArgumentException 如果节点类型不支持或解析失败
     */
    @SuppressWarnings("unchecked")
    public NodeConfig parse(String nodeType, Object config) {
        Map<String, Object> configMap = toMap(config);

        return switch (nodeType.toUpperCase()) {
            case "LLM" -> new LlmNodeConfig(
                    getLong(configMap, "modelConfigId"),
                    getString(configMap, "prompt"),
                    getString(configMap, "outputVariable")
            );
            case "CONDITION" -> new ConditionNodeConfig(
                    getString(configMap, "expression"),
                    getString(configMap, "outputVariable")
            );
            case "HTTP" -> new HttpNodeConfig(
                    getString(configMap, "url"),
                    getString(configMap, "method"),
                    (Map<String, String>) configMap.get("headers"),
                    getString(configMap, "body"),
                    getString(configMap, "outputVariable")
            );
            case "KNOWLEDGE_BASE" -> new KnowledgeBaseNodeConfig(
                    getLong(configMap, "knowledgeBaseId"),
                    getString(configMap, "query"),
                    getInteger(configMap, "topK"),
                    getString(configMap, "outputVariable")
            );
            case "END" -> new EndNodeConfig(
                    getString(configMap, "outputVariable")
            );
            default -> throw new IllegalArgumentException("不支持的节点类型: " + nodeType);
        };
    }

    /**
     * 将配置对象转为 Map
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> toMap(Object config) {
        if (config == null) {
            return Map.of();
        }
        if (config instanceof Map) {
            return (Map<String, Object>) config;
        }
        if (config instanceof String str) {
            try {
                return objectMapper.readValue(str, Map.class);
            } catch (JsonProcessingException e) {
                throw new IllegalArgumentException("配置 JSON 解析失败: " + str, e);
            }
        }
        throw new IllegalArgumentException("配置格式不支持: " + config.getClass());
    }

    private String getString(Map<String, Object> map, String key) {
        Object value = map.get(key);
        return value != null ? String.valueOf(value) : null;
    }

    private Long getLong(Map<String, Object> map, String key) {
        Object value = map.get(key);
        if (value == null) return null;
        if (value instanceof Number) return ((Number) value).longValue();
        return Long.parseLong(String.valueOf(value));
    }

    private Integer getInteger(Map<String, Object> map, String key) {
        Object value = map.get(key);
        if (value == null) return null;
        if (value instanceof Number) return ((Number) value).intValue();
        return Integer.parseInt(String.valueOf(value));
    }
}
