<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { Plus } from '@element-plus/icons-vue'
import {
  getMcpServerList,
  getMcpServerDetail,
  createMcpServer,
  updateMcpServer,
  deleteMcpServer,
  testMcpServer,
  type McpServerListItem,
  type McpServerFormData,
  type McpTool
} from '@/api/mcp'
import { ElMessage } from 'element-plus'
import StarryTable from '@/components/StarryTable.vue'
import StarryFormDialog from '@/components/StarryFormDialog.vue'
import { useConfirm } from '@/composables/useConfirm'
import { notifySuccess } from '@/utils/notify'

const router = useRouter()

const tableRef = ref<any>()
const dialogRef = ref<any>()
const dialogVisible = ref(false)
const editingServerId = ref<number | undefined>()
const editingServer = ref<McpServerFormData | undefined>()

// 工具列表弹窗
const toolsDialogVisible = ref(false)
const toolsLoading = ref(false)
const currentServerName = ref('')
const currentTools = ref<McpTool[]>([])

const columns = [
  { label: '名称', prop: 'name', width: 180 },
  { label: '端点地址', prop: 'endpoint', class: 'hidden-col' },
  { label: '描述', prop: 'description', class: 'hidden-col' },
  { label: '状态', prop: 'enabled', width: 100, slot: 'status' },
  { label: '工具数', prop: 'toolCount', width: 100 },
  { label: '创建时间', prop: 'createdAt', width: 180, class: 'hidden-col' },
  { label: '操作', width: 270, slot: 'action' }
]

const { confirm } = useConfirm()

const handleAdd = () => {
  editingServerId.value = undefined
  editingServer.value = undefined
  dialogVisible.value = true
  setTimeout(() => dialogRef.value?.open())
}

const handleEdit = (row: McpServerListItem) => {
  editingServerId.value = row.id
  editingServer.value = {
    name: row.name,
    endpoint: row.endpoint,
    description: row.description,
    enabled: row.enabled
  }
  dialogVisible.value = true
  setTimeout(() => dialogRef.value?.open(editingServer.value))
}

const handleDetail = (row: McpServerListItem) => {
  router.push(`/mcp/${row.id}`)
}

const handleDelete = (row: McpServerListItem) => {
  confirm(`确定删除 MCP Server「${row.name}」吗？`, async () => {
    await deleteMcpServer(row.id!)
    notifySuccess('删除成功')
    tableRef.value?.refresh()
  }).catch(() => {})
}

const handleTest = async (row: McpServerListItem) => {
  try {
    const result = await testMcpServer(row.id!)
    if (result.success) {
      ElMessage.success(`连接成功，延迟 ${result.latencyMs}ms，同步到 ${result.toolCount} 个工具`)
      tableRef.value?.refresh()
    } else {
      ElMessage.error(`连接失败：${result.errorMessage || '未知错误'}`)
    }
  } catch (e: any) {
    // 后端非 200 返回（如未启用）时，展示服务端消息
    ElMessage.error(`连接测试失败：${e?.message || ''}`)
  }
}

const handleViewTools = async (row: McpServerListItem) => {
  toolsDialogVisible.value = true
  toolsLoading.value = true
  currentServerName.value = row.name
  currentTools.value = []
  try {
    const detail = await getMcpServerDetail(row.id!)
    currentTools.value = detail.tools || []
  } catch {
    ElMessage.error('获取工具列表失败')
  } finally {
    toolsLoading.value = false
  }
}

const handleSubmit = async (data: McpServerFormData) => {
  const payload = {
    name: data.name!,
    endpoint: data.endpoint!,
    description: data.description || '',
    enabled: data.enabled ?? 1
  }

  if (editingServerId.value) {
    await updateMcpServer(editingServerId.value, payload)
    notifySuccess('更新成功')
  } else {
    await createMcpServer(payload)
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
        <h1 class="page-title">MCP 工具管理</h1>
        <p class="page-desc">管理 MCP Server 连接，为 Agent 提供外部工具能力</p>
      </div>
      <el-button type="primary" @click="handleAdd">
        <el-icon><Plus /></el-icon>
        新增 MCP Server
      </el-button>
    </div>

    <StarryTable ref="tableRef" :columns="columns" :api="getMcpServerList" :row-height="52">
      <template #status="{ row }">
        <el-tag :type="row.enabled === 1 ? 'success' : 'info'" size="small">
          {{ row.enabled === 1 ? '启用' : '禁用' }}
        </el-tag>
      </template>
      <template #action="{ row }">
        <el-button type="primary" link size="small" @click="handleDetail(row)">详情</el-button>
        <el-button type="primary" link size="small" style="margin-left: 8px" @click="handleEdit(row)">编辑</el-button>
        <el-button type="success" link size="small" style="margin-left: 8px" @click="handleTest(row)">测试</el-button>
        <el-button type="warning" link size="small" style="margin-left: 8px" @click="handleViewTools(row)">工具</el-button>
        <el-button type="danger" link size="small" style="margin-left: 8px" @click="handleDelete(row)">删除</el-button>
      </template>
    </StarryTable>

    <!-- 创建/编辑对话框 -->
    <StarryFormDialog
      ref="dialogRef"
      v-model="dialogVisible"
      :title="editingServerId ? '编辑 MCP Server' : '新增 MCP Server'"
      width="520px"
      @submit="handleSubmit"
    >
      <template #default="{ form }">
        <el-form-item label="名称" prop="name" :rules="{ required: true, message: '请输入名称', trigger: 'blur' }">
          <el-input v-model="form.name" placeholder="请输入 MCP Server 名称" />
        </el-form-item>
        <el-form-item label="端点地址" prop="endpoint" :rules="{ required: true, message: '请输入端点地址', trigger: 'blur' }">
          <el-input v-model="form.endpoint" placeholder="http://localhost:9000/mcp（SSE 以 /sse 结尾）" />
        </el-form-item>
        <el-form-item label="描述" prop="description">
          <el-input v-model="form.description" type="textarea" :rows="3" placeholder="请输入描述" />
        </el-form-item>
        <el-form-item label="启用" prop="enabled">
          <el-switch v-model="form.enabled" :active-value="1" :inactive-value="0" />
        </el-form-item>
      </template>
    </StarryFormDialog>

    <!-- 工具列表弹窗 -->
    <el-dialog v-model="toolsDialogVisible" :title="`${currentServerName} - 工具列表`" width="720px" destroy-on-close>
      <el-table v-loading="toolsLoading" :data="currentTools" size="small">
        <el-table-column prop="name" label="工具名称" width="180" />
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
      <el-empty v-if="!toolsLoading && currentTools.length === 0" description="暂无工具，请先测试连通性同步" :image-size="60" />
      <template #footer>
        <el-button @click="toolsDialogVisible = false">关闭</el-button>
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
</style>
