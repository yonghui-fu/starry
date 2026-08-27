import { get, post, put, del } from '@/utils/request'
import type { PageResult, PageQuery } from '@/types'

/**
 * 会话列表项
 */
export interface ChatSessionVO {
  id: number
  agentId: number
  title: string
  status: string
  createdAt: string
}

/**
 * 会话详情（含 Agent 信息）
 */
export interface ChatSessionDetailVO extends ChatSessionVO {
  agentName?: string
  systemPrompt?: string
}

/**
 * 消息项
 */
export interface ChatMessageVO {
  id: number
  sessionId: number
  role: string
  content: string
  tokens: number
  finishReason: string
  latencyMs: number
  createdAt: string
}

/**
 * 创建会话请求
 */
export interface CreateSessionRequest {
  agentId: number
  title?: string
}

/**
 * 更新会话请求
 */
export interface UpdateSessionRequest {
  title?: string
}

/**
 * 发送消息请求
 */
export interface SendMessageRequest {
  content: string
}

/**
 * 会话分页查询
 */
export interface ChatSessionPageQuery extends PageQuery {
  page?: number
  pageSize?: number
}

/**
 * 消息分页查询
 */
export interface ChatMessagePageQuery extends PageQuery {
  page?: number
  pageSize?: number
}

/**
 * 分页获取会话列表
 */
export const getSessionList = (query: ChatSessionPageQuery) =>
  get<PageResult<ChatSessionVO>>('/v1/chat/sessions', { params: query })

/**
 * 创建会话
 */
export const createSession = (data: CreateSessionRequest) =>
  post<ChatSessionVO>('/v1/chat/sessions', data)

/**
 * 获取会话详情
 */
export const getSession = (sessionId: number) =>
  get<ChatSessionDetailVO>(`/v1/chat/sessions/${sessionId}`)

/**
 * 更新会话标题
 */
export const updateSession = (sessionId: number, data: UpdateSessionRequest) =>
  put<ChatSessionVO>(`/v1/chat/sessions/${sessionId}`, data)

/**
 * 归档会话
 */
export const archiveSession = (sessionId: number) =>
  post<void>(`/v1/chat/sessions/${sessionId}/archive`)

/**
 * 删除会话（软删除）
 */
export const deleteSession = (sessionId: number) =>
  del<void>(`/v1/chat/sessions/${sessionId}`)

/**
 * 分页获取消息历史
 */
export const getMessageList = (sessionId: number, query: ChatMessagePageQuery) =>
  get<PageResult<ChatMessageVO>>(`/v1/chat/sessions/${sessionId}/messages`, { params: query })

/**
 * 发送消息（同步版）
 */
export const sendMessage = (sessionId: number, data: SendMessageRequest) =>
  post<ChatMessageVO>(`/v1/chat/sessions/${sessionId}/messages/sync`, data)

/**
 * SSE 流式推送的数据块（与后端 SseChunk 对应）。
 */
export interface SseChunk {
  content?: string
  finishReason?: string
  completionTokens?: number
  errorMessage?: string
}

/**
 * 发送消息（流式版）。
 * @param sessionId 会话 ID
 * @param content 消息内容
 * @param onChunk 每次收到增量文本或结束帧时的回调
 * @param typewriterDelay 打字机效果每字符延迟(ms)，默认30。设为0则关闭。
 * @returns abort 函数，调用可取消请求
 */
export const sendMessageStream = (
  sessionId: number,
  content: string,
  onChunk: (chunk: SseChunk) => void,
  typewriterDelay: number = 30
): (() => void) => {
  const controller = new AbortController()
  const url = `/api/v1/chat/sessions/${sessionId}/messages`

  // 打字机效果状态
  let charQueue: string[] = []
  let timer: ReturnType<typeof setTimeout> | null = null
  let finishReason: string | undefined
  let completionTokens: number | undefined
  let pendingDone = false

  const flushChar = () => {
    if (charQueue.length === 0) {
      if (pendingDone) {
        pendingDone = false
        onChunk({ finishReason, completionTokens })
      }
      return
    }
    const char = charQueue.shift()!
    onChunk({ content: char })
    if (charQueue.length > 0 || pendingDone) {
      timer = setTimeout(flushChar, typewriterDelay)
    } else {
      pendingDone = false
      onChunk({ finishReason, completionTokens })
    }
  }

  const stopTimer = () => {
    if (timer !== null) {
      clearTimeout(timer)
      timer = null
    }
    charQueue = []
  }

  fetch(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ content }),
    signal: controller.signal,
    credentials: 'include'
  })
    .then(async (response) => {
      if (!response.ok) {
        const err = await response.json().catch(() => ({ message: response.statusText }))
        stopTimer()
        onChunk({ errorMessage: err.message || '请求失败' })
        return
      }
      const reader = response.body!.getReader()
      const decoder = new TextDecoder()
      let buffer = ''

      while (true) {
        const { done, value } = await reader.read()
        if (done) break

        buffer += decoder.decode(value, { stream: true })
        const lines = buffer.split('\n')
        buffer = lines.pop() ?? ''

        for (const line of lines) {
          const DATA_PREFIX = 'data:'
          if (line.startsWith(DATA_PREFIX)) {
            const json = line.slice(DATA_PREFIX.length).trim()
            if (!json) continue
            try {
              const chunk: SseChunk = JSON.parse(json)
              if (chunk.errorMessage) {
                stopTimer()
                onChunk(chunk)
                return
              }
              if (chunk.finishReason) {
                finishReason = chunk.finishReason
                completionTokens = chunk.completionTokens
                if (typewriterDelay > 0 && charQueue.length > 0) {
                  pendingDone = true
                } else {
                  onChunk({ finishReason, completionTokens })
                }
                return
              }
              if (chunk.content) {
                if (typewriterDelay > 0) {
                  // 打字机效果：逐字加入队列
                  charQueue.push(...chunk.content.split(''))
                  if (timer === null) {
                    timer = setTimeout(flushChar, typewriterDelay)
                  }
                } else {
                  // 关闭打字机效果：直接透传
                  onChunk(chunk)
                }
              }
            } catch (e) { console.warn('[SSE] parse error', line, e) }
          }
        }
      }
    })
    .catch((err) => {
      stopTimer()
      if (err.name !== 'AbortError') {
        onChunk({ errorMessage: err.message || '网络错误' })
      }
    })

  return () => {
    stopTimer()
    controller.abort()
  }
}
