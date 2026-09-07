package com.starry.chat.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.starry.agent.dto.AgentDetailDTO;
import com.starry.agent.service.AgentService;
import com.starry.mcp.entity.McpTool;
import com.starry.mcp.service.McpClientService;
import com.starry.mcp.service.McpToolService;
import com.starry.workflow.engine.WorkflowEngine;
import com.starry.workflow.engine.WorkflowStreamListener;
import com.starry.chat.cache.ChatContextCache;
import com.starry.chat.constant.ChatConstants;
import com.starry.chat.dto.ChatMessageVO;
import com.starry.chat.dto.ChatSessionDetailVO;
import com.starry.chat.dto.ChatSessionVO;
import com.starry.chat.dto.SessionWithAgentName;
import com.starry.chat.dto.SseChunk;
import com.starry.chat.entity.ChatMessage;
import com.starry.chat.entity.ChatSession;
import com.starry.chat.mapper.ChatMessageMapper;
import com.starry.chat.mapper.ChatSessionMapper;
import com.starry.chat.service.ChatService;
import com.starry.common.dto.ChatRequest;
import com.starry.common.dto.ChatResponse;
import com.starry.common.dto.PageResult;
import com.starry.common.exception.BizException;
import com.starry.common.exception.ErrorCode;
import com.starry.common.http.ClientDisconnectedException;
import com.starry.common.http.LlmApiException;
import com.starry.common.util.MdcTaskWrapper;
import com.starry.provider.adapter.ProviderAdapterFactory;
import com.starry.provider.entity.ModelConfig;
import com.starry.provider.entity.Provider;
import com.starry.provider.mapper.ModelConfigMapper;
import com.starry.provider.mapper.ProviderMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.concurrent.Executor;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * 对话服务实现。
 */
@Slf4j
@Service
public class ChatServiceImpl implements ChatService {

    @Autowired
    private ChatSessionMapper chatSessionMapper;
    @Autowired
    private ChatMessageMapper chatMessageMapper;
    @Autowired
    private AgentService agentService;
    @Autowired
    private ModelConfigMapper modelConfigMapper;
    @Autowired
    private ProviderMapper providerMapper;
    @Autowired
    private ProviderAdapterFactory providerAdapterFactory;
    @Autowired
    private ChatContextCache chatContextCache;
    @Autowired
    private WorkflowEngine workflowEngine;
    @Autowired
    private McpToolService mcpToolService;
    @Autowired
    private McpClientService mcpClientService;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private Executor llmExecutor;
    @Autowired
    private ScheduledExecutorService heartbeatExecutor;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    /** 普通对话 SSE 流超时毫秒数 */
    @Value("${chat.sse.timeout-ms:300000}")
    private long sseTimeoutMs;

    /** 工作流场景 SSE 流超时毫秒数（工作流多节点串行执行耗时较长，需大于单次 LLM 超时 × 节点数） */
    @Value("${chat.workflow.sse-timeout-ms:1800000}")
    private long workflowSseTimeoutMs;

    /** SSE 心跳间隔毫秒数 */
    @Value("${chat.sse.heartbeat-interval-ms:15000}")
    private long heartbeatIntervalMs;

    /** 工作流结果流式推送开关，关闭后退化为执行完成后整帧推送 */
    @Value("${chat.workflow.stream-enabled:true}")
    private boolean workflowStreamEnabled;

    // ── 会话管理 ─────────────────────────────────────────────

    @Override
    @Transactional
    public ChatSessionVO createSession(Long agentId, String title) {
        ChatSession session = new ChatSession();
        session.setAgentId(agentId);
        session.setTitle(title != null ? title : "");
        session.setStatus(ChatConstants.STATUS_ACTIVE);
        chatSessionMapper.insert(session);
        return toVO(session);
    }

    @Override
    public PageResult<ChatSessionVO> pageSessions(Integer page, Integer pageSize) {
        // 使用 JOIN 查询获取 agentName（暂不支持分页，后续可优化）
        var sessions = chatSessionMapper.selectSessionsWithAgentName();
        var vos = sessions.stream().map(this::toVO).toList();
        return PageResult.of(vos, (long) vos.size(), page, pageSize);
    }

