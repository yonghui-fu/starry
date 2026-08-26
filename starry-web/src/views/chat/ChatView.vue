<script setup lang="ts">
import { ref, nextTick, onMounted } from 'vue'
import { Plus, ChatDotRound, Refresh, More } from '@element-plus/icons-vue'
import {
  getSessionList, createSession, deleteSession, archiveSession,
  getMessageList, sendMessageStream,
  type ChatSessionVO, type ChatMessageVO, type SseChunk
} from '@/api/chat'
import { getAgentList, type Agent } from '@/api/agent'
import { ElMessage } from 'element-plus'
import { useConfirm } from '@/composables/useConfirm'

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

const handleArchiveSession = (session: ChatSessionVO) => {
  confirm(`确定归档会话「${session.title || session.id}」吗？`, async () => {
    await archiveSession(session.id!)
    sessions.value = sessions.value.filter(s => s.id !== session.id)
    if (currentSessionId.value === session.id) {
      currentSessionId.value = null
      currentSession.value = null
      messages.value = []
    }
    ElMessage.success('已归档')
  }).catch(() => {})
}

// ── 右侧消息区 ───────────────────────────────────────
const loadMessages = async () => {
  if (!currentSessionId.value) return
  loadingMessages.value = true
  try {
    const result = await getMessageList(currentSessionId.value, { page: 1, pageSize: 100 })
    messages.value = result.list
    scrollToBottom()
  } finally {
    loadingMessages.value = false
  }
}

const scrollToBottom = () => {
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
      console.debug('[chat] chunk', JSON.stringify(chunk))
      if (chunk.errorMessage) {
        ElMessage.error(chunk.errorMessage)
        messages.value[assistantIndex].content = '⚠️ ' + chunk.errorMessage
        scrollToBottom()
        sending.value = false
        return
      }
      if (chunk.finishReason) {
        messages.value[assistantIndex].finishReason = chunk.finishReason
        messages.value[assistantIndex].tokens = chunk.completionTokens ?? 0
        sending.value = false
      } else if (chunk.content) {
        console.debug('[chat] appending', chunk.content.length, 'chars, current total:', messages.value[assistantIndex].content.length)
        messages.value[assistantIndex].content += chunk.content
        scrollToBottom()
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
            <span class="session-title">{{ session.title || `会话 ${session.id}` }}</span>
            <span class="session-time">{{ session.createdAt?.slice(0, 16).replace('T', ' ') }}</span>
          </div>
          <el-dropdown trigger="click" @command="(cmd: string) => {
            if (cmd === 'archive') handleArchiveSession(session)
            if (cmd === 'delete') handleDeleteSession(session)
          }">
            <el-icon class="more-icon" @click.stop><More /></el-icon>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="archive">归档</el-dropdown-item>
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

        <div class="message-list" ref="messageListRef" v-loading="loadingMessages">
          <div v-for="msg in messages" :key="msg.id" class="message-item" :class="msg.role">
            <div class="message-bubble">
              <div class="message-content">{{ msg.content }}</div>
              <div class="message-meta" v-if="msg.tokens > 0 || msg.finishReason">
                <span v-if="msg.tokens > 0">{{ msg.tokens }} tokens</span>
                <span v-if="msg.finishReason"> · {{ msg.finishReason }}</span>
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
  align-items: center;
  justify-content: space-between;
  padding: 10px 12px;
  border-radius: 8px;
  cursor: pointer;
  margin-bottom: 2px;
  transition: background 0.15s;
}

.session-item:hover {
  background: var(--el-fill-color-light, #f5f5f5);
}

.session-item.active {
  background: var(--el-color-primary-light-9, #ecf5ff);
}

.session-info {
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.session-title {
  font-size: 14px;
  font-weight: 500;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.session-time {
  font-size: 12px;
  color: var(--el-text-color-secondary, #909399);
  margin-top: 2px;
}

.more-icon {
  opacity: 0;
  cursor: pointer;
  font-size: 14px;
  color: var(--el-text-color-secondary, #909399);
  transition: opacity 0.15s;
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
  gap: 16px;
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
  padding: 10px 14px;
  border-radius: 12px;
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

.message-content {
  white-space: pre-wrap;
  word-break: break-word;
  font-size: 14px;
}

.message-meta {
  font-size: 12px;
  color: var(--el-text-color-secondary, #909399);
  margin-top: 4px;
}

.message-item.user .message-meta {
  color: rgba(255, 255, 255, 0.75);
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
