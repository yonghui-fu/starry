<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { Plus } from '@element-plus/icons-vue'
import { getWorkflowList, deleteWorkflow, type Workflow } from '@/api/workflow'
import StarryTable from '@/components/StarryTable.vue'
import { useConfirm } from '@/composables/useConfirm'
import { notifySuccess } from '@/utils/notify'

const router = useRouter()
const tableRef = ref<any>()

const columns = [
  { label: '名称', prop: 'name', minWidth: 200 },
  { label: '状态', prop: 'status', width: 120, slot: 'status' },
  { label: '创建时间', prop: 'createdAt', width: 180 },
  { label: '操作', prop: 'action', width: 120, slot: 'action' }
]

const { confirm } = useConfirm()

const handleDelete = (row: Workflow) => {
  confirm(`确定删除工作流「${row.name}」吗？`, async () => {
    await deleteWorkflow(row.id!)
    notifySuccess('删除成功')
    tableRef.value?.refresh()
  }).catch(() => {})
}

const handleEdit = (row: Workflow) => {
  router.push(`/workflows/edit/${row.id}`)
}

const handleCreate = () => {
  router.push('/workflows/create')
}
</script>

<template>
  <div class="page-content">
    <div class="page-header">
      <div>
        <h1 class="page-title">工作流管理</h1>
        <p class="page-desc">创建和管理工作流编排</p>
      </div>
      <el-button type="primary" @click="handleCreate">
        <el-icon><Plus /></el-icon>
        新建工作流
      </el-button>
    </div>

    <StarryTable ref="tableRef" :columns="columns" :api="getWorkflowList" :row-height="52">
      <template #status="{ row }">
        <el-tag :type="row.status === 'PUBLISHED' ? 'success' : 'info'" size="small">
          {{ row.status === 'PUBLISHED' ? '已发布' : '草稿' }}
        </el-tag>
      </template>
      <template #action="{ row }">
        <el-button type="primary" link size="small" @click="handleEdit(row)">编辑</el-button>
        <el-button type="danger" link size="small" @click="handleDelete(row)">删除</el-button>
      </template>
    </StarryTable>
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
