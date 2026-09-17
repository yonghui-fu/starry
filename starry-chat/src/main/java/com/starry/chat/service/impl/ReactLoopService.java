package com.starry.chat.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.starry.chat.constant.ChatConstants;
import com.starry.chat.dto.SseChunk;
import com.starry.chat.entity.ChatMessage;
import com.starry.common.dto.ChatRequest;
import com.starry.common.dto.ChatResponse;
import com.starry.mcp.entity.McpTool;
import com.starry.mcp.service.McpClientService;
import com.starry.provider.adapter.ProviderAdapter;
import com.starry.provider.entity.Provider;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * ReAct 推理循环：慢思考（可选，先出计划）→ 同步 chat（带 tools）→ 有 toolCalls 则逐个执行
 * → 结果回填 → 循环，直到模型直接作答（directAnswer 非空）或达到最大工具轮数。
 * <p>
 * 本服务只负责推理轮，不涉及 SSE/落库/会话：消息列表由调用方传入并被就地追加；
 * 计划与工具轮消息以 ChatMessage 列表返回，由调用方决定如何持久化；
 * 步骤事件通过可空的 stepListener 推送（同步路径传 null 不推送）。
 */
@Slf4j
@Service
public class ReactLoopService {

    @Autowired
    private McpClientService mcpClientService;

    @Autowired
    private ObjectMapper objectMapper;

    /** ReAct 最大工具轮数，达到后强制收尾 */
    @Value("${chat.react.max-iterations:5}")
    private int maxIterations;

    /** 慢思考开关：进入工具轮前先让模型输出执行计划（额外一次无工具 LLM 调用） */
    @Value("${chat.react.plan-enabled:true}")
    private boolean planEnabled;

    /** 计划最大生成 token 数 */
    @Value("${chat.react.plan-max-tokens:1024}")
    private int planMaxTokens;

    /** 规划指令：注入 system prompt 尾部，让模型在独立调用中输出执行计划 */
    private static final String PLAN_INSTRUCTION = """
            在开始执行前，请先制定一个简短的执行计划：分析用户的目标，列出你打算采取的步骤，
            包括计划调用哪些工具、每个工具用于解决什么问题。只输出计划本身（编号列表），
            不要调用任何工具，不要开始执行。计划将作为参考进入后续执行阶段。""";

    /**
     * 工具轮执行结果。
     *
     * @param toolMessages 计划消息（可选，排首位）与工具轮消息（assistant 带 toolCalls + role=tool 结果），
     *                     按序，供写入 Redis 上下文
     * @param directAnswer 某轮模型直接作答的完整响应；null 表示达到迭代上限仍请求工具
     */
    public record ReActOutcome(List<ChatMessage> toolMessages, ChatResponse directAnswer) {}

