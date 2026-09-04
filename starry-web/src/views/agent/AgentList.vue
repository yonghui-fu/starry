<script setup lang="ts">
import { computed, ref } from 'vue'
import { Plus } from '@element-plus/icons-vue'
import { getAgentList, getAgentDetail, createAgent, updateAgent, deleteAgent, replaceAgentTools, type Agent, type AgentCreateDTO, type AgentUpdateDTO } from '@/api/agent'
import { getProviderList } from '@/api/provider'
import { getKnowledgeBaseList } from '@/api/knowledge'
import { getWorkflowList } from '@/api/workflow'
import { getAvailableMcpTools, type McpToolListItem } from '@/api/mcp'
import { ElMessage } from 'element-plus'
import StarryTable from '@/components/StarryTable.vue'
import StarryFormDialog from '@/components/StarryFormDialog.vue'
import { useConfirm } from '@/composables/useConfirm'
import { notifySuccess } from '@/utils/notify'

const tableRef = ref<any>()
const dialogRef = ref<any>()
const dialogVisible = ref(false)
const toolsDialogVisible = ref(false)
const editingAgentId = ref<number | undefined>()
const toolsLoading = ref(false)
const savingTools = ref(false)
const availableTools = ref<McpToolListItem[]>([])
const selectedToolIds = ref<number[]>([])
const editingAgent = ref<AgentCreateDTO | undefined>()
const modelConfigOptions = ref<{ label: string; value: number }[]>([])
const knowledgeBaseOptions = ref<{ label: string; value: number }[]>([])
const workflowOptions = ref<{ label: string; value: number }[]>([])

const { confirm } = useConfirm()

const columns = [
  { label: '名称', prop: 'name', width: 160 },
  { label: '描述', prop: 'description', class: 'hidden-col' },
  { label: '模型配置ID', prop: 'modelConfigId', width: 120 },
  { label: '温度', prop: 'temperature', width: 80 },
  { label: '最大Token', prop: 'maxTokens', width: 100 },
  { label: '上下文轮次', prop: 'maxContextTurns', width: 120 },
  { label: '状态', prop: 'enabled', width: 80, slot: 'status' },
  { label: '创建时间', prop: 'createdAt', width: 180, class: 'hidden-col' },
  { label: '操作', width: 200, slot: 'action' }
]

// 加载模型配置选项
const loadModelConfigOptions = async () => {
  try {
    const result = await getProviderList({ page: 1, pageSize: 100 })
    const options: { label: string; value: number }[] = []
    result.list.forEach((p: any) => {
      if (p.modelList?.length) {
        p.modelList.forEach((m: any) => {
          options.push({ label: `${p.name} / ${m.name}`, value: m.id })
        })
      }
    })
    modelConfigOptions.value = options
  } catch {
    modelConfigOptions.value = []
  }
}

const loadKnowledgeBaseOptions = async () => {
  try {
    const result = await getKnowledgeBaseList({ page: 1, pageSize: 100 })
    knowledgeBaseOptions.value = result.list.map((kb: any) => ({
      label: kb.name,
      value: kb.id
    }))
  } catch {
    knowledgeBaseOptions.value = []
  }
}

const loadWorkflowOptions = async () => {
  try {
    const result = await getWorkflowList({ page: 1, pageSize: 100 })
    workflowOptions.value = result.list.map((w: any) => ({
      label: w.name,
      value: w.id
    }))
  } catch {
    workflowOptions.value = []
  }
}

const handleEdit = async (row: Agent) => {
  editingAgentId.value = row.id
  editingAgent.value = {
    name: row.name,
    description: row.description,
    systemPrompt: row.systemPrompt,
    modelConfigId: row.modelConfigId,
    temperature: row.temperature,
    maxTokens: row.maxTokens,
    maxContextTurns: row.maxContextTurns,
    knowledgeBaseId: row.knowledgeBaseId,
    workflowId: row.workflowId,
    enabled: row.enabled
  }
  dialogVisible.value = true
  setTimeout(() => dialogRef.value?.open(editingAgent.value))
}

