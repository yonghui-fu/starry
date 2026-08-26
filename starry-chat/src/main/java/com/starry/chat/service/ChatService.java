package com.starry.chat.service;

import com.starry.chat.dto.ChatMessageVO;
import com.starry.chat.dto.ChatSessionDetailVO;
import com.starry.chat.dto.ChatSessionVO;
import com.starry.common.dto.PageResult;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 对话服务接口。
 */
public interface ChatService {

    /**
     * 创建新会话。
     *
     * @param agentId Agent ID
     * @param title   会话标题
     * @return 创建的会话
     */
    ChatSessionVO createSession(Long agentId, String title);

    /**
     * 分页查询会话列表。
     */
    PageResult<ChatSessionVO> pageSessions(Integer page, Integer pageSize);

    /**
     * 获取会话详情（含 Agent 信息）。
     */
    ChatSessionDetailVO getSession(Long sessionId);

    /**
     * 发送消息（同步版），返回完整响应。
     */
    ChatMessageVO sendMessage(Long sessionId, String content);

    /**
     * 流式发送消息。
     * <p>
     * 内部创建 SseEmitter 并提交异步任务到 llmExecutor，
     * 调用方获得 emitter 后可监听其生命周期事件。
     *
     * @param sessionId 会话 ID
     * @param content   用户输入
     * @return SseEmitter，调用方可注册 onTimeout / onError 回调
     */
    SseEmitter sendMessageStream(Long sessionId, String content);

    /**
     * 分页查询消息历史。
     */
    PageResult<ChatMessageVO> pageMessages(Long sessionId, Integer page, Integer pageSize);

    /**
     * 更新会话标题。
     */
    ChatSessionVO updateSession(Long sessionId, String title);

    /**
     * 归档会话。
     */
    void archiveSession(Long sessionId);

    /**
     * 删除会话（软删除）。
     */
    void deleteSession(Long sessionId);
}