    /**
     * 执行 ReAct 循环。
     *
     * @param messages     已构建的消息列表（system+历史+当前用户），就地追加计划与工具轮消息
     * @param tools        Agent 绑定的 MCP 工具
     * @param stepListener 计划/工具步骤事件推送（可为 null，null 时不推送）
     */
    public ReActOutcome run(List<ChatRequest.Message> messages,
                            List<McpTool> tools,
                            ProviderAdapter adapter, Provider provider,
                            String modelId, Double temperature, Integer maxTokens,
                            Consumer<SseChunk> stepListener) {
        List<ChatMessage> toolMessages = new ArrayList<>();

        // 慢思考：先让模型输出执行计划（独立的无工具调用），计划作为 assistant 消息进入上下文，
        // 指导后续工具轮。出错抛 LlmApiException，由调用方统一处理
        if (planEnabled) {
            ChatMessage planMsg = makePlan(messages, tools, adapter, provider, modelId, temperature);
            if (planMsg != null) {
                toolMessages.add(planMsg);
                emitPlan(stepListener, planMsg.getContent());
            }
        }

        for (int round = 0; round < maxIterations; round++) {
            ChatRequest request = new ChatRequest(modelId, messages, temperature, maxTokens, toToolList(tools));
            // 出错抛 LlmApiException，由调用方统一处理
            ChatResponse response = adapter.chat(request, provider);
            if (response.toolCalls() == null || response.toolCalls().isEmpty()) {
                // 模型直接作答：该响应即最终答案
                return new ReActOutcome(toolMessages, response);
            }

            // assistant 消息（带 toolCalls；content 可能为 null）
            String content = (response.content() != null && !response.content().isEmpty())
                    ? response.content() : null;
            messages.add(new ChatRequest.Message(ChatConstants.ROLE_ASSISTANT, content, null, response.toolCalls()));
            toolMessages.add(toAssistantToolCallMessage(response));

            // 逐个执行工具，结果作为 role=tool 消息追加，对应 tool_call_id
            for (ChatRequest.ToolCall toolCall : response.toolCalls()) {
                emitStart(stepListener, toolCall);
                long start = System.currentTimeMillis();
                ToolExecutionResult result = executeTool(tools, toolCall);
                long durationMs = System.currentTimeMillis() - start;

                messages.add(new ChatRequest.Message(
                        ChatConstants.ROLE_TOOL, result.content(), toolCall.id(), null));
                toolMessages.add(toToolResultMessage(toolCall.id(), result.content()));
                emitResult(stepListener, toolCall, result, durationMs);
            }
            // 达到 maxIterations 仍请求工具：本轮工具已执行、消息列表完整，循环自然结束，
            // 由调用方发起不带 tools 的最终调用强制收尾（避免悬空 assistant-toolCalls 引发提供商 400）
        }
        return new ReActOutcome(toolMessages, null);
    }

    // ── 慢思考（计划阶段）─────────────────────────────────────

    /**
     * 计划阶段：复制消息列表并在 system prompt 尾部注入规划指令与可用工具清单，
     * 不带 tools 调用模型生成执行计划。计划作为 assistant 消息追加进原消息列表
     * （后续工具轮可见），并返回落 Redis 的消息；计划内容为空时返回 null 不打断流程。
     * 出错抛 LlmApiException，由调用方统一处理。
     */
    private ChatMessage makePlan(List<ChatRequest.Message> messages, List<McpTool> tools,
                                 ProviderAdapter adapter, Provider provider,
                                 String modelId, Double temperature) {
        List<ChatRequest.Message> planMessages = new ArrayList<>(messages);
        injectPlanInstruction(planMessages, tools);
        ChatResponse response = adapter.chat(
                new ChatRequest(modelId, planMessages, temperature, planMaxTokens), provider);
        String plan = response.content() != null ? response.content().trim() : "";
        if (plan.isEmpty()) {
            return null;
        }
        messages.add(new ChatRequest.Message(ChatConstants.ROLE_ASSISTANT, plan));
        ChatMessage msg = new ChatMessage();
        msg.setRole(ChatConstants.ROLE_ASSISTANT);
        msg.setContent(plan);
        msg.setTokens(response.completionTokens());
        msg.setFinishReason(response.finishReason() != null ? response.finishReason().name() : "");
        return msg;
    }

    /**
     * 在 system 消息尾部注入规划指令和可用工具清单（计划调用需要知道有哪些工具）。
     * 只修改副本列表；无 system 消息时在开头补一条。
     */
    private void injectPlanInstruction(List<ChatRequest.Message> planMessages, List<McpTool> tools) {
        StringBuilder instruction = new StringBuilder(PLAN_INSTRUCTION);
        if (tools != null && !tools.isEmpty()) {
            instruction.append("\n\n可用工具列表：");
            for (McpTool t : tools) {
                instruction.append("\n- ").append(t.getName()).append(": ").append(t.getDescription());
            }
        }
        for (int i = 0; i < planMessages.size(); i++) {
            ChatRequest.Message m = planMessages.get(i);
            if (ChatConstants.ROLE_SYSTEM.equals(m.role())) {
                planMessages.set(i, new ChatRequest.Message(m.role(), m.content() + "\n\n" + instruction));
                return;
            }
        }
        planMessages.add(0, new ChatRequest.Message(ChatConstants.ROLE_SYSTEM, instruction.toString()));
    }

