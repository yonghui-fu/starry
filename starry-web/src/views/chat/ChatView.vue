<script setup lang="ts">
import { ref, nextTick, onMounted } from 'vue'
import { Plus, ChatDotRound, Refresh, More, Loading, CircleCheck, CircleClose } from '@element-plus/icons-vue'
import {
  getSessionList, createSession, deleteSession,
  getMessageList, sendMessageStream,
  type ChatSessionVO, type ChatMessageVO, type SseChunk
} from '@/api/chat'
import { getAgentList, type Agent } from '@/api/agent'
import { ElMessage } from 'element-plus'
import { useConfirm } from '@/composables/useConfirm'
import { renderMessageWithThink } from '@/composables/useMarkdown'

const { confirm } = useConfirm()

// ── 状态 ─────────────────────────────────────────────
const sessions = ref<ChatSessionVO[]>([])
const currentSessionId = ref<number | null>(null)
const currentSession = ref<ChatSessionVO | null>(null)
const messages = ref<ChatMessageVO[]>([])
const inputContent = ref('')
const loadingSessions = ref(false)
const loadingMessages = ref(false)
const sending = ref(false)
const abortFn = ref<(() => void) | null>(null)
const agentOptions = ref<Agent[]>([])
const selectedAgentId = ref<number | null>(null)
const showNewSessionDlg = ref(false)
const newSessionTitle = ref('')
const messageListRef = ref<HTMLElement | null>(null)
const isAtBottom = ref(true) // 滚动策略：是否在底部

// ── 左侧会话列表 ─────────────────────────────────────
const loadSessions = async () => {
  loadingSessions.value = true
  try {
    const result = await getSessionList({ page: 1, pageSize: 100 })
    sessions.value = result.list
  } finally {
    loadingSessions.value = false
  }
}

const handleSelectSession = async (session: ChatSessionVO) => {
  if (sending.value) {
    ElMessage.warning('当前有消息正在发送，请等待')
    return
  }
  currentSessionId.value = session.id
  currentSession.value = session
  await loadMessages()
}

const handleNewSession = () => {
  newSessionTitle.value = ''
  showNewSessionDlg.value = true
}

const handleCreateSession = async () => {
  if (!selectedAgentId.value) {
    ElMessage.warning('请先选择一个 Agent')
    return
  }
  const session = await createSession({ agentId: selectedAgentId.value, title: newSessionTitle.value || '' })
  sessions.value.unshift(session)
  showNewSessionDlg.value = false
  currentSessionId.value = session.id
  currentSession.value = session
  messages.value = []
}

const handleDeleteSession = (session: ChatSessionVO) => {
  confirm(`确定删除会话「${session.title || session.id}」吗？`, async () => {
    await deleteSession(session.id!)
    sessions.value = sessions.value.filter(s => s.id !== session.id)
    if (currentSessionId.value === session.id) {
      currentSessionId.value = null
      currentSession.value = null
      messages.value = []
    }
  }).catch(() => {})
}

// ── 工具函数 ───────────────────────────────────────
/** JSON 字符串格式化展示，解析失败原样返回 */
const prettyJson = (s: string): string => {
  try {
    return JSON.stringify(JSON.parse(s), null, 2)
  } catch {
    return s
  }
}

const formatRelativeTime = (dateStr: string): string => {
  if (!dateStr) return ''
  const date = new Date(dateStr)
  const now = new Date()
  const diff = now.getTime() - date.getTime()
  const seconds = Math.floor(diff / 1000)
  const minutes = Math.floor(seconds / 60)
  const hours = Math.floor(minutes / 60)
  const days = Math.floor(hours / 24)

  if (days > 7) {
    return date.toLocaleDateString('zh-CN', { month: 'short', day: 'numeric' })
  } else if (days > 0) {
    return `${days}天前`
  } else if (hours > 0) {
    return `${hours}小时前`
  } else if (minutes > 0) {
    return `${minutes}分钟前`
  } else {
    return '刚刚'
  }
}