    @Override
    public ChatSessionDetailVO getSession(Long sessionId) {
        ChatSession session = chatSessionMapper.selectById(sessionId);
        if (session == null || session.getDeleted() != 0) {
            throw new BizException(ErrorCode.CHAT_SESSION_NOT_FOUND);
        }
        AgentDetailDTO agentDetail = agentService.getById(session.getAgentId());
        ChatSessionDetailVO vo = new ChatSessionDetailVO();
        vo.setId(session.getId());
        vo.setAgentId(session.getAgentId());
        vo.setTitle(session.getTitle());
        vo.setStatus(session.getStatus());
        vo.setCreatedAt(session.getCreatedAt());
        if (agentDetail != null && agentDetail.getAgent() != null) {
            vo.setAgentName(agentDetail.getAgent().getName());
            vo.setSystemPrompt(agentDetail.getAgent().getSystemPrompt());
        }
        return vo;
    }

    // ── 消息管理 ─────────────────────────────────────────────

    @Override
    public PageResult<ChatMessageVO> pageMessages(Long sessionId, Integer page, Integer pageSize) {
        LambdaQueryWrapper<ChatMessage> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(ChatMessage::getSessionId, sessionId);
        wrapper.eq(ChatMessage::getDeleted, 0);
        wrapper.orderByAsc(ChatMessage::getCreatedAt);
        Page<ChatMessage> p = new Page<>(page, pageSize);
        Page<ChatMessage> result = chatMessageMapper.selectPage(p, wrapper);
        return PageResult.of(
                result.getRecords().stream().map(this::toVO).toList(),
                result.getTotal(),
                (int) result.getCurrent(),
                (int) result.getSize()
        );
    }

    // ── 同步发送 ─────────────────────────────────────────────

    @Override
    @Transactional
    public ChatMessageVO sendMessage(Long sessionId, String content) {
        if (content == null || content.isBlank()) {
            throw new BizException(ErrorCode.CHAT_MESSAGE_CONTENT_EMPTY);
        }

        ChatSession session = getActiveSession(sessionId);
        AgentDetailDTO agent = agentService.getById(session.getAgentId());
        ModelConfig modelConfig = modelConfigMapper.selectById(agent.getAgent().getModelConfigId());
        Provider provider = providerMapper.selectById(modelConfig.getProviderId());

        // 1. 写 user 消息
        ChatMessage userMsg = buildAndInsertUserMsg(sessionId, content);

        // 2. 取上下文
        List<ChatMessage> history = chatContextCache.load(sessionId, agent.getAgent().getMaxContextTurns());
        List<ChatRequest.Message> messages = buildMessages(
                agent.getAgent().getSystemPrompt(), history, content,
                agent.getAgent().getKnowledgeBaseId(), provider, modelConfig);

        // 3. 调用 LLM
        ChatRequest request = new ChatRequest(
                modelConfig.getModelId(),
                messages,
                agent.getAgent().getTemperature() != null ? agent.getAgent().getTemperature().doubleValue() : null,
                agent.getAgent().getMaxTokens()
        );
        ChatResponse response = providerAdapterFactory.getAdapter(provider).chat(request, provider);

        // 4. 写 assistant 消息
        long latency = System.currentTimeMillis() - userMsg.getCreatedAt().toInstant(java.time.ZoneOffset.UTC).toEpochMilli();
        ChatMessage assistantMsg = new ChatMessage();
        assistantMsg.setSessionId(sessionId);
        assistantMsg.setRole(ChatConstants.ROLE_ASSISTANT);
        assistantMsg.setContent(response.content());
        assistantMsg.setTokens(response.completionTokens());
        assistantMsg.setFinishReason(response.finishReason() != null ? response.finishReason().name() : "");
        assistantMsg.setLatencyMs((int) latency);
        chatMessageMapper.insert(assistantMsg);

        // 5. 写 Redis
        chatContextCache.append(sessionId, userMsg, agent.getAgent().getMaxContextTurns());
        chatContextCache.append(sessionId, assistantMsg, agent.getAgent().getMaxContextTurns());

        return toVO(assistantMsg);
    }

    // ── 流式发送 ─────────────────────────────────────────────