const handleAdd = () => {
  editingAgentId.value = undefined
  editingAgent.value = {
    name: '',
    description: '',
    systemPrompt: '',
    modelConfigId: undefined,
    temperature: 0.7,
    maxTokens: 2048,
    maxContextTurns: 10,
    knowledgeBaseId: undefined,
    workflowId: undefined,
    enabled: 1
  }
  dialogVisible.value = true
  setTimeout(() => dialogRef.value?.open(editingAgent.value))
}

const handleDelete = (row: Agent) => {
  confirm(`确定删除 Agent「${row.name}」吗？`, async () => {
    await deleteAgent(row.id!)
    notifySuccess('删除成功')
    tableRef.value?.refresh()
  }).catch(() => {})
}

// 按 Server 分组，供下拉分组展示
const toolGroups = computed(() => {
  const groups: { serverId: number; serverName: string; tools: McpToolListItem[] }[] = []
  const groupMap = new Map<number, (typeof groups)[number]>()
  for (const tool of availableTools.value) {
    let group = groupMap.get(tool.serverId)
    if (!group) {
      group = { serverId: tool.serverId, serverName: tool.serverName, tools: [] }
      groupMap.set(tool.serverId, group)
      groups.push(group)
    }
    group.tools.push(tool)
  }
  return groups
})

const handleManageTools = async (row: Agent) => {
  editingAgentId.value = row.id
  toolsDialogVisible.value = true
  toolsLoading.value = true
  try {
    const [detail, available] = await Promise.all([
      getAgentDetail(row.id!),
      getAvailableMcpTools()
    ])
    availableTools.value = available
    // 已绑定工具中过滤掉已下线/所属 Server 禁用的（保存即全量解绑）
    const availableIds = new Set(available.map((t) => t.id))
    selectedToolIds.value = (detail.tools || []).map((t) => t.id).filter((id) => availableIds.has(id))
  } catch {
    ElMessage.error('获取工具列表失败')
  } finally {
    toolsLoading.value = false
  }
}

const handleSaveTools = async () => {
  if (editingAgentId.value == null) return
  savingTools.value = true
  try {
    await replaceAgentTools(editingAgentId.value, { toolIds: selectedToolIds.value })
    notifySuccess('工具配置已保存')
    toolsDialogVisible.value = false
  } catch {
    // 业务错误已由 request 拦截器提示
  } finally {
    savingTools.value = false
  }
}

const handleSubmit = async (data: any) => {
  const payload = {
    name: data.name,
    description: data.description || '',
    systemPrompt: data.systemPrompt || '',
    modelConfigId: data.modelConfigId,
    temperature: data.temperature ?? 0.7,
    maxTokens: data.maxTokens ?? 2048,
    maxContextTurns: data.maxContextTurns ?? 10,
    knowledgeBaseId: data.knowledgeBaseId,
    workflowId: data.workflowId,
    enabled: data.enabled ?? 1
  }

  if (editingAgentId.value) {
    await updateAgent(editingAgentId.value, payload as AgentUpdateDTO)
    notifySuccess('更新成功')
  } else {
    await createAgent(payload as AgentCreateDTO)
    notifySuccess('创建成功')
  }
  dialogVisible.value = false
  tableRef.value?.refresh()
}
</script>