// ── 右侧消息区 ───────────────────────────────────────
const loadMessages = async () => {
  if (!currentSessionId.value) return
  loadingMessages.value = true
  try {
    const result = await getMessageList(currentSessionId.value, { page: 1, pageSize: 100 })
    messages.value = result.list
    isAtBottom.value = true
    scrollToBottom()
  } finally {
    loadingMessages.value = false
  }
}

// 监听滚动事件，判断是否在底部
const onMessageScroll = () => {
  if (!messageListRef.value) return
  const { scrollTop, scrollHeight, clientHeight } = messageListRef.value
  // 误差 50px 内视为在底部
  isAtBottom.value = scrollHeight - scrollTop - clientHeight < 50
}

// 仅当在底部时才滚动
const scrollToBottom = () => {
  if (!isAtBottom.value) return
  nextTick(() => {
    if (messageListRef.value) {
      messageListRef.value.scrollTop = messageListRef.value.scrollHeight
    }
  })
}

const onInputKeydown = (e: KeyboardEvent) => {
  // IME 选词未完成时，不发送
  if (e.isComposing) return
  if (e.key === 'Enter' && !e.shiftKey) {
    e.preventDefault()
    handleSend()
  }
}

// ── 流式渲染缓冲 ─────────────────────────────────────
// SSE 增量到达频率远高于渲染需要，逐块更新会让每个字符都触发一次全量 markdown
// 解析 + v-html 重建（O(n²)），大输出时主线程被拖死、页面卡死。
// 这里把增量合并进缓冲区，按固定间隔提交渲染；结束帧/错误帧到达时立即 flush，
// 保证最终内容完整。间隔越大主线程压力越小、显示颗粒越粗。
const streamBuffer = ref<{ msgIndex: number; text: string } | null>(null)
const STREAM_RENDER_INTERVAL = 100 // 流式期间最大渲染频率：100ms 一次
let streamTimer: ReturnType<typeof setTimeout> | null = null
let lastCommitAt = 0

const flushStreamBuffer = () => {
  if (streamTimer !== null) {
    clearTimeout(streamTimer)
    streamTimer = null
  }
  const pending = streamBuffer.value
  if (!pending) return
  streamBuffer.value = null
  lastCommitAt = performance.now()
  const msg = messages.value[pending.msgIndex]
  if (msg) msg.content += pending.text
  scrollToBottom()
}

const queueStreamText = (msgIndex: number, text: string) => {
  const pending = streamBuffer.value
  if (pending && pending.msgIndex === msgIndex) {
    pending.text += text
  } else {
    streamBuffer.value = { msgIndex, text }
  }
  const elapsed = performance.now() - lastCommitAt
  if (elapsed >= STREAM_RENDER_INTERVAL) {
    flushStreamBuffer()
  } else if (streamTimer === null) {
    streamTimer = setTimeout(flushStreamBuffer, STREAM_RENDER_INTERVAL - elapsed)
  }
}

