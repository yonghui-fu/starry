<script setup lang="ts">
import { ref } from 'vue'
import { Plus } from '@element-plus/icons-vue'
import { getProviderList, createProvider, updateProvider, deleteProvider, testConnection, type ProviderListItem, type ProviderFormData } from '@/api/provider'
import { ElMessage } from 'element-plus'
import HifyTable from '@/components/HifyTable.vue'
import HifyFormDialog from '@/components/HifyFormDialog.vue'
import { useConfirm } from '@/composables/useConfirm'
import { notifySuccess } from '@/utils/notify'

const tableRef = ref<any>()
const dialogRef = ref<any>()
const dialogVisible = ref(false)
const editingProviderId = ref<number | undefined>()
const editingProvider = ref<ProviderFormData | undefined>()

const columns = [
  { label: '名称', prop: 'name', width: 180 },
  { label: '类型', prop: 'type', width: 120 },
  { label: 'Base URL', prop: 'baseUrl', class: 'hidden-col' },
  { label: '状态', prop: 'enabled', width: 100, slot: 'status' },
  { label: '健康状态', prop: 'healthStatus', width: 150, slot: 'health' },
  { label: '模型数', prop: 'modelCount', width: 100, slot: 'models' },
  { label: '创建时间', prop: 'createdAt', width: 180, class: 'hidden-col' },
  { label: '操作', width: 180, slot: 'action' }
]

const { confirm } = useConfirm()

const handleEdit = (row: ProviderListItem) => {
  editingProviderId.value = row.id
  editingProvider.value = {
    name: row.name,
    type: row.type,
    baseUrl: row.baseUrl,
    authConfig: row.authConfig,
    enabled: row.enabled
  }
  dialogVisible.value = true
  setTimeout(() => dialogRef.value?.open(editingProvider.value))
}

const handleDelete = (row: ProviderListItem) => {
  confirm(`确定删除提供商「${row.name}」吗？`, async () => {
    await deleteProvider(row.id!)
    notifySuccess('删除成功')
    tableRef.value?.refresh()
  }).catch(() => {})
}

const handleTestConnection = async (row: ProviderListItem) => {
  try {
    const result = await testConnection(row.id!)
    if (result.success) {
      ElMessage.success(`连接成功，延迟 ${result.latencyMs}ms，可用模型 ${result.modelCount} 个`)
    } else {
      ElMessage.error(`连接失败：${result.errorMessage}`)
    }
  } catch {
    ElMessage.error('连接测试失败')
  }
}

const handleAdd = () => {
  editingProviderId.value = undefined
  editingProvider.value = undefined
  dialogVisible.value = true
  setTimeout(() => dialogRef.value?.open())
}

const handleSubmit = async (data: ProviderFormData) => {
  // 确保 apiKey 放入 authConfig
  const payload = {
    ...data,
    name: data.name!,
    type: data.type!,
    baseUrl: data.baseUrl!,
    authConfig: { ...data.authConfig, apiKey: data.apiKey }
  } as any

  if (editingProviderId.value) {
    await updateProvider(editingProviderId.value, payload)
    notifySuccess('更新成功')
  } else {
    await createProvider(payload)
    notifySuccess('创建成功')
  }
  dialogVisible.value = false
  tableRef.value?.refresh()
}

const typeOptions = [
  { label: 'OpenAI', value: 'OPENAI' },
  { label: 'Anthropic', value: 'ANTHROPIC' },
  { label: 'Ollama', value: 'OLLAMA' },
  { label: 'OpenAI Compatible', value: 'OPENAI_COMPATIBLE' }
]
</script>

<template>
  <div class="page-content">
    <div class="page-header">
      <div>
        <h1 class="page-title">模型提供商管理</h1>
        <p class="page-desc">管理 AI 模型提供商连接配置</p>
      </div>
      <el-button type="primary" @click="handleAdd">
        <el-icon><Plus /></el-icon>
        新增提供商
      </el-button>
    </div>

    <HifyTable ref="tableRef" :columns="columns" :api="getProviderList" :row-height="52" :expandable="true">
      <template #expand="{ row }">
        <div v-if="row.modelList?.length" style="padding: 8px 48px">
          <el-table :data="row.modelList.filter((m: any) => m.enabled === 1)" size="small" :show-header="true">
            <el-table-column prop="name" label="模型名称" />
            <el-table-column prop="modelId" label="模型 ID" />
            <el-table-column prop="contextSize" label="上下文窗口" width="120" />
          </el-table>
        </div>
        <el-empty v-else description="暂无启用的模型" :image-size="60" />
      </template>
      <template #status="{ row }">
        <el-tag :type="row.enabled === 1 ? 'success' : 'info'" size="small">
          {{ row.enabled === 1 ? '启用' : '禁用' }}
        </el-tag>
      </template>
      <template #health="{ row }">
        <el-tag :type="row.healthStatus === 'UP' ? 'success' : row.healthStatus === 'DOWN' ? 'danger' : row.healthStatus === 'DEGRADED' ? 'warning' : 'info'" size="small">
          {{ row.healthStatus || '未知' }}
        </el-tag>
      </template>
      <template #models="{ row }">
        <el-button type="primary" link size="small">{{ row.modelCount || 0 }}</el-button>
      </template>
      <template #action="{ row }">
        <el-button type="primary" link size="small" @click="handleEdit(row)">编辑</el-button>
        <el-button type="success" link size="small" style="margin-left: 8px" @click="handleTestConnection(row)">测试</el-button>
        <el-button type="danger" link size="small" style="margin-left: 8px" @click="handleDelete(row)">删除</el-button>
      </template>
    </HifyTable>

    <HifyFormDialog
      ref="dialogRef"
      v-model="dialogVisible"
      :title="editingProviderId ? '编辑提供商' : '新增提供商'"
      width="520px"
      @submit="handleSubmit"
    >
      <template #default="{ form }">
        <el-form-item label="名称" prop="name" :rules="{ required: true, message: '请输入名称', trigger: 'blur' }">
          <el-input v-model="form.name" placeholder="请输入提供商名称" />
        </el-form-item>
        <el-form-item label="类型" prop="type" :rules="{ required: true, message: '请选择类型', trigger: 'change' }">
          <el-select v-model="form.type" placeholder="请选择类型" style="width: 100%">
            <el-option v-for="opt in typeOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="API Key" prop="apiKey">
          <el-input v-model="form.apiKey" type="password" placeholder="请输入 API Key" show-password />
        </el-form-item>
        <el-form-item label="Base URL" prop="baseUrl" :rules="{ required: true, message: '请输入 Base URL', trigger: 'blur' }">
          <el-input v-model="form.baseUrl" placeholder="https://api.openai.com/v1" />
        </el-form-item>
      </template>
    </HifyFormDialog>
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