<template>
  <div class="page-content">
    <div class="page-header">
      <div>
        <h1 class="page-title">Agent 管理</h1>
        <p class="page-desc">创建和配置 AI Agent，绑定模型和工具</p>
      </div>
      <el-button type="primary" @click="handleAdd">
        <el-icon><Plus /></el-icon>
        创建 Agent
      </el-button>
    </div>

    <StarryTable ref="tableRef" :columns="columns" :api="getAgentList" :row-height="52">
      <template #status="{ row }">
        <el-tag :type="row.enabled === 1 ? 'success' : 'info'" size="small">
          {{ row.enabled === 1 ? '启用' : '禁用' }}
        </el-tag>
      </template>
      <template #action="{ row }">
        <el-button type="primary" link size="small" @click="handleEdit(row)">编辑</el-button>
        <el-button type="success" link size="small" style="margin-left: 8px" @click="handleManageTools(row)">工具</el-button>
        <el-button type="danger" link size="small" style="margin-left: 8px" @click="handleDelete(row)">删除</el-button>
      </template>
    </StarryTable>

    <!-- 创建/编辑对话框 -->
    <StarryFormDialog
      ref="dialogRef"
      v-model="dialogVisible"
      :title="editingAgentId ? '编辑 Agent' : '创建 Agent'"
      width="600px"
      @submit="handleSubmit"
    >
      <template #default="{ form }">
        <el-form-item label="名称" prop="name" :rules="{ required: true, message: '请输入名称', trigger: 'blur' }">
          <el-input v-model="form.name" placeholder="请输入 Agent 名称" />
        </el-form-item>
        <el-form-item label="描述" prop="description">
          <el-input v-model="form.description" placeholder="请输入描述" />
        </el-form-item>
        <el-form-item label="System Prompt" prop="systemPrompt">
          <el-input v-model="form.systemPrompt" type="textarea" :rows="4" placeholder="定义 Agent 的角色和行为" />
        </el-form-item>
        <el-form-item label="模型配置" prop="modelConfigId" :rules="{ required: true, message: '请选择模型配置', trigger: 'change' }">
          <el-select
            v-model="form.modelConfigId"
            placeholder="请选择模型配置"
            style="width: 100%"
            @focus="loadModelConfigOptions"
          >
            <el-option
              v-for="opt in modelConfigOptions"
              :key="opt.value"
              :label="opt.label"
              :value="opt.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="温度" prop="temperature">
          <el-input-number v-model="form.temperature" :min="0" :max="1" :precision="2" :step="0.05" style="width: 100%" />
        </el-form-item>
        <el-form-item label="最大 Token" prop="maxTokens">
          <el-input-number v-model="form.maxTokens" :min="1" :max="100000" :step="100" style="width: 100%" />
        </el-form-item>
        <el-form-item label="上下文轮次" prop="maxContextTurns">
          <el-input-number v-model="form.maxContextTurns" :min="1" :max="100" :step="1" style="width: 100%" />
        </el-form-item>
        <el-form-item label="知识库" prop="knowledgeBaseId">
          <el-select
            v-model="form.knowledgeBaseId"
            placeholder="可选，绑定知识库"
            style="width: 100%"
            clearable
            @focus="loadKnowledgeBaseOptions"
          >
            <el-option
              v-for="opt in knowledgeBaseOptions"
              :key="opt.value"
              :label="opt.label"
              :value="opt.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="工作流" prop="workflowId">
          <el-select
            v-model="form.workflowId"
            placeholder="可选，绑定工作流"
            style="width: 100%"
            clearable
            @focus="loadWorkflowOptions"
          >
            <el-option
              v-for="opt in workflowOptions"
              :key="opt.value"
              :label="opt.label"
              :value="opt.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="启用" prop="enabled">
          <el-switch v-model="form.enabled" :active-value="1" :inactive-value="0" />
        </el-form-item>
      </template>
    </StarryFormDialog>

    <!-- 工具配置对话框 -->
    <el-dialog v-model="toolsDialogVisible" title="配置工具" width="560px" destroy-on-close>
      <el-select
        v-model="selectedToolIds"
        v-loading="toolsLoading"
        multiple
        filterable
        placeholder="选择要绑定的 MCP 工具"
        style="width: 100%"
        :multiple-limit="10"
      >
        <el-option-group
          v-for="group in toolGroups"
          :key="group.serverId"
          :label="group.serverName"
        >
          <el-option
            v-for="tool in group.tools"
            :key="tool.id"
            :label="tool.name"
            :value="tool.id"
          >
            <span>{{ tool.name }}</span>
            <span style="float: right; color: #909399; font-size: 12px; margin-left: 12px">{{ tool.description }}</span>
          </el-option>
        </el-option-group>
      </el-select>
      <div style="margin-top: 8px; font-size: 12px; color: #909399;">
        最多绑定 10 个工具（与后端 agent.max-tool-count 一致），保存后全量替换
      </div>
      <template #footer>
        <el-button @click="toolsDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="savingTools" @click="handleSaveTools">保存</el-button>
      </template>
    </el-dialog>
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
</style>
