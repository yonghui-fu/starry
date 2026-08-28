package com.starry.chat.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.starry.agent.dto.AgentDetailDTO;
import com.starry.agent.service.AgentService;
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
import org.apache.tomcat.util.json.JSONParser;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.concurrent.Executor;

import java.util.ArrayList;
import java.util.List;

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
    private Executor llmExecutor;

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
        List<ChatRequest.Message> messages = buildMessages(agent.getAgent().getSystemPrompt(), history, content);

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
        chatContextCache.append(sessionId, userMsg);
        chatContextCache.append(sessionId, assistantMsg);

        return toVO(assistantMsg);
    }

    // ── 流式发送 ─────────────────────────────────────────────

    @Override
    public SseEmitter sendMessageStream(Long sessionId, String content) {
        SseEmitter emitter = new SseEmitter(120_000L);
        emitter.onTimeout(() -> log.warn("[SSE] timeout sessionId={}", sessionId));
        emitter.onError(e -> log.warn("[SSE] error sessionId={}: {}", sessionId, e.getMessage()));

        llmExecutor.execute(MdcTaskWrapper.wrap(() -> doStream(sessionId, content, emitter)));
        return emitter;
    }

    /**
     * 实际流式处理逻辑，运行在 llmExecutor 线程。
     */
    private void doStream(Long sessionId, String content, SseEmitter emitter) {
        try {
            if (content == null || content.isBlank()) {
                emitter.send(SseChunk.error("消息内容不能为空"));
                emitter.complete();
                return;
            }

            // 1. 校验会话
            ChatSession session = getActiveSession(sessionId);
            AgentDetailDTO agent = agentService.getById(session.getAgentId());
            ModelConfig modelConfig = modelConfigMapper.selectById(agent.getAgent().getModelConfigId());
            Provider provider = providerMapper.selectById(modelConfig.getProviderId());

            // 2. 写 user 消息（INSERT MySQL + RPUSH Redis）
            ChatMessage userMsg = buildAndInsertUserMsg(sessionId, content);
            chatContextCache.append(sessionId, userMsg);

            // 3. 取上下文
            List<ChatMessage> history = chatContextCache.load(sessionId, agent.getAgent().getMaxContextTurns());
            List<ChatRequest.Message> messages = buildMessages(
                    agent.getAgent().getSystemPrompt(), history, content);

            // 4. 构造 LLM 请求
            ChatRequest request = new ChatRequest(
                    modelConfig.getModelId(),
                    messages,
                    agent.getAgent().getTemperature() != null
                            ? agent.getAgent().getTemperature().doubleValue() : null,
                    agent.getAgent().getMaxTokens()
            );

            StringBuilder fullContent = new StringBuilder();
            long startTime = System.currentTimeMillis();

            // 5. 流式调用
            providerAdapterFactory.getAdapter(provider).streamChat(
                    request,
                    provider,
                    (delta, finalResponse) -> {
                        if (finalResponse != null) {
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
                            chatContextCache.append(sessionId, assistantMsg);

                            // 如果是第一条消息且会话标题为空，自动设置为用户消息前30字
                            if (session.getTitle() != null && session.getTitle().isEmpty()) {
                                String autoTitle = content.length() > 30 ? content.substring(0, 30) + "…" : content;
                                session.setTitle(autoTitle);
                                chatSessionMapper.updateById(session);
                            }

                            // 推送结束帧
                            try {
                                emitter.send(SseChunk.done(
                                        finalResponse.finishReason().name(),
                                        finalResponse.completionTokens()));
                                emitter.complete();
                            } catch (IOException e) {
                                // 结束帧发送失败（已断连），忽略
                                log.warn("[doStream] done帧发送失败 sessionId={}", sessionId);
                            }
                            return;
                        }
                        if (delta != null && !delta.isEmpty()) {
                            fullContent.append(delta);
                            try {
                                emitter.send(SseChunk.delta(delta));
                            } catch (IOException e) {
                                // 客户端断开，抛出断连异常，停止 LLM 调用
                                throw new ClientDisconnectedException(
                                        "客户端已断开 sessionId=" + sessionId, e);
                            }
                        }
                    }
            );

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
        session.setDeleted(1);
        chatSessionMapper.updateById(session);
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
                                                     String currentContent) {
        List<ChatRequest.Message> messages = new ArrayList<>();

        // system prompt
        if (systemPrompt != null && !systemPrompt.isBlank()) {
            messages.add(new ChatRequest.Message(ChatConstants.ROLE_SYSTEM, systemPrompt));
        }

        // 历史消息（只取最近 maxContextTurns 轮，即 maxContextTurns*2 条）
        for (ChatMessage m : history) {
            messages.add(new ChatRequest.Message(m.getRole(), m.getContent()));
        }

        // 当前用户输入
        messages.add(new ChatRequest.Message(ChatConstants.ROLE_USER, currentContent));
        return messages;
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
