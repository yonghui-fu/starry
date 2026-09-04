<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowLeft, QuestionFilled } from '@element-plus/icons-vue'
import { getMcpServerDetail, debugMcpTool, type McpServer, type McpTool } from '@/api/mcp'
import { ElMessage } from 'element-plus'

const route = useRoute()
const router = useRouter()
const serverId = Number(route.params.id)

// ── 详情 ─────────────────────────────────────────────
const loading = ref(false)
const server = ref<McpServer | null>(null)
const tools = ref<McpTool[]>([])
const activeTab = ref('basic')

// ── 调试 ─────────────────────────────────────────────
const selectedTool = ref<McpTool | null>(null)
const formValues = ref<Record<string, any>>({})
const calling = ref(false)

interface SchemaProperty {
  type?: string
  description?: string
  default?: any
  [key: string]: any
}

/** 当前选中工具的入参字段列表 */
const schemaProps = computed<Array<{ name: string; prop: SchemaProperty }>>(() => {
  const properties = selectedTool.value?.inputSchema?.properties
  if (!properties || typeof properties !== 'object') return []
  return Object.entries(properties as Record<string, SchemaProperty>).map(([name, prop]) => ({ name, prop }))
})

/** 必填字段名列表 */
const requiredNames = computed<string[]>(() => {
  const required = selectedTool.value?.inputSchema?.required
  return Array.isArray(required) ? required.filter((n: any) => typeof n === 'string') : []
})

interface DebugRecord {
  toolName: string
  time?: string
  elapsedMs?: number
  result?: string
  error?: string
  arguments: Record<string, any>
}

interface DisplayResult {
  elapsedMs?: number
  content?: string
  error?: string
}

/** 最近 5 次调用记录（内存保留，不持久化） */
const history = ref<DebugRecord[]>([])
const displayResult = ref<DisplayResult | null>(null)

onMounted(async () => {
  loading.value = true
  try {
    const detail = await getMcpServerDetail(serverId)
    server.value = detail.server
    tools.value = detail.tools || []
  } catch {
    ElMessage.error('获取 MCP Server 详情失败')
  } finally {
    loading.value = false
  }
})

const goBack = () => router.push('/mcp')

// ── 调试交互 ─────────────────────────────────────────
const selectTool = (tool: McpTool) => {
  selectedTool.value = tool
  // 根据 inputSchema 初始化表单值
  formValues.value = {}
  for (const { name, prop } of schemaProps.value) {
    if (prop.type === 'boolean') {
      formValues.value[name] = prop.default ?? false
    } else if (prop.type === 'number' || prop.type === 'integer') {
      formValues.value[name] = prop.default
    } else {
      formValues.value[name] = prop.default ?? ''
    }
  }
}

/** 校验必填并组装 arguments；返回 null 表示校验失败 */
const buildArguments = (): Record<string, any> | null => {
  const missing = requiredNames.value.filter((name) => {
    const v = formValues.value[name]
    return v === undefined || v === null || v === ''
  })
  if (missing.length > 0) {
    ElMessage.warning(`请填写必填参数：${missing.join('、')}`)
    return null
  }

  const args: Record<string, any> = {}
  for (const { name, prop } of schemaProps.value) {
    const v = formValues.value[name]
    if (v === undefined || v === null || v === '') continue
    if (prop.type === 'object' || prop.type === 'array') {
      try {
        args[name] = JSON.parse(v)
      } catch {
        ElMessage.warning(`参数 ${name} 不是合法 JSON`)
        return null
      }
    } else {
      args[name] = v
    }
  }
  return args
}

const handleInvoke = async () => {
  if (!selectedTool.value || calling.value) return
  const args = buildArguments()
  if (args === null) return

  calling.value = true
  try {
    const res = await debugMcpTool(serverId, {
      toolName: selectedTool.value.name,
      arguments: args
    })
    displayResult.value = { elapsedMs: res.elapsedMs, content: res.result }
    pushHistory({ toolName: selectedTool.value.name, elapsedMs: res.elapsedMs, result: res.result, arguments: args })
  } catch (e: any) {
    const message = e?.response?.data?.message || e?.message || '调用失败'
    displayResult.value = { error: message }
    pushHistory({ toolName: selectedTool.value.name, error: message, arguments: args })
  } finally {
    calling.value = false
  }
}