    @Override
    public SseEmitter sendMessageStream(Long sessionId, String content) {
        // 工作流多节点串行执行耗时可能远超普通对话，绑定工作流的会话使用更长的 SSE 期限，
        // 否则流中途超时客户端只会收到干净 EOF，前端将永久卡在"发送中"
        SseEmitter emitter = new SseEmitter(resolveSseTimeout(sessionId));
        emitter.onTimeout(() -> log.warn("[SSE] timeout sessionId={}", sessionId));
        emitter.onError(e -> log.warn("[SSE] error sessionId={}: {}", sessionId, e.getMessage()));

        llmExecutor.execute(MdcTaskWrapper.wrap(() -> doStream(sessionId, content, emitter)));
        return emitter;
    }

    /**
     * 根据会话绑定的 Agent 是否绑定工作流选择 SSE 流超时时间。
     * 查询失败时回落为普通对话超时（会话不存在等错误场景下 doStream 会推送错误帧，超时长短无影响）。
     */
    private long resolveSseTimeout(Long sessionId) {
        try {
            ChatSession session = getActiveSession(sessionId);
            AgentDetailDTO agent = agentService.getById(session.getAgentId());
            if (agent != null && agent.getAgent() != null && agent.getAgent().getWorkflowId() != null) {
                return workflowSseTimeoutMs;
            }
        } catch (Exception e) {
            log.debug("[SSE] resolveSseTimeout fallback to default, sessionId={}: {}", sessionId, e.getMessage());
        }
        return sseTimeoutMs;
    }

