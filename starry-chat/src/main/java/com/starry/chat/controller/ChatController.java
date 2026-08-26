package com.starry.chat.controller;

import com.starry.chat.dto.ChatMessageVO;
import com.starry.chat.dto.ChatSessionDetailVO;
import com.starry.chat.dto.ChatSessionVO;
import com.starry.chat.service.ChatService;
import com.starry.common.dto.PageResult;
import com.starry.common.dto.Result;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 对话接口。
 * <ul>
 *   <li>POST /api/v1/chat/sessions — 创建会话</li>
 *   <li>GET  /api/v1/chat/sessions — 会话列表（分页）</li>
 *   <li>GET  /api/v1/chat/sessions/{sessionId} — 会话详情</li>
 *   <li>POST /api/v1/chat/sessions/{sessionId}/messages — 发送消息（SSE 流）</li>
 *   <li>GET  /api/v1/chat/sessions/{sessionId}/messages — 消息历史（分页）</li>
 * </ul>
 */
@Slf4j
@Validated
@RestController
@RequestMapping("/api/v1/chat")
public class ChatController {

    @Autowired
    private ChatService chatService;

    // ── 请求 DTO ─────────────────────────────────────────────

    public record CreateSessionRequest(
            @NotNull(message = "agentId 不能为空") Long agentId,
            @Size(max = 200, message = "标题最多 200 字") String title
    ) {}

    public record SendMessageRequest(
            @NotBlank(message = "消息内容不能为空") String content
    ) {}

    public record UpdateSessionRequest(
            @Size(max = 200, message = "标题最多 200 字") String title
    ) {}

    // ── 接口实现 ─────────────────────────────────────────────

    /**
     * 创建新会话。
     */
    @PostMapping("/sessions")
    public Result<ChatSessionVO> createSession(@RequestBody CreateSessionRequest req) {
        ChatSessionVO session = chatService.createSession(req.agentId(), req.title());
        return Result.ok(session);
    }

    /**
     * 会话列表（分页）。
     */
    @GetMapping("/sessions")
    public Result<PageResult<ChatSessionVO>> pageSessions(
            @RequestParam(defaultValue = "1") @Min(1) Integer page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) Integer pageSize) {
        PageResult<ChatSessionVO> result = chatService.pageSessions(page, pageSize);
        return Result.ok(result);
    }

    /**
     * 会话详情（含 Agent 信息）。
     */
    @GetMapping("/sessions/{sessionId}")
    public Result<ChatSessionDetailVO> getSession(@PathVariable Long sessionId) {
        ChatSessionDetailVO session = chatService.getSession(sessionId);
        return Result.ok(session);
    }

    /**
     * 发送消息，SSE 流式响应。
     */
    @PostMapping(value = "/sessions/{sessionId}/messages", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter sendMessageStream(@PathVariable Long sessionId,
                                        @RequestBody @Validated SendMessageRequest req) {
        return chatService.sendMessageStream(sessionId, req.content());
    }

    /**
     * 发送消息，同步版（等待完整响应后返回）。
     */
    @PostMapping("/sessions/{sessionId}/messages/sync")
    public Result<ChatMessageVO> sendMessage(@PathVariable Long sessionId,
                                              @RequestBody @Validated SendMessageRequest req) {
        ChatMessageVO vo = chatService.sendMessage(sessionId, req.content());
        return Result.ok(vo);
    }

    /**
     * 消息历史（分页，按创建时间升序）。
     */
    @GetMapping("/sessions/{sessionId}/messages")
    public Result<PageResult<ChatMessageVO>> pageMessages(
            @PathVariable Long sessionId,
            @RequestParam(defaultValue = "1") @Min(1) Integer page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) Integer pageSize) {
        PageResult<ChatMessageVO> result = chatService.pageMessages(sessionId, page, pageSize);
        return Result.ok(result);
    }

    /**
     * 更新会话标题。
     */
    @PutMapping("/sessions/{sessionId}")
    public Result<ChatSessionVO> updateSession(@PathVariable Long sessionId,
                                                @RequestBody @Validated UpdateSessionRequest req) {
        ChatSessionVO session = chatService.updateSession(sessionId, req.title());
        return Result.ok(session);
    }

    /**
     * 归档会话。
     */
    @PatchMapping("/sessions/{sessionId}/archive")
    public Result<Void> archiveSession(@PathVariable Long sessionId) {
        chatService.archiveSession(sessionId);
        return Result.ok();
    }

    /**
     * 删除会话（软删除）。
     */
    @DeleteMapping("/sessions/{sessionId}")
    public Result<Void> deleteSession(@PathVariable Long sessionId) {
        chatService.deleteSession(sessionId);
        return Result.ok();
    }
}