/** 写入历史并只保留最近 5 条 */
const pushHistory = (record: DebugRecord) => {
  record.time = new Date().toLocaleTimeString()
  history.value.unshift(record)
  if (history.value.length > 5) {
    history.value = history.value.slice(0, 5)
  }
}

const showHistory = (record: DebugRecord) => {
  displayResult.value = {
    elapsedMs: record.elapsedMs,
    content: record.result,
    error: record.error
  }
}
</script>

<template>
  <div class="page-content">
    <!-- 顶部导航 -->
    <div class="page-header">
      <div class="header-left">
        <el-button text @click="goBack">
          <el-icon><ArrowLeft /></el-icon>
          返回 MCP Server 列表
        </el-button>
        <div>
          <h1 class="page-title">{{ server?.name || 'MCP Server 详情' }}</h1>
          <p class="page-desc">{{ server?.endpoint }}</p>
        </div>
      </div>
    </div>

    <div v-loading="loading" class="detail-body">
      <el-tabs v-model="activeTab">
        <!-- 基本信息 -->
        <el-tab-pane label="基本信息" name="basic">
          <el-descriptions :column="2" border>
            <el-descriptions-item label="名称">{{ server?.name }}</el-descriptions-item>
            <el-descriptions-item label="状态">
              <el-tag :type="server?.enabled === 1 ? 'success' : 'info'" size="small">
                {{ server?.enabled === 1 ? '启用' : '禁用' }}
              </el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="端点地址" :span="2">{{ server?.endpoint }}</el-descriptions-item>
            <el-descriptions-item label="描述" :span="2">{{ server?.description || '—' }}</el-descriptions-item>
            <el-descriptions-item label="工具数">{{ tools.length }}</el-descriptions-item>
            <el-descriptions-item label="创建时间">{{ server?.createdAt }}</el-descriptions-item>
          </el-descriptions>

          <div class="section-title">工具列表（{{ tools.length }}）</div>
          <el-table :data="tools" size="small">
            <el-table-column prop="name" label="工具名称" width="220" />
            <el-table-column prop="description" label="描述" show-overflow-tooltip />
            <el-table-column label="入参 Schema" width="100">
              <template #default="{ row }">
                <el-popover placement="left" width="480" trigger="click">
                  <template #reference>
                    <el-button type="primary" link size="small">查看</el-button>
                  </template>
                  <pre class="schema-json">{{ JSON.stringify(row.inputSchema, null, 2) }}</pre>
                </el-popover>
              </template>
            </el-table-column>
          </el-table>
          <el-empty
            v-if="tools.length === 0"
            description="暂无工具，请返回列表页点击「测试」同步工具列表"
            :image-size="60"
          />
        </el-tab-pane>

        <!-- 调试 -->
        <el-tab-pane label="调试" name="debug">
          <div class="debug-layout">
            <!-- 左侧：工具列表 -->
            <div class="tool-panel">
              <div class="panel-title">工具列表</div>
              <div
                v-for="tool in tools"
                :key="tool.id"
                class="tool-item"
                :class="{ selected: selectedTool?.id === tool.id }"
                @click="selectTool(tool)"
              >
                <div class="tool-item-name">{{ tool.name }}</div>
                <div class="tool-item-desc">{{ tool.description || '—' }}</div>
              </div>
              <el-empty
                v-if="tools.length === 0"
                description="暂无工具，请返回列表页点击「测试」同步工具列表"
                :image-size="60"
              />
            </div>

            <!-- 右侧：调试面板 -->
            <div class="debug-panel">
              <template v-if="selectedTool">
                <div class="panel-title">{{ selectedTool.name }}</div>

                <!-- 工具描述 -->
                <div class="panel-desc">
                  <div class="panel-desc-title">工具描述</div>
                  <div class="panel-desc-text">{{ selectedTool.description || '（该工具没有描述）' }}</div>
                </div>

                <!-- 参数表单（根据 inputSchema 动态渲染） -->
                <div class="panel-form" v-if="schemaProps.length > 0">
                  <div class="panel-desc-title">参数</div>
                  <el-form-item
                    v-for="{ name, prop } in schemaProps"
                    :key="name"
                    :required="requiredNames.includes(name)"
                  >
                    <template #label>
                      <span class="prop-name">{{ name }}</span>
                      <el-tooltip v-if="prop.description" :content="prop.description" placement="top">
                        <el-icon class="prop-info"><QuestionFilled /></el-icon>
                      </el-tooltip>
                    </template>
                    <el-input
                      v-if="!prop.type || prop.type === 'string'"
                      v-model="formValues[name]"
                      :placeholder="prop.description || '请输入'"
                    />
                    <el-input-number
                      v-else-if="prop.type === 'number' || prop.type === 'integer'"
                      v-model="formValues[name]"
                      :controls="false"
                      style="width: 100%"
                    />
                    <el-switch
                      v-else-if="prop.type === 'boolean'"
                      v-model="formValues[name]"
                    />
                    <el-input
                      v-else
                      v-model="formValues[name]"
                      type="textarea"
                      :rows="3"
                      placeholder='JSON，例如 {"key": "value"}'
                    />
                  </el-form-item>
                </div>
                <div v-else class="panel-form-empty">该工具无入参，可直接调用</div>

                <!-- 调用按钮 -->
                <div class="panel-actions">
                  <el-button type="primary" :loading="calling" @click="handleInvoke">
                    调用工具
                  </el-button>
                </div>

                <!-- 结果展示 -->
                <div class="panel-desc-title">调用结果</div>
                <div v-if="displayResult" class="result-area">
                  <div class="result-meta">
                    <el-tag :type="displayResult.error ? 'danger' : 'success'" size="small">
                      {{ displayResult.error ? '调用失败' : '调用成功' }}
                    </el-tag>
                    <span v-if="displayResult.elapsedMs != null" class="result-elapsed">
                      耗时 {{ displayResult.elapsedMs }} ms
                    </span>
                  </div>
                  <pre class="result-content" :class="{ 'result-error': displayResult.error }">{{
                    displayResult.error || displayResult.content || '（无返回内容）'
                  }}</pre>
                </div>
                <div v-else-if="!calling" class="result-empty">选择参数后点击「调用工具」查看返回结果</div>

                <!-- 最近调用记录 -->
                <div class="panel-desc-title">最近调用</div>
                <div v-if="history.length > 0" class="history-list">
                  <div v-for="(item, i) in history" :key="i" class="history-item" @click="showHistory(item)">
                    <el-tag :type="item.error ? 'danger' : 'success'" size="small">
                      {{ item.error ? '失败' : '成功' }}
                    </el-tag>
                    <span class="history-tool">{{ item.toolName }}</span>
                    <span class="history-time">{{ item.time }}</span>
                    <span class="history-elapsed">{{ item.elapsedMs != null ? `${item.elapsedMs} ms` : '—' }}</span>
                  </div>
                </div>
                <div v-else class="result-empty">暂无调用记录</div>
              </template>

              <el-empty v-else description="请从左侧选择一个工具开始调试" :image-size="60" />
            </div>
          </div>
        </el-tab-pane>
      </el-tabs>
    </div>
  </div>