    /**
     * 实际流式处理逻辑，运行在 llmExecutor 线程。
     */
    private void doStream(Long sessionId, String content, SseEmitter emitter) {
        ScheduledFuture<?> heartbeat = null;
        try {
            if (content == null || content.isBlank()) {
                emitter.send(SseChunk.error("消息内容不能为空"));
                emitter.complete();
                return;
            }

            // 1. 校验会话
            ChatSession session = getActiveSession(sessionId);
            AgentDetailDTO agent = agentService.getById(session.getAgentId());


            // 3. 检查是否绑定工作流
            if (agent.getAgent().getWorkflowId() != null) {
                doWorkflowStream(sessionId, content, session, agent, emitter);
                return;
            }

            // 3.5 启动心跳：RAG 检索、慢速 LLM 首 token 前连接空闲，防止被中间代理/网关判定超时切断。
            // 心跳帧是注释行，前端忽略，仅用于保持连接
            heartbeat = heartbeatExecutor.scheduleAtFixedRate(
                    () -> sendHeartbeat(emitter, sessionId),
                    heartbeatIntervalMs, heartbeatIntervalMs, TimeUnit.MILLISECONDS);

            // 3. 加载模型配置
            ModelConfig modelConfig = modelConfigMapper.selectById(agent.getAgent().getModelConfigId());
            Provider provider = providerMapper.selectById(modelConfig.getProviderId());

            // 4. 取上下文
            List<ChatMessage> history = chatContextCache.load(sessionId, agent.getAgent().getMaxContextTurns());

            // 5. 写 user 消息
            ChatMessage userMsg = buildAndInsertUserMsg(sessionId, content);
            chatContextCache.append(sessionId, userMsg, agent.getAgent().getMaxContextTurns());

            List<ChatRequest.Message> messages = buildMessages(
                    agent.getAgent().getSystemPrompt(), history, content,
                    agent.getAgent().getKnowledgeBaseId(), provider, modelConfig);

            // 6. 加载 Agent 绑定的 MCP 工具（agent_tool → mcp_tool）
            List<McpTool> tools = loadBoundTools(agent);

            // 7. 构造 LLM 请求（工具为空时 tools=null，请求体与原有逻辑完全一致）
            ChatRequest request = new ChatRequest(
                    modelConfig.getModelId(),
                    messages,
                    agent.getAgent().getTemperature() != null
                            ? agent.getAgent().getTemperature().doubleValue() : null,
                    agent.getAgent().getMaxTokens(),
                    toToolList(tools)
            );

            // 8. 流式回调：累积增量文本、流结束时落库并推送结束帧
            BiConsumer<String, ChatResponse> onChunk =
                    buildStreamCallback(sessionId, session, agent, emitter, content);

            // 9. 无工具：直接流式调用，与原有逻辑一致
            if (tools.isEmpty()) {
                providerAdapterFactory.getAdapter(provider).streamChat(request, provider, onChunk);
                return;
            }

            // 10. 有工具：先同步调用一次，判断模型是否请求工具调用
            long firstCallStart = System.currentTimeMillis();
            ChatResponse firstResponse = providerAdapterFactory.getAdapter(provider).chat(request, provider);
            if (firstResponse.toolCalls() == null || firstResponse.toolCalls().isEmpty()) {
                // 模型未调用工具直接回答：按原有推送逻辑推送完整文本
                finishWithText(sessionId, session, agent, emitter, firstResponse, content, firstCallStart);
                return;
            }

            // 11. 追加 assistant 工具调用消息（带上首调返回的 tool_calls）
            String firstContent = firstResponse.content();
            messages.add(new ChatRequest.Message(
                    ChatConstants.ROLE_ASSISTANT,
                    firstContent != null && !firstContent.isEmpty() ? firstContent : null,
                    null,
                    firstResponse.toolCalls()
            ));

            // 12. 逐个执行工具，结果作为 role=tool 消息追加，对应 tool_call_id
            for (ChatRequest.ToolCall toolCall : firstResponse.toolCalls()) {
                String toolResult = executeTool(tools, toolCall);
                messages.add(new ChatRequest.Message(
                        ChatConstants.ROLE_TOOL, toolResult, toolCall.id(), null));
            }

            // 13. 第二次 LLM 调用（流式，不带 tools 让模型直接作答），结果推给用户
            ChatRequest secondRequest = new ChatRequest(
                    modelConfig.getModelId(),
                    messages,
                    agent.getAgent().getTemperature() != null
                            ? agent.getAgent().getTemperature().doubleValue() : null,
                    agent.getAgent().getMaxTokens()
            );
            providerAdapterFactory.getAdapter(provider).streamChat(secondRequest, provider, onChunk);

        } catch (BizException e) {
            try {
                emitter.send(SseChunk.error(e.getMessage()));
                emitter.completeWithError(e);
            } catch (Exception ex) {
                log.warn("[doStreamChat] BizException send failed sessionId={}", sessionId);
            }
        } catch (LlmApiException e) {
            try {
                emitter.send(SseChunk.error("LLM 调用失败: " + e.getMessage()));
                emitter.completeWithError(e);
            } catch (Exception ex) {
                log.warn("[doStreamChat] LlmApiException send failed sessionId={}", sessionId);
            }
        } catch (Exception e) {
            log.error("[doStreamChat] unexpected error sessionId={}: {}", sessionId, e.getMessage(), e);
            try {
                emitter.send(SseChunk.error("系统内部错误: " + e.getMessage()));
                emitter.completeWithError(e);
            } catch (Exception ex) {
                log.warn("[doStreamChat] unexpected error send failed sessionId={}", sessionId);
            }
        } finally {
            if (heartbeat != null) {
                heartbeat.cancel(true);
            }
        }
    }

    // ── 工作流执行 ───────────────────────────────────────────

