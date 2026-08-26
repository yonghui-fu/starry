<script setup lang="ts" generic="T extends Record<string, any>">
import { ref, watch } from 'vue'
import type { PageResult, PageQuery } from '@/types'

export interface TableColumn<T = any> {
  label: string
  prop?: keyof T | string
  width?: string | number
  slot?: string
  class?: string
}

const props = withDefaults(
  defineProps<{
    columns: TableColumn<T>[]
    api: (query: PageQuery) => Promise<PageResult<T>>
    showPagination?: boolean
    rowHeight?: number
    expandable?: boolean
  }>(),
  {
    showPagination: true,
    expandable: false
  }
)

const emit = defineEmits<{
  (e: 'selection-change', rows: T[]): void
}>()

const loading = ref(false)
const data = ref<T[]>([])
const total = ref(0)
const query = ref<PageQuery>({ page: 1, pageSize: 20 })

const loadData = async () => {
  loading.value = true
  try {
    const result = await props.api(query.value)
    data.value = result.list
    total.value = result.total
  } finally {
    loading.value = false
  }
}

const refresh = () => {
  query.value.page = 1
  loadData()
}

const handlePageChange = (page: number) => {
  query.value.page = page
  loadData()
}

const handleSizeChange = (size: number) => {
  query.value.pageSize = size
  query.value.page = 1
  loadData()
}

watch(
  () => query.value.pageSize,
  () => loadData()
)

defineExpose({ refresh })

loadData()
</script>

<template>
  <el-table v-loading="loading" :data="data" :row-style="rowHeight ? { height: rowHeight + 'px' } : undefined" @selection-change="emit('selection-change', $event)">
    <el-table-column v-if="expandable" type="expand" width="50">
      <template #default="scope">
        <slot name="expand" :row="scope.row" />
      </template>
    </el-table-column>
    <el-table-column v-for="col in columns" :key="String(col.prop)" :label="col.label" :width="col.width" :class-name="col.class">
      <template #default="scope">
        <slot v-if="col.slot" :name="col.slot" :row="scope.row" />
        <template v-else-if="col.prop">{{ scope.row[col.prop] }}</template>
      </template>
    </el-table-column>
    <template #empty>
      <el-empty />
    </template>
  </el-table>
  <div v-if="showPagination" class="pagination-wrapper">
    <el-pagination
      background
      layout="total, sizes, prev, pager, next"
      :total="total"
      :page-sizes="[20, 50, 100]"
      :page="query.page"
      :page-size="query.pageSize"
      @size-change="handleSizeChange"
      @current-change="handlePageChange"
    />
  </div>
</template>

<style scoped>
.pagination-wrapper {
  display: flex;
  justify-content: flex-end;
  padding-top: 12px;
  margin-top: 12px;
  border-top: 1px solid var(--table-border, #e4e4e7);
}

:deep(.el-table__header-wrapper th) {
  background-color: var(--color-bg-secondary, #f4f4f5);
}

:deep(.el-table__body-wrapper tr:hover td) {
  background-color: var(--color-bg-secondary, #f4f4f5) !important;
}
</style>
