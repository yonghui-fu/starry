<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { Plus } from '@element-plus/icons-vue'
import { getKnowledgeBaseList, createKnowledgeBase, updateKnowledgeBase, deleteKnowledgeBase, type KnowledgeBase } from '@/api/knowledge'
import StarryTable from '@/components/StarryTable.vue'
import StarryFormDialog from '@/components/StarryFormDialog.vue'
import { useConfirm } from '@/composables/useConfirm'
import { notifySuccess } from '@/utils/notify'
import type { PageQuery } from '@/types'

const router = useRouter()
const tableRef = ref<any>()
const dialogRef = ref<any>()
const dialogVisible = ref(false)
const editingId = ref<number | undefined>()
const searchName = ref('')

const { confirm } = useConfirm()

const columns = [
  { label: '名称', prop: 'name', width: 200, slot: 'name' },
  { label: '描述', prop: 'description', class: 'hidden-col' },
  { label: '状态', prop: 'enabled', width: 100, slot: 'status' },
  { label: '创建时间', prop: 'createdAt', width: 180 },
  { label: '操作', width: 160, slot: 'action' }
]

const handleSearch = () => {
  tableRef.value?.refresh()
}

const loadData = async (query: PageQuery) => {
  const result = await getKnowledgeBaseList({ ...query, name: searchName.value || undefined })
  return result
}

const handleAdd = () => {
  editingId.value = undefined
  dialogVisible.value = true
  setTimeout(() => dialogRef.value?.open())
}

const handleEdit = (row: KnowledgeBase) => {
  editingId.value = row.id
  dialogVisible.value = true
  setTimeout(() => dialogRef.value?.open({
    name: row.name,
    description: row.description,
    enabled: row.enabled
  }))
}

const handleDelete = (row: KnowledgeBase) => {
  confirm(`确定删除知识库「${row.name}」吗？相关文档也会被删除。`, async () => {
    await deleteKnowledgeBase(row.id!)
    notifySuccess('删除成功')
    tableRef.value?.refresh()
  }).catch(() => {})
}

const handleSubmit = async (data: { name?: string; description?: string; enabled?: 0 | 1 }) => {
  if (editingId.value) {
    await updateKnowledgeBase(editingId.value, {
      name: data.name,
      description: data.description,
      enabled: data.enabled
    })
    notifySuccess('更新成功')
  } else {
    await createKnowledgeBase({
      name: data.name!,
      description: data.description
    })
    notifySuccess('创建成功')
  }
  dialogVisible.value = false
  tableRef.value?.refresh()
}

const handleRowClick = (row: KnowledgeBase) => {
  router.push(`/knowledge-bases/${row.id}/documents`)
}
</script>

<template>
  <div class="page-content">
    <div class="page-header">
      <div>
        <h1 class="page-title">知识库管理</h1>
        <p class="page-desc">管理知识库，配置文档和向量检索</p>
      </div>
      <el-button type="primary" @click="handleAdd">
        <el-icon><Plus /></el-icon>
        新建知识库
      </el-button>
    </div>

    <StarryTable ref="tableRef" :columns="columns" :api="loadData" :row-height="52">
      <template #name="{ row }">
        <el-button type="primary" link style="cursor: pointer" @click.stop="handleRowClick(row)">
          {{ row.name }}
        </el-button>
      </template>
      <template #status="{ row }">
        <el-tag :type="row.enabled === 1 ? 'success' : 'info'" size="small">
          {{ row.enabled === 1 ? '启用' : '禁用' }}
        </el-tag>
      </template>
      <template #action="{ row }">
        <el-button type="primary" link size="small" @click="handleEdit(row)">编辑</el-button>
        <el-button type="danger" link size="small" style="margin-left: 8px" @click="handleDelete(row)">删除</el-button>
      </template>
      <template #empty>
        <el-empty description="暂无知识库，点击右上角新建一个" />
      </template>
    </StarryTable>

    <!-- 搜索栏 -->
    <div class="search-bar">
      <el-input
        v-model="searchName"
        placeholder="搜索知识库名称"
        style="width: 240px"
        clearable
        @keyup.enter="handleSearch"
        @clear="handleSearch"
      >
        <template #append>
          <el-button icon="Search" @click="handleSearch" />
        </template>
      </el-input>
    </div>

    <StarryFormDialog
      ref="dialogRef"
      v-model="dialogVisible"
      :title="editingId ? '编辑知识库' : '新建知识库'"
      width="520px"
      @submit="handleSubmit"
    >
      <template #default="{ form }">
        <el-form-item label="名称" prop="name" :rules="{ required: true, message: '请输入知识库名称', trigger: 'blur' }">
          <el-input v-model="form.name" placeholder="请输入知识库名称" maxlength="100" show-word-limit />
        </el-form-item>
        <el-form-item label="描述" prop="description">
          <el-input v-model="form.description" type="textarea" :rows="3" placeholder="请输入描述（可选）" maxlength="500" show-word-limit />
        </el-form-item>
        <el-form-item v-if="editingId" label="状态" prop="enabled">
          <el-switch v-model="form.enabled" :active-value="1" :inactive-value="0" />
        </el-form-item>
      </template>
    </StarryFormDialog>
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

.search-bar {
  display: flex;
  gap: 12px;
  margin-bottom: 12px;
}
</style>