    /**
     * 工作流流式处理。
     * 在 llmExecutor 线程中执行，通过 SseEmitter 推送结果。
     * 工作流多节点串行执行耗时较长，执行期间通过心跳帧保持连接。
     */
    private void doWorkflowStream(Long sessionId, String userContent,
                                  ChatSession session, AgentDetailDTO agent, SseEmitter emitter) {
        ScheduledFuture<?> heartbeat = null;
        try {
            long startTime = System.currentTimeMillis();

            // 1. 写 user 消息（与普通对话保持一致）
            ChatMessage userMsg = buildAndInsertUserMsg(sessionId, userContent);
            chatContextCache.append(sessionId, userMsg, agent.getAgent().getMaxContextTurns());

            // 2. 启动心跳，防止执行期间连接被客户端/代理判定超时
            heartbeat = heartbeatExecutor.scheduleAtFixedRate(
                    () -> sendHeartbeat(emitter, sessionId),
                    heartbeatIntervalMs, heartbeatIntervalMs, TimeUnit.MILLISECONDS);

            // 3. 执行业务工作流，获取文本结果和 token 统计
            // 流式开关开启时，最终输出节点的增量实时推给前端
            StringBuilder streamedContent = new StringBuilder();
            WorkflowStreamListener listener = null;
            if (workflowStreamEnabled) {
                listener = delta -> {
                    streamedContent.append(delta);
                    try {
                        emitter.send(SseChunk.delta(delta));
                    } catch (IOException | IllegalStateException e) {
                        // IOException=客户端断开；IllegalStateException=emitter 已超时/完成，中止工作流执行
                        throw new ClientDisconnectedException("客户端已断开 sessionId=" + sessionId, e);
                    }
                };
            }
            var run = workflowEngine.execute(agent.getAgent().getWorkflowId(), userContent, listener);
            String result = "";
            int totalTokens = 0;
            if (run.getOutput() instanceof java.util.Map<?, ?> outputMap) {
                Object out = outputMap.get("result");
                result = out != null ? out.toString() : "";
                Object tokensObj = outputMap.get("totalTokens");
                totalTokens = tokensObj instanceof Number n ? n.intValue() : 0;
            }

            // 空结果不落库，直接报错，避免静默空回复
            if (result.isEmpty()) {
                throw new BizException(ErrorCode.WORKFLOW_EMPTY_OUTPUT);
            }

            long latency = System.currentTimeMillis() - startTime;

            // 4. 写 assistant 消息
            ChatMessage assistantMsg = new ChatMessage();
            assistantMsg.setSessionId(sessionId);
            assistantMsg.setRole(ChatConstants.ROLE_ASSISTANT);
            assistantMsg.setContent(result);
            assistantMsg.setTokens(totalTokens);
            assistantMsg.setFinishReason("STOP");
            assistantMsg.setLatencyMs((int) latency);
            chatMessageMapper.insert(assistantMsg);
            chatContextCache.append(sessionId, assistantMsg, agent.getAgent().getMaxContextTurns());

            // 5. 自动设置会话标题
            maybeAutoSetTitle(session, userContent);

            // 6. 推送结果文本（流式执行时已逐增量推送，这里兜底非流式场景）
            if (streamedContent.isEmpty()) {
                emitter.send(SseChunk.delta(result));
            }

            // 7. 推送结束帧
            emitter.send(SseChunk.done("STOP", totalTokens));
            emitter.complete();

        } catch (BizException e) {
            try {
                emitter.send(SseChunk.error("工作流执行失败: " + e.getMessage()));
                emitter.completeWithError(e);
            } catch (Exception ex) {
                log.warn("[doWorkflowStream] error send failed sessionId={}", sessionId);
            }
        } catch (Exception e) {
            log.error("[doWorkflowStream] unexpected error sessionId={}: {}", sessionId, e.getMessage(), e);
            try {
                emitter.send(SseChunk.error("系统内部错误: " + e.getMessage()));
                emitter.completeWithError(e);
            } catch (Exception ex) {
                log.warn("[doWorkflowStream] error send failed sessionId={}", sessionId);
            }
        } finally {
            if (heartbeat != null) {
                heartbeat.cancel(true);
            }
        }
    }

    /**
     * 发送 SSE 心跳帧（注释行，前端忽略，仅用于保持连接）。
     */
    private void sendHeartbeat(SseEmitter emitter, Long sessionId) {
        try {
            emitter.send(SseEmitter.event().comment("ping"));
        } catch (IOException | IllegalStateException e) {
            // IOException=客户端断开；IllegalStateException=emitter 已超时/完成。
            // 捕获后静默忽略，避免异常终止定时心跳任务
            log.debug("[doWorkflowStream] heartbeat send failed sessionId={}: {}", sessionId, e.getMessage());
        }
    }

    // ── 会话管理（更新/归档/删除）──────────────────────────────

    @Override
    @Transactional
    public ChatSessionVO updateSession(Long sessionId, String title) {
        ChatSession session = chatSessionMapper.selectById(sessionId);
        if (session == null || session.getDeleted() != 0) {
            throw new BizException(ErrorCode.CHAT_SESSION_NOT_FOUND);
        }
        session.setTitle(title != null ? title : "");
        chatSessionMapper.updateById(session);
        return toVO(session);
    }

    @Override
    @Transactional
    public void deleteSession(Long sessionId) {
        ChatSession session = chatSessionMapper.selectById(sessionId);
        if (session == null || session.getDeleted() != 0) {
            throw new BizException(ErrorCode.CHAT_SESSION_NOT_FOUND);
        }
        // 必须用 deleteById，updateById 会跳过 @TableLogic 字段，导致 deleted 写不进 DB
        chatSessionMapper.deleteById(sessionId);
        chatContextCache.clear(sessionId);
    }

