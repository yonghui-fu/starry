package com.starry.workflow.engine;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 工作流执行上下文，用于在节点间传递变量
 */
public class ExecutionContext {

    private static final String SEPARATOR = ".";
    private static final String USER_MESSAGE_KEY = "start.userMessage";
    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\{\\{([^}]+)\\}\\}");

    private final Long workflowRunId;
    private final LinkedHashMap<String, Object> variables;

    /**
     * 本次执行累计消耗的 LLM token 数（由 LLM 节点执行器写入）
     */
    private int totalTokens = 0;

    /**
     * 最终输出节点 key（END 节点 outputVariable 引用的节点），未确定时为 null
     */
    private String finalOutputNodeKey;

    /**
     * 流式监听器，null 表示不流式（与旧行为一致）
     */
    private WorkflowStreamListener listener;

    /**
     * 构造执行上下文
     *
     * @param workflowRunId 工作流执行记录 ID
     * @param userMessage   用户输入消息，会预写入 "start.userMessage"
     */
    public ExecutionContext(Long workflowRunId, String userMessage) {
        this.workflowRunId = workflowRunId;
        this.variables = new LinkedHashMap<>();
        this.variables.put(USER_MESSAGE_KEY, userMessage);
    }

    /**
     * 获取工作流执行记录 ID
     */
    public Long getWorkflowRunId() {
        return workflowRunId;
    }

    /**
     * 写入变量
     *
     * @param nodeKey  节点 key
     * @param varName  变量名
     * @param value    变量值
     */
    public void set(String nodeKey, String varName, Object value) {
        String key = buildKey(nodeKey, varName);
        variables.put(key, value);
    }

    /**
     * 读取变量
     *
     * @param nodeKey 节点 key
     * @param varName 变量名
     * @return 变量值，不存在时返回 null
     */
    public Object get(String nodeKey, String varName) {
        String key = buildKey(nodeKey, varName);
        return variables.get(key);
    }

    /**
     * 替换模板中的变量占位符
     * 格式：{{nodeKey.varName}}
     * 变量不存在时保留原始占位符
     *
     * @param template 模板字符串
     * @return 替换后的字符串
     */
    public String resolve(String template) {
        if (template == null || template.isEmpty()) {
            return template;
        }

        StringBuffer result = new StringBuffer();
        Matcher matcher = PLACEHOLDER_PATTERN.matcher(template);

        while (matcher.find()) {
            String placeholder = matcher.group(0);
            String key = matcher.group(1);
            Object value = variables.get(key);
            String replacement = value != null ? String.valueOf(value) : placeholder;
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(result);

        return result.toString();
    }

    /**
     * 返回所有变量的只读视图，用于执行记录落库
     *
     * @return 变量 Map 的只读视图
     */
    public Map<String, Object> snapshot() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(variables));
    }

    /**
     * 累计 LLM 节点消耗的 token 数
     *
     * @param tokens 本次节点调用消耗的 token 数
     */
    public void addTokens(int tokens) {
        this.totalTokens += tokens;
    }

    /**
     * 获取本次执行累计消耗的 token 数
     */
    public int getTotalTokens() {
        return totalTokens;
    }

    /**
     * 设置最终输出节点 key（END 节点 outputVariable 引用的节点）
     */
    public void setFinalOutputNodeKey(String finalOutputNodeKey) {
        this.finalOutputNodeKey = finalOutputNodeKey;
    }

    /**
     * 设置流式监听器
     */
    public void setListener(WorkflowStreamListener listener) {
        this.listener = listener;
    }

    /**
     * 获取流式监听器，可能为 null
     */
    public WorkflowStreamListener getListener() {
        return listener;
    }

    /**
     * 判断节点是否为最终输出节点（其输出变量被 END 节点引用）
     */
    public boolean isFinalOutput(String nodeKey) {
        return nodeKey != null && nodeKey.equals(finalOutputNodeKey);
    }

    private String buildKey(String nodeKey, String varName) {
        return nodeKey + SEPARATOR + varName;
    }
}