const handleSend = async () => {
  const content = inputContent.value.trim()
  if (!content || !currentSessionId.value) return
  if (sending.value) {
    ElMessage.warning('当前有消息正在发送')
    return
  }

  inputContent.value = ''
  sending.value = true

  // 立即追加用户消息到列表
  const tempUserMsg: ChatMessageVO = {
    id: Date.now(),
    sessionId: currentSessionId.value,
    role: 'user',
    content,
    tokens: 0,
    finishReason: '',
    latencyMs: 0,
    createdAt: new Date().toISOString()
  }
  messages.value.push(tempUserMsg)
  scrollToBottom()

  // 追加一个空的 assistant 消息占位
  const assistantPlaceholder: ChatMessageVO = {
    id: Date.now() + 1,
    sessionId: currentSessionId.value,
    role: 'assistant',
    content: '',
    tokens: 0,
    finishReason: '',
    latencyMs: 0,
    createdAt: new Date().toISOString()
  }
  messages.value.push(assistantPlaceholder)
  const assistantIndex = messages.value.length - 1
  scrollToBottom()

  // 流式调用
  const abort = sendMessageStream(
    currentSessionId.value,
    content,
    (chunk: SseChunk) => {
      if (chunk.errorMessage) {
        flushStreamBuffer()
        ElMessage.error(chunk.errorMessage)
        // 保留已打印的部分内容，追加错误提示而不是覆盖
        const errText = '⚠️ ' + chunk.errorMessage
        const msg = messages.value[assistantIndex]
        msg.content = msg.content ? msg.content + '\n\n' + errText : errText
        msg.finishReason = 'error'
        // 出错时把仍在执行中的工具步骤标记为失败
        msg.steps?.forEach(s => {
          if (s.toolResult === undefined) {
            s.toolResult = chunk.errorMessage
            s.toolSuccess = false
          }
        })
        // 错误时始终滚动，确保看到错误信息
        isAtBottom.value = true
        scrollToBottom()
        sending.value = false
        return
      }
      if (chunk.finishReason) {
        // 先把缓冲区里的剩余内容全部渲染出来，再落结束状态
        flushStreamBuffer()
        messages.value[assistantIndex].finishReason = chunk.finishReason
        messages.value[assistantIndex].tokens = chunk.completionTokens ?? 0
        sending.value = false
        loadSessions()
      } else if (chunk.plan !== undefined) {
        // 慢思考计划帧：整帧展示在工具步骤之前
        messages.value[assistantIndex].plan = chunk.plan
        scrollToBottom()
      } else if (chunk.toolCallId && chunk.toolArguments !== undefined) {
        // 工具调用开始帧：新增步骤
        const msg = messages.value[assistantIndex]
        if (!msg.steps) msg.steps = []
        msg.steps.push({
          toolCallId: chunk.toolCallId,
          toolName: chunk.toolName ?? 'unknown',
          toolArguments: chunk.toolArguments
        })
        scrollToBottom()
      } else if (chunk.toolCallId && chunk.toolResult !== undefined) {
        // 工具调用结果帧：回填结果/成败/耗时
        const step = messages.value[assistantIndex].steps
          ?.find(s => s.toolCallId === chunk.toolCallId)
        if (step) {
          step.toolResult = chunk.toolResult
          step.toolSuccess = chunk.toolSuccess
          step.durationMs = chunk.durationMs
        }
        scrollToBottom()
      } else if (chunk.content) {
        queueStreamText(assistantIndex, chunk.content)
      }
    }
  )
  abortFn.value = abort
}

onMounted(async () => {
  await loadSessions()
  // 加载 Agent 列表供创建会话时选择
  getAgentList({ page: 1, pageSize: 100 }).then(r => {
    agentOptions.value = r.list
  })
})
</script>