    private void emitPlan(Consumer<SseChunk> stepListener, String plan) {
        if (stepListener != null) {
            stepListener.accept(SseChunk.plan(plan));
        }
    }

    // ── 工具执行 ─────────────────────────────────────────────

    /** 单次工具执行结果。失败时内容为错误信息文本，由 LLM 感知后自行处理 */
    private record ToolExecutionResult(String content, boolean success) {}

    /**
     * 把 MCP 工具定义转换为 LLM 请求的 tools 参数。空列表返回 null（请求体不带 tools 字段）。
     */
    private List<ChatRequest.Tool> toToolList(List<McpTool> tools) {
        if (tools == null || tools.isEmpty()) {
            return null;
        }
        return tools.stream()
                .map(t -> new ChatRequest.Tool(
                        t.getName(),
                        t.getDescription(),
                        t.getInputSchema() != null ? t.getInputSchema() : Map.of()))
                .toList();
    }

    /**
     * 执行一次工具调用。失败时把错误信息作为工具结果返回，由 LLM 告知用户，不中断对话。
     */
    private ToolExecutionResult executeTool(List<McpTool> tools, ChatRequest.ToolCall toolCall) {
        McpTool tool = tools.stream()
                .filter(t -> toolCall.name().equals(t.getName()))
                .findFirst()
                .orElse(null);
        if (tool == null) {
            return new ToolExecutionResult("未知工具: " + toolCall.name(), false);
        }
        try {
            Map<String, Object> arguments = parseArguments(toolCall.arguments());
            String result = mcpClientService.callTool(tool.getServerId(), toolCall.name(), arguments);
            return new ToolExecutionResult(result, true);
        } catch (Exception e) {
            log.warn("[ReActLoop] 工具调用失败 tool={}: {}", toolCall.name(), e.getMessage());
            return new ToolExecutionResult("工具调用失败: " + e.getMessage(), false);
        }
    }

    /**
     * 解析工具调用入参 JSON 字符串。解析失败返回空 Map（交给工具侧报错）。
     */
    private Map<String, Object> parseArguments(String argumentsJson) {
        if (argumentsJson == null || argumentsJson.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(argumentsJson, new TypeReference<Map<String, Object>>() {});
        } catch (Exception e) {
            log.warn("[ReActLoop] 工具入参解析失败，使用空参数: {}", e.getMessage());
            return Map.of();
        }
    }

    // ── 步骤事件与 Redis 消息构造 ──────────────────────────────

    private void emitStart(Consumer<SseChunk> stepListener, ChatRequest.ToolCall toolCall) {
        if (stepListener != null) {
            stepListener.accept(SseChunk.toolCall(toolCall.id(), toolCall.name(), toolCall.arguments()));
        }
    }

    private void emitResult(Consumer<SseChunk> stepListener, ChatRequest.ToolCall toolCall,
                            ToolExecutionResult result, long durationMs) {
        if (stepListener != null) {
            stepListener.accept(SseChunk.toolResult(
                    toolCall.id(), toolCall.name(), result.content(), result.success(), (int) durationMs));
        }
    }

    /** assistant 工具轮消息：带 toolCalls，仅存 Redis 上下文 */
    private ChatMessage toAssistantToolCallMessage(ChatResponse response) {
        ChatMessage msg = new ChatMessage();
        msg.setRole(ChatConstants.ROLE_ASSISTANT);
        msg.setContent(response.content() != null && !response.content().isEmpty() ? response.content() : null);
        msg.setTokens(response.completionTokens());
        msg.setFinishReason(response.finishReason() != null ? response.finishReason().name() : "");
        msg.setToolCalls(response.toolCalls());
        return msg;
    }

    /** 工具结果消息：role=tool + 对应 tool_call_id，仅存 Redis 上下文 */
    private ChatMessage toToolResultMessage(String toolCallId, String content) {
        ChatMessage msg = new ChatMessage();
        msg.setRole(ChatConstants.ROLE_TOOL);
        msg.setContent(content);
        msg.setToolCallId(toolCallId);
        return msg;
    }
}