    // ── 私有工具方法 ─────────────────────────────────────────

    private ChatSession getActiveSession(Long sessionId) {
        ChatSession session = chatSessionMapper.selectById(sessionId);
        if (session == null || session.getDeleted() != 0) {
            throw new BizException(ErrorCode.CHAT_SESSION_NOT_FOUND);
        }
        return session;
    }

    /**
     * 会话标题为空时，自动设置为用户消息前 30 字。
     */
    private void maybeAutoSetTitle(ChatSession session, String content) {
        if (session != null && session.getTitle() != null && session.getTitle().isEmpty()) {
            String autoTitle = content.length() > 30 ? content.substring(0, 30) + "…" : content;
            session.setTitle(autoTitle);
            chatSessionMapper.updateById(session);
        }
    }

    private ChatMessage buildAndInsertUserMsg(Long sessionId, String content) {
        ChatMessage msg = new ChatMessage();
        msg.setSessionId(sessionId);
        msg.setRole(ChatConstants.ROLE_USER);
        msg.setContent(content);
        msg.setTokens(0);
        msg.setFinishReason("");
        msg.setLatencyMs(0);
        chatMessageMapper.insert(msg);
        return msg;
    }

    private List<ChatRequest.Message> buildMessages(String systemPrompt,
                                                     List<ChatMessage> history,
                                                     String currentContent,
                                                     Long knowledgeBaseId,
                                                     Provider provider,
                                                     ModelConfig modelConfig) {
        List<ChatRequest.Message> messages = new ArrayList<>();

        // system prompt
        String finalSystemPrompt = systemPrompt;
        if (knowledgeBaseId != null && !currentContent.isBlank()) {
            String ragContext = buildRagContext(currentContent, knowledgeBaseId, provider, modelConfig);
            if (ragContext != null && !ragContext.isBlank()) {
                finalSystemPrompt = systemPrompt == null ? ragContext : systemPrompt + "\n\n" + ragContext;
            }
        }

        if (finalSystemPrompt != null && !finalSystemPrompt.isBlank()) {
            messages.add(new ChatRequest.Message(ChatConstants.ROLE_SYSTEM, finalSystemPrompt));
        }

        // 历史消息（只取最近 maxContextTurns 轮，即 maxContextTurns*2 条）
        for (ChatMessage m : history) {
            messages.add(new ChatRequest.Message(m.getRole(), m.getContent()));
        }

        // 当前用户输入
        messages.add(new ChatRequest.Message(ChatConstants.ROLE_USER, currentContent));
        return messages;
    }

    /**
     * 加载 Agent 绑定的 MCP 工具（agent_tool.tool_id → mcp_tool）。
     * 工具已下线时 listByIds 自动过滤，返回列表可能比绑定数少。
     */
    private List<McpTool> loadBoundTools(AgentDetailDTO agent) {
        if (agent.getTools() == null || agent.getTools().isEmpty()) {
            return List.of();
        }
        List<Long> toolIds = agent.getTools().stream()
                .map(AgentDetailDTO.AgentToolVO::getId)
                .toList();
        return mcpToolService.listByIds(toolIds);
    }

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
    private String executeTool(List<McpTool> tools, ChatRequest.ToolCall toolCall) {
        McpTool tool = tools.stream()
                .filter(t -> toolCall.name().equals(t.getName()))
                .findFirst()
                .orElse(null);
        if (tool == null) {
            return "未知工具: " + toolCall.name();
        }
        try {
            Map<String, Object> arguments = parseArguments(toolCall.arguments());
            return mcpClientService.callTool(tool.getServerId(), toolCall.name(), arguments);
        } catch (Exception e) {
            log.warn("[doStream] 工具调用失败 tool={}: {}", toolCall.name(), e.getMessage());
            return "工具调用失败: " + e.getMessage();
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
            log.warn("[doStream] 工具入参解析失败，使用空参数: {}", e.getMessage());
            return Map.of();
        }
    }

