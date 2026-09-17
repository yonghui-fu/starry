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
  agentName?: string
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
  /** 工具调用步骤（仅流式期间由工具事件帧构建，服务端历史接口不返回） */
  steps?: ToolStep[]
  /** 慢思考执行计划（仅流式期间由 plan 帧构建，服务端历史接口不返回） */
  plan?: string
}

/**
 * 工具调用步骤
 */
export interface ToolStep {
  toolCallId: string
  toolName: string
  toolArguments: string
  toolResult?: string
  toolSuccess?: boolean
  durationMs?: number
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
 * content 非空=增量文本帧；finishReason 非空=结束帧；toolCallId 非空=ReAct 工具事件帧
 * （toolArguments 有值=调用开始帧，toolResult 有值=调用结果帧）；plan 非空=慢思考计划帧。
 */
export interface SseChunk {
  content?: string
  finishReason?: string
  completionTokens?: number
  errorMessage?: string
  toolCallId?: string
  toolName?: string
  toolArguments?: string
  toolResult?: string
  toolSuccess?: boolean
  durationMs?: number
  plan?: string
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
  // 队列积压超过上限时关闭打字机，剩余内容直接透传，避免大输出时显示远远落后于模型
  const TYPEWRITER_MAX_QUEUE = 300
  let typewriterOff = false
  // 是否已收到结束帧/错误帧：流在未收到任何终止帧的情况下 EOF 时，兜底报错，避免页面永久卡在发送中
  let finished = false

  const flushChar = () => {
    timer = null
    if (charQueue.length === 0) {
      if (pendingDone) {
        pendingDone = false
        onChunk({ finishReason, completionTokens })
      }
      return
    }
    // 按队列长度自适应分批吐出：积压越多吐得越快，避免大输出逐字吐导致页面长时间不响应
    const batchSize = typewriterOff ? charQueue.length : Math.max(1, Math.ceil(charQueue.length / 20))
    onChunk({ content: charQueue.splice(0, batchSize).join('') })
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

      // 处理一行 "data: {...}"。返回 true 表示该行是终止帧（结束/错误），调用方应停止读取
      const handleDataLine = (line: string): boolean => {
        const DATA_PREFIX = 'data:'
        if (!line.startsWith(DATA_PREFIX)) return false
        const json = line.slice(DATA_PREFIX.length).trim()
        if (!json) return false
        try {
          const chunk: SseChunk = JSON.parse(json)
          if (chunk.errorMessage) {
            finished = true
            stopTimer()
            onChunk(chunk)
            return true
          }
          if (chunk.finishReason) {
            finished = true
            finishReason = chunk.finishReason
            completionTokens = chunk.completionTokens
            if (typewriterDelay > 0 && charQueue.length > 0) {
              pendingDone = true
            } else {
              onChunk({ finishReason, completionTokens })
            }
            return true
          }
          if (chunk.plan !== undefined) {
            // 慢思考计划帧：不进打字机队列、不终止读取，直接透传
            onChunk(chunk)
            return false
          }
          if (chunk.toolCallId) {
            // 工具事件帧：不进打字机队列、不终止读取，直接透传
            onChunk(chunk)
            return false
          }
          if (chunk.content) {
            if (typewriterDelay > 0 && !typewriterOff) {
              // 打字机效果：逐字加入队列（Array.from 保留 emoji 等代理对字符，split('') 会拆散它们）
              charQueue.push(...Array.from(chunk.content))
              if (charQueue.length > TYPEWRITER_MAX_QUEUE) {
                // 积压过多说明模型输出速度远超打字机，继续逐字吐会让页面长时间假死：一次性吐完并关闭打字机
                typewriterOff = true
                if (timer !== null) clearTimeout(timer)
                flushChar()
              } else if (timer === null) {
                timer = setTimeout(flushChar, typewriterDelay)
              }
            } else {
              // 关闭打字机效果（或积压超限后）：直接透传
              onChunk(chunk)
            }
          }
        } catch (e) { console.warn('[SSE] parse error', line, e) }
        return false
      }

      while (true) {
        const { done, value } = await reader.read()
        if (done) break

        buffer += decoder.decode(value, { stream: true })
        const lines = buffer.split('\n')
        buffer = lines.pop() ?? ''

        for (const line of lines) {
          if (handleDataLine(line)) return
        }
      }

      // 流 EOF 但未收到结束帧/错误帧：服务端超时或连接被切断。
      // 先尝试解析缓冲区中残留的最后一行（可能缺结尾换行），再兜底报错，避免页面永久卡在发送中
      if (!finished && handleDataLine(buffer)) return
      if (!finished) {
        stopTimer()
        onChunk({ errorMessage: '响应中断，请重试' })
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