</template>

<style scoped>
.page-content {
  padding: var(--page-padding, 24px);
  min-height: calc(100vh - var(--header-height, 56px));
  background: var(--bg-base, #fafafa);
}

.page-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-4, 16px);
  margin-bottom: var(--space-4, 16px);
}

.header-left {
  display: flex;
  align-items: center;
  gap: var(--space-4, 16px);
}

.page-title {
  font-size: var(--text-2xl, 24px);
  font-weight: 600;
  color: var(--text-primary, #18181b);
  letter-spacing: var(--tracking-tight, -0.02em);
  line-height: var(--leading-tight, 1.25);
  margin: 0 0 6px 0;
}

.page-desc {
  font-size: var(--text-sm, 12px);
  color: var(--text-secondary, #52525b);
  margin: 0;
  line-height: var(--leading-normal, 1.5);
}

.detail-body {
  background: #fff;
  border-radius: var(--radius-lg, 12px);
  padding: var(--space-4, 16px);
  min-height: 400px;
}

.section-title {
  font-size: var(--text-base, 14px);
  font-weight: 600;
  color: var(--text-primary, #18181b);
  margin: var(--space-5, 20px) 0 var(--space-3, 12px);
}

.schema-json {
  margin: 0;
  max-height: 320px;
  overflow: auto;
  font-size: 12px;
  line-height: 1.6;
  color: var(--text-primary, #18181b);
  white-space: pre-wrap;
  word-break: break-all;
}

/* ── 调试布局 ─────────────────────────────────────── */
.debug-layout {
  display: flex;
  gap: var(--space-4, 16px);
  align-items: flex-start;
}

.tool-panel {
  width: 300px;
  flex-shrink: 0;
  border: 1px solid var(--border-color, #e4e4e7);
  border-radius: var(--radius-lg, 12px);
  padding: var(--space-3, 12px);
  max-height: 640px;
  overflow-y: auto;
}

.panel-title {
  font-size: var(--text-base, 14px);
  font-weight: 600;
  color: var(--text-primary, #18181b);
  margin-bottom: var(--space-3, 12px);
}

.tool-item {
  padding: var(--space-3, 12px);
  border-radius: var(--radius-md, 8px);
  cursor: pointer;
  transition: background 0.15s;
}

.tool-item:hover {
  background: var(--bg-hover, #f4f4f5);
}

.tool-item.selected {
  background: var(--color-primary-light, #e8f0fe);
  outline: 1px solid var(--color-primary, #409eff);
}

.tool-item-name {
  font-size: var(--text-sm, 13px);
  font-weight: 500;
  color: var(--text-primary, #18181b);
  margin-bottom: 4px;
}

.tool-item-desc {
  font-size: var(--text-xs, 12px);
  color: var(--text-secondary, #52525b);
  overflow: hidden;
  text-overflow: ellipsis;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.debug-panel {
  flex: 1;
  min-width: 0;
  border: 1px solid var(--border-color, #e4e4e7);
  border-radius: var(--radius-lg, 12px);
  padding: var(--space-5, 20px);
  min-height: 480px;
}

.panel-desc {
  background: var(--bg-base, #fafafa);
  border: 1px solid var(--border-color, #e4e4e7);
  border-radius: var(--radius-md, 8px);
  padding: var(--space-3, 12px);
  margin-bottom: var(--space-4, 16px);
}

.panel-desc-title {
  font-size: var(--text-sm, 13px);
  font-weight: 600;
  color: var(--text-primary, #18181b);
  margin-bottom: 6px;
}

.panel-desc-text {
  font-size: var(--text-sm, 13px);
  color: var(--text-secondary, #52525b);
  line-height: var(--leading-normal, 1.5);
  white-space: pre-wrap;
  word-break: break-word;
}

.panel-form {
  margin-bottom: var(--space-3, 12px);
}

.panel-form-empty {
  font-size: var(--text-sm, 13px);
  color: var(--text-tertiary, #a1a1aa);
  margin-bottom: var(--space-4, 16px);
}

.prop-name {
  font-family: var(--font-mono, ui-monospace, monospace);
  font-size: var(--text-sm, 13px);
}

.prop-info {
  margin-left: 4px;
  color: var(--text-tertiary, #a1a1aa);
  font-size: 13px;
  vertical-align: -2px;
}

.panel-actions {
  margin-bottom: var(--space-4, 16px);
}

.result-area {
  border: 1px solid var(--border-color, #e4e4e7);
  border-radius: var(--radius-md, 8px);
  padding: var(--space-3, 12px);
  margin-bottom: var(--space-4, 16px);
}

.result-meta {
  display: flex;
  align-items: center;
  gap: var(--space-3, 12px);
  margin-bottom: var(--space-2, 8px);
}

.result-elapsed {
  font-size: var(--text-xs, 12px);
  color: var(--text-secondary, #52525b);
}

.result-content {
  margin: 0;
  max-height: 260px;
  overflow: auto;
  font-size: 12px;
  line-height: 1.6;
  color: var(--text-primary, #18181b);
  white-space: pre-wrap;
  word-break: break-all;
}

.result-error {
  color: var(--color-danger, #f56c6c);
}

.result-empty {
  font-size: var(--text-sm, 13px);
  color: var(--text-tertiary, #a1a1aa);
  margin-bottom: var(--space-4, 16px);
}

.history-list {
  display: flex;
  flex-direction: column;
  gap: var(--space-2, 8px);
}

.history-item {
  display: flex;
  align-items: center;
  gap: var(--space-3, 12px);
  padding: var(--space-2, 8px) var(--space-3, 12px);
  border: 1px solid var(--border-color, #e4e4e7);
  border-radius: var(--radius-md, 8px);
  cursor: pointer;
}

.history-item:hover {
  background: var(--bg-hover, #f4f4f5);
}

.history-tool {
  font-size: var(--text-sm, 13px);
  font-weight: 500;
  color: var(--text-primary, #18181b);
}

.history-time {
  font-size: var(--text-xs, 12px);
  color: var(--text-tertiary, #a1a1aa);
}

.history-elapsed {
  margin-left: auto;
  font-size: var(--text-xs, 12px);
  color: var(--text-secondary, #52525b);
}
</style>