<template>
  <div class="chat-layout">
    <!-- 左侧会话列表 -->
    <aside class="session-sidebar">
      <div class="sidebar-header">
        <span class="sidebar-title">会话</span>
        <el-button circle size="small" @click="handleNewSession">
          <el-icon><Plus /></el-icon>
        </el-button>
      </div>
      <div class="session-list" v-loading="loadingSessions">
        <div
          v-for="session in sessions"
          :key="session.id"
          class="session-item"
          :class="{ active: currentSessionId === session.id }"
          @click="handleSelectSession(session)"
        >
          <div class="session-info">
            <span class="session-title">{{ session.agentName || '未知 Agent' }}</span>
            <span class="session-summary">{{ (session.title || '暂无消息').slice(0, 30) }}{{ (session.title || '').length > 30 ? '…' : '' }}</span>
          </div>
          <span class="session-time-badge">{{ formatRelativeTime(session.createdAt) }}</span>
          <el-dropdown trigger="click" @command="(cmd: string) => {
            if (cmd === 'delete') handleDeleteSession(session)
          }">
            <el-icon class="more-icon" @click.stop><More /></el-icon>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="delete" style="color: var(--el-color-danger)">删除</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
        <el-empty v-if="!sessions.length && !loadingSessions" description="暂无会话" :image-size="60" />
      </div>
    </aside>

    <!-- 右侧对话区 -->
    <main class="chat-main">
      <!-- 无会话时 -->
      <div v-if="!currentSessionId" class="empty-state">
        <el-icon class="empty-icon"><ChatDotRound /></el-icon>
        <p class="empty-text">开始一段新对话</p>
        <p class="empty-hint">从左侧选择一个会话或新建对话</p>
        <el-button type="primary" style="margin-top: 16px" @click="handleNewSession">
          <el-icon><Plus /></el-icon>
          新建会话
        </el-button>
      </div>

      <!-- 有会话时 -->
      <template v-else>
        <div class="chat-header">
          <span class="chat-header-title">{{ currentSession?.title || `会话 ${currentSessionId}` }}</span>
          <el-button circle size="small" @click="loadMessages" :loading="loadingMessages">
            <el-icon><Refresh /></el-icon>
          </el-button>
        </div>

        <div class="message-list" ref="messageListRef" v-loading="loadingMessages" @scroll="onMessageScroll">
          <div v-for="msg in messages" :key="msg.id" class="message-item" :class="[msg.role, msg.finishReason === 'error' ? 'error' : '']">
            <div class="message-bubble">
              <!-- 慢思考执行计划卡片 -->
              <details v-if="msg.role === 'assistant' && msg.plan" class="plan-card" open>
                <summary>执行计划</summary>
                <pre class="plan-text">{{ msg.plan }}</pre>
              </details>
              <!-- ReAct 工具调用步骤卡片 -->
              <div v-if="msg.role === 'assistant' && msg.steps && msg.steps.length" class="tool-steps">
                <el-collapse>
                  <el-collapse-item v-for="step in msg.steps" :key="step.toolCallId" :name="step.toolCallId">
                    <template #title>
                      <div class="tool-step-title">
                        <el-icon v-if="step.toolResult === undefined" class="is-loading tool-step-icon"><Loading /></el-icon>
                        <el-icon v-else-if="step.toolSuccess" class="tool-step-icon success"><CircleCheck /></el-icon>
                        <el-icon v-else class="tool-step-icon danger"><CircleClose /></el-icon>
                        <span class="tool-step-name">{{ step.toolName }}</span>
                        <el-tag size="small" :type="step.toolResult === undefined ? 'info' : step.toolSuccess ? 'success' : 'danger'">
                          {{ step.toolResult === undefined ? '执行中' : step.toolSuccess ? '成功' : '失败' }}
                        </el-tag>
                        <span v-if="step.durationMs !== undefined" class="tool-step-duration">{{ step.durationMs }}ms</span>
                      </div>
                    </template>
                    <div class="tool-step-body">
                      <div class="tool-step-label">参数</div>
                      <pre class="tool-step-pre">{{ prettyJson(step.toolArguments) }}</pre>
                      <div class="tool-step-label">结果</div>
                      <pre class="tool-step-pre">{{ step.toolResult ?? '' }}</pre>
                    </div>
                  </el-collapse-item>
                </el-collapse>
              </div>
              <!-- 加载动画：内容为空且未结束 -->
              <div v-if="msg.role === 'assistant' && !msg.content && !msg.finishReason" class="loading-dots">
                <span></span><span></span><span></span>
              </div>
              <!-- 用户消息：纯文本 -->
              <div v-else-if="msg.role === 'user'" class="message-content">{{ msg.content }}</div>
              <!-- AI 消息：Markdown + think 渲染 -->
              <div v-else-if="msg.role === 'assistant'" class="message-content ai" v-html="renderMessageWithThink(msg.content)"></div>
              <div class="message-meta" v-if="msg.tokens > 0 || msg.finishReason">
                <span v-if="msg.tokens > 0">{{ msg.tokens }} tokens</span>
                <span v-if="msg.finishReason && msg.finishReason !== 'error'"> · {{ msg.finishReason }}</span>
              </div>
            </div>
          </div>
          <el-empty v-if="!messages.length && !loadingMessages" description="暂无消息" :image-size="60" />
        </div>

        <div class="chat-input-area">
          <el-input
            v-model="inputContent"
            type="textarea"
            :rows="3"
            placeholder="输入消息，Shift+Enter 换行，Enter 发送"
            :disabled="sending"
            @keydown="onInputKeydown"
          />
          <div class="input-actions">
            <span class="input-hint">Enter 发送，Shift+Enter 换行</span>
            <el-button type="primary" :disabled="!inputContent.trim() || sending" @click="handleSend">
              {{ sending ? '发送中...' : '发送' }}
            </el-button>
          </div>
        </div>
      </template>
    </main>

    <!-- 新建会话弹窗 -->
    <el-dialog v-model="showNewSessionDlg" title="新建会话" width="420px">
      <el-form-item label="选择 Agent" required>
        <el-select v-model="selectedAgentId" placeholder="请选择 Agent" style="width: 100%">
          <el-option v-for="a in agentOptions" :key="a.id" :label="a.name" :value="a.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="会话标题（可选）">
        <el-input v-model="newSessionTitle" placeholder="留空则自动生成" maxlength="200" />
      </el-form-item>
      <template #footer>
        <el-button @click="showNewSessionDlg = false">取消</el-button>
        <el-button type="primary" :disabled="!selectedAgentId" @click="handleCreateSession">创建</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.chat-layout {
  display: flex;
  height: calc(100vh - var(--header-height, 56px));
  overflow: hidden;
}