    /**
     * 构建流式推送回调：累积增量文本并实时推送，流结束时持久化 assistant 消息、
     * 自动设置会话标题并推送结束帧。普通对话与工具调用的第二次流式调用共用。
     */
    private BiConsumer<String, ChatResponse> buildStreamCallback(Long sessionId, ChatSession session,
                                                                  AgentDetailDTO agent, SseEmitter emitter,
                                                                  String userContent) {
        StringBuilder fullContent = new StringBuilder();
        long startTime = System.currentTimeMillis();
        // 防重：正常结束标记与 EOF 兜底可能都会回调 finalResponse，只处理第一次
        AtomicBoolean streamFinished = new AtomicBoolean(false);
        return (delta, finalResponse) -> {
            if (finalResponse != null) {
                if (!streamFinished.compareAndSet(false, true)) {
                    return;
                }
                // 流结束：finalResponse 含精确统计
                long latency = System.currentTimeMillis() - startTime;
                // 写 assistant 消息
                ChatMessage assistantMsg = new ChatMessage();
                assistantMsg.setSessionId(sessionId);
                assistantMsg.setRole(ChatConstants.ROLE_ASSISTANT);
                assistantMsg.setContent(fullContent.toString());
                assistantMsg.setTokens(finalResponse.completionTokens());
                assistantMsg.setFinishReason(
                        finalResponse.finishReason() != null
                                ? finalResponse.finishReason().name() : "ERROR");
                assistantMsg.setLatencyMs((int) latency);
                chatMessageMapper.insert(assistantMsg);
                chatContextCache.append(sessionId, assistantMsg, agent.getAgent().getMaxContextTurns());

                // 如果是第一条消息且会话标题为空，自动设置为用户消息前30字
                maybeAutoSetTitle(session, userContent);

                // 推送结束帧
                try {
                    emitter.send(SseChunk.done(
                            finalResponse.finishReason().name(),
                            finalResponse.completionTokens()));
                    emitter.complete();
                } catch (IOException | IllegalStateException e) {
                    // 结束帧发送失败（客户端已断开或 emitter 已超时/完成），忽略
                    log.warn("[doStream] done帧发送失败 sessionId={}", sessionId);
                }
                return;
            }
            if (delta != null && !delta.isEmpty()) {
                fullContent.append(delta);
                try {
                    emitter.send(SseChunk.delta(delta));
                } catch (IOException | IllegalStateException e) {
                    // IOException=客户端断开；IllegalStateException=emitter 已超时/完成。
                    // 两种情况都无法继续推送，抛出断连异常停止 LLM 调用
                    throw new ClientDisconnectedException(
                            "客户端已断开 sessionId=" + sessionId, e);
                }
            }
        };
    }

    /**
     * 工具首调后模型未请求工具调用（直接回答）：
     * 按原有推送逻辑持久化 assistant 消息、推送完整文本和结束帧。
     */
    private void finishWithText(Long sessionId, ChatSession session, AgentDetailDTO agent,
                                SseEmitter emitter, ChatResponse response, String userContent,
                                long startTime) {
        String text = response.content() != null ? response.content() : "";
        long latency = System.currentTimeMillis() - startTime;

        // 写 assistant 消息
        ChatMessage assistantMsg = new ChatMessage();
        assistantMsg.setSessionId(sessionId);
        assistantMsg.setRole(ChatConstants.ROLE_ASSISTANT);
        assistantMsg.setContent(text);
        assistantMsg.setTokens(response.completionTokens());
        assistantMsg.setFinishReason(
                response.finishReason() != null ? response.finishReason().name() : "ERROR");
        assistantMsg.setLatencyMs((int) latency);
        chatMessageMapper.insert(assistantMsg);
        chatContextCache.append(sessionId, assistantMsg, agent.getAgent().getMaxContextTurns());

        // 如果是第一条消息且会话标题为空，自动设置为用户消息前30字
        maybeAutoSetTitle(session, userContent);

        // 推送完整文本和结束帧
        try {
            if (!text.isEmpty()) {
                emitter.send(SseChunk.delta(text));
            }
            emitter.send(SseChunk.done(
                    response.finishReason() != null ? response.finishReason().name() : "ERROR",
                    response.completionTokens()));
            emitter.complete();
        } catch (IOException | IllegalStateException e) {
            // 推送失败（客户端已断开或 emitter 已超时/完成），忽略
            log.warn("[doStream] 首调直接回答推送失败 sessionId={}", sessionId);
        }
    }

    /**
     * 构建 RAG 上下文：从知识库检索相关文档片段，拼入 system prompt。
     *
     * @param userMessage  用户当前消息（用于向量检索）
     * @param knowledgeBaseId 知识库 ID
     * @param provider     模型提供商
     * @param modelConfig  模型配置
     * @return RAG 上下文字符串，无可用结果时返回 null
     */
    private String buildRagContext(String userMessage,
                                    Long knowledgeBaseId,
                                    Provider provider,
                                    ModelConfig modelConfig) {
        try {
            // 1. 向量化用户消息
            List<float[]> embeddings = providerAdapterFactory.getAdapter(provider)
                    .embed(List.of(userMessage), modelConfig.getModelId(), provider);
            if (embeddings == null || embeddings.isEmpty() || embeddings.get(0) == null) {
                return null;
            }
            float[] queryVec = embeddings.get(0);
            String queryVectorStr = arrayToPgVector(queryVec);

            // 2. pgvector 相似度查询：topK=3，过滤相似度 < 0.75
            // 使用欧氏距离，转换为余弦相似度参考阈值（近似：欧氏距离越小相似度越高）
            String sql = """
                SELECT content,
                       1 - (embedding <=> ?::vector) AS similarity
                FROM document_chunk
                WHERE knowledge_base_id = ? AND deleted = 0
                ORDER BY embedding <=> ?::vector
                LIMIT 3
                """;
            List<String> chunks = jdbcTemplate.query(sql, (rs, rowNum) -> {
                        float similarity = rs.getFloat("similarity");
                        if (similarity >= 0.75f) {
                            return rs.getString("content");
                        }
                        return null;
                    }, queryVectorStr, knowledgeBaseId, queryVectorStr)
                    .stream()
                    .filter(c -> c != null)
                    .toList();

            if (chunks.isEmpty()) {
                return null;
            }

            StringBuilder sb = new StringBuilder();
            sb.append("请基于以下参考资料回答用户问题。\n");
            sb.append("如果资料中没有相关信息，直接说\"我没有找到相关资料\"，不要编造。\n\n");
            sb.append("【参考资料】\n");
            for (int i = 0; i < chunks.size(); i++) {
                sb.append("[").append(i + 1).append("] ").append(chunks.get(i));
                if (i < chunks.size() - 1) {
                    sb.append("\n");
                }
            }
            return sb.toString();
        } catch (Exception e) {
            log.warn("[RAG] 检索失败 knowledgeBaseId={}: {}", knowledgeBaseId, e.getMessage());
            return null;
        }
    }

    private String arrayToPgVector(float[] vector) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < vector.length; i++) {
            if (i > 0) sb.append(",");
            sb.append(vector[i]);
        }
        sb.append("]");
        return sb.toString();
    }

    private ChatSessionVO toVO(SessionWithAgentName session) {
        ChatSessionVO vo = new ChatSessionVO();
        vo.setId(session.getId());
        vo.setAgentId(session.getAgentId());
        vo.setTitle(session.getTitle());
        vo.setStatus(session.getStatus());
        vo.setCreatedAt(session.getCreatedAt());
        vo.setAgentName(session.getAgentName());
        return vo;
    }

    private ChatSessionVO toVO(ChatSession session) {
        ChatSessionVO vo = new ChatSessionVO();
        vo.setId(session.getId());
        vo.setAgentId(session.getAgentId());
        vo.setTitle(session.getTitle());
        vo.setStatus(session.getStatus());
        vo.setCreatedAt(session.getCreatedAt());
        return vo;
    }

    private ChatMessageVO toVO(ChatMessage msg) {
        ChatMessageVO vo = new ChatMessageVO();
        vo.setId(msg.getId());
        vo.setSessionId(msg.getSessionId());
        vo.setRole(msg.getRole());
        vo.setContent(msg.getContent());
        vo.setTokens(msg.getTokens());
        vo.setFinishReason(msg.getFinishReason());
        vo.setLatencyMs(msg.getLatencyMs());
        vo.setCreatedAt(msg.getCreatedAt());
        return vo;
    }
}