/* ── 左侧边栏 ── */
.session-sidebar {
  width: 260px;
  min-width: 260px;
  background: var(--bg-surface, #ffffff);
  border-right: 1px solid var(--el-border-color-light, #e4e4e7);
  display: flex;
  flex-direction: column;
}

.sidebar-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px;
  border-bottom: 1px solid var(--el-border-color-light, #e4e4e7);
}

.sidebar-title {
  font-weight: 600;
  font-size: 15px;
}

.session-list {
  flex: 1;
  overflow-y: auto;
  padding: 8px;
}

.session-item {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  padding: 10px 12px;
  border-radius: 8px;
  cursor: pointer;
  margin-bottom: 2px;
  transition: background 0.15s;
  gap: 8px;
}

.session-item:hover {
  background: var(--el-fill-color-light, #f5f5f5);
}

.session-item.active {
  background: var(--el-color-primary-light-9, #ecf5ff);
}

.session-time-badge {
  font-size: 11px;
  color: var(--el-text-color-secondary, #909399);
  min-width: 50px;
  text-align: center;
  padding-top: 2px;
  flex-shrink: 0;
}

.session-info {
  display: flex;
  flex-direction: column;
  overflow: hidden;
  flex: 1;
  min-width: 0;
}

.session-title {
  font-size: 14px;
  font-weight: 500;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  color: var(--el-text-color-primary, #18181b);
}

.session-summary {
  font-size: 12px;
  color: var(--el-text-color-secondary, #909399);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  margin-top: 2px;
}

.more-icon {
  opacity: 0;
  cursor: pointer;
  font-size: 14px;
  color: var(--el-text-color-secondary, #909399);
  transition: opacity 0.15s;
  flex-shrink: 0;
}

.session-item:hover .more-icon {
  opacity: 1;
}

/* ── 右侧主区 ── */
.chat-main {
  flex: 1;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  background: var(--bg-base, #fafafa);
}

.empty-state {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
}

.empty-icon {
  font-size: 48px;
  color: var(--el-text-color-secondary, #909399);
  margin-bottom: 16px;
}

.empty-text {
  font-size: 16px;
  font-weight: 500;
  color: var(--el-text-color-primary, #18181b);
  margin: 0 0 8px;
}

.empty-hint {
  font-size: 14px;
  color: var(--el-text-color-secondary, #909399);
  margin: 0;
}

/* ── 聊天头部 ── */
.chat-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 20px;
  background: var(--bg-surface, #ffffff);
  border-bottom: 1px solid var(--el-border-color-light, #e4e4e7);
}

.chat-header-title {
  font-weight: 600;
  font-size: 15px;
}

/* ── 消息列表 ── */
.message-list {
  flex: 1;
  overflow-y: auto;
  padding: 20px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.message-item {
  display: flex;
  flex-direction: column;
}

.message-item.user {
  align-items: flex-end;
}

.message-item.assistant {
  align-items: flex-start;
}

.message-bubble {
  max-width: 72%;
  padding: 8px 12px;
  border-radius: 10px;
  line-height: 1.6;
}

.message-item.user .message-bubble {
  background: var(--el-color-primary, #409eff);
  color: #fff;
  border-bottom-right-radius: 4px;
}

.message-item.assistant .message-bubble {
  background: var(--bg-surface, #ffffff);
  color: var(--el-text-color-primary, #18181b);
  border-bottom-left-radius: 4px;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.06);
}

/* 错误状态 */
.message-item.error .message-bubble {
  background: var(--el-color-danger-light-9, #fef0f0);
  color: var(--el-color-danger, #f56c6c);
  border-bottom-left-radius: 4px;
}

/* 加载动画 */
.loading-dots {
  display: flex;
  gap: 4px;
  padding: 4px 0;
}

.loading-dots span {
  width: 6px;
  height: 6px;
  background: var(--el-text-color-secondary, #909399);
  border-radius: 50%;
  animation: loading-bounce 1.4s ease-in-out infinite;
}

.loading-dots span:nth-child(1) { animation-delay: 0s; }
.loading-dots span:nth-child(2) { animation-delay: 0.2s; }
.loading-dots span:nth-child(3) { animation-delay: 0.4s; }

@keyframes loading-bounce {
  0%, 80%, 100% {
    transform: scale(0.6);
    opacity: 0.5;
  }
  40% {
    transform: scale(1);
    opacity: 1;
  }
}

/* ── 慢思考执行计划卡片 ── */
.plan-card {
  margin-bottom: 8px;
}

.plan-card summary {
  cursor: pointer;
  font-size: 13px;
  font-weight: 500;
  color: var(--el-text-color-regular, #606266);
  background: var(--el-fill-color-light, #f5f5f5);
  border-radius: 6px;
  padding: 4px 10px;
  user-select: none;
}

.plan-text {
  margin: 0;
  padding: 6px 10px;
  background: var(--el-fill-color-light, #f5f5f5);
  border-radius: 0 0 6px 6px;
  font-size: 12px;
  color: var(--el-text-color-secondary, #909399);
  white-space: pre-wrap;
  word-break: break-word;
  max-height: 300px;
  overflow-y: auto;
  font-family: inherit;
}

/* ── ReAct 工具调用步骤卡片 ── */
.tool-steps {
  margin-bottom: 8px;
}

.tool-steps :deep(.el-collapse) {
  border: none;
}

.tool-steps :deep(.el-collapse-item__header) {
  height: auto;
  min-height: 32px;
  line-height: 1.6;
  border-bottom: none;
  background: var(--el-fill-color-light, #f5f5f5);
  border-radius: 6px;
  padding: 4px 10px;
}

.tool-steps :deep(.el-collapse-item__wrap) {
  border-bottom: none;
}

.tool-steps :deep(.el-collapse-item__content) {
  padding-bottom: 6px;
}

.tool-step-title {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
}

.tool-step-icon {
  flex-shrink: 0;
}

.tool-step-icon.success {
  color: var(--el-color-success, #67c23a);
}

.tool-step-icon.danger {
  color: var(--el-color-danger, #f56c6c);
}

.tool-step-name {
  font-weight: 500;
}

.tool-step-duration {
  color: var(--el-text-color-secondary, #909399);
  font-size: 12px;
}

.tool-step-body {
  font-size: 12px;
}

.tool-step-label {
  color: var(--el-text-color-secondary, #909399);
  margin: 6px 0 2px;
}

.tool-step-pre {
  margin: 0;
  padding: 6px 8px;
  background: var(--el-fill-color-light, #f5f5f5);
  border-radius: 4px;
  white-space: pre-wrap;
  word-break: break-all;
  max-height: 200px;
  overflow-y: auto;
  font-family: inherit;
}

.message-content {
  white-space: pre-wrap;
  word-break: break-word;
  font-size: 14px;
  line-height: 1.6;
}

/* AI 消息是渲染好的 HTML，去掉 pre-wrap 避免把块元素间的换行符渲染成可见空行 */
.message-content.ai {
  white-space: normal;
}

/* Markdown 渲染样式 */
.message-content :deep(a) {
  color: var(--el-color-primary, #409eff);
  text-decoration: none;
}

.message-content :deep(a:hover) {
  text-decoration: underline;
}

.message-content :deep(code) {
  background: var(--el-fill-color-light, #f5f5f5);
  padding: 2px 6px;
  border-radius: 4px;
  font-size: 13px;
  font-family: 'Fira Code', 'Consolas', monospace;
}

.message-content :deep(pre) {
  background: #1e1e1e;
  border-radius: 6px;
  padding: 8px 12px;
  margin: 6px 0;
  overflow-x: auto;
}

.message-content :deep(pre code) {
  background: transparent;
  padding: 0;
  color: #d4d4d4;
  font-size: 13px;
  line-height: 1.55;
  font-family: 'Fira Code', 'Consolas', monospace;
}

.message-content :deep(ul),
.message-content :deep(ol) {
  margin: 0;
  padding-left: 20px;
}

.message-content :deep(li) {
  margin: 0;
}

.message-content :deep(h1),
.message-content :deep(h2),
.message-content :deep(h3),
.message-content :deep(h4),
.message-content :deep(h5),
.message-content :deep(h6) {
  margin: 0;
  font-weight: 600;
  line-height: 1.4;
}

.message-content :deep(h1) { font-size: 18px; }
.message-content :deep(h2) { font-size: 16px; }
.message-content :deep(h3) { font-size: 15px; }
.message-content :deep(h4) { font-size: 14px; }

/* 块级元素统一只加顶部 margin（lobotomized owl） */
.message-content :deep(h1) + *,
.message-content :deep(h2) + *,
.message-content :deep(h3) + *,
.message-content :deep(h4) + *,
.message-content :deep(h5) + *,
.message-content :deep(h6) + *,
.message-content :deep(p) + *,
.message-content :deep(ul) + *,
.message-content :deep(ol) + *,
.message-content :deep(pre) + *,
.message-content :deep(blockquote) + *,
.message-content :deep(table) + *,
.message-content :deep(hr) + * {
  margin-top: 4px;
}

.message-content :deep(blockquote) {
  margin: 8px 0;
  padding: 8px 12px;
  border-left: 3px solid var(--el-border-color, #dcdfe6);
  background: var(--el-fill-color-light, #f5f5f5);
  border-radius: 0 4px 4px 0;
}

.message-content :deep(p) {
  margin: 0;
}

.message-content :deep(p:first-child) {
  margin-top: 0;
}

.message-content :deep(p:last-child) {
  margin-bottom: 0;
}

.message-content :deep(table) {
  border-collapse: collapse;
  margin: 8px 0;
  width: 100%;
}

.message-content :deep(th),
.message-content :deep(td) {
  border: 1px solid var(--el-border-color, #dcdfe6);
  padding: 6px 12px;
  text-align: left;
}

.message-content :deep(th) {
  background: var(--el-fill-color-light, #f5f5f5);
}

.message-content :deep(hr) {
  border: none;
  border-top: 1px solid var(--el-border-color, #dcdfe6);
  margin: 12px 0;
}

.message-meta {
  font-size: 12px;
  color: var(--el-text-color-secondary, #909399);
  margin-top: 4px;
}

.message-item.user .message-meta {
  color: rgba(255, 255, 255, 0.75);
}

/* Think 标签样式 */
.message-content :deep(.think-text) {
  color: var(--el-text-color-secondary, #909399);
  font-size: 12px;
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-word;
  margin-bottom: 4px;
}

.message-content :deep(.message-text) {
  /* 正常消息文本 */
}

/* ── 输入区 ── */
.chat-input-area {
  padding: 16px 20px;
  background: var(--bg-surface, #ffffff);
  border-top: 1px solid var(--el-border-color-light, #e4e4e7);
}

.input-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 8px;
}

.input-hint {
  font-size: 12px;
  color: var(--el-text-color-secondary, #909399);
}
</style>
