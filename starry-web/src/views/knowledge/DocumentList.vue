<script setup lang="ts">
import { ref, onMounted, onBeforeUnmount } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowLeft, Upload, ArrowDown, ArrowUp, Loading, Warning, UploadFilled } from '@element-plus/icons-vue'
import {
  getKnowledgeBase,
  getDocumentList,
  uploadDocument,
  getDocument,
  getDocumentChunks,
  deleteDocument,
  type Document,
  type DocumentChunk
} from '@/api/knowledge'
import { ElMessage } from 'element-plus'
import { useConfirm } from '@/composables/useConfirm'
import { notifySuccess } from '@/utils/notify'

const route = useRoute()
const router = useRouter()
const { confirm } = useConfirm()

const kbId = Number(route.params.kbId)

// ── 状态 ─────────────────────────────────────────────
const kbName = ref('')
const documents = ref<Document[]>([])
const total = ref(0)
const loading = ref(false)

// 上传弹窗
const uploadDialogVisible = ref(false)
const uploadLoading = ref(false)
const uploadRef = ref()

// 分块弹窗
const chunksDialogVisible = ref(false)
const chunksLoading = ref(false)
const chunksList = ref<DocumentChunk[]>([])
const expandedChunks = ref<Set<number>>(new Set())

// 轮询状态
const pollingMap = new Map<number, number>() // documentId -> setInterval id

// ── 加载知识库信息 ────────────────────────────────────
onMounted(async () => {
  try {
    const kb = await getKnowledgeBase(kbId)
    kbName.value = kb.name || '未命名知识库'
  } catch {
    kbName.value = '未知知识库'
  }
  // 加载文档列表
  handleRefresh()
})

onBeforeUnmount(() => {
  // 组件销毁时清除所有轮询
  stopAllPolling()
})

// ── 数据加载 ──────────────────────────────────────────
const currentPage = ref(1)
const pageSize = ref(20)

const handleRefresh = async () => {
  loading.value = true
  try {
    const result = await getDocumentList(kbId, { page: currentPage.value, pageSize: pageSize.value })
    documents.value = result.list
    total.value = result.total
    documents.value.forEach(doc => {
      if (doc.id && (doc.status === 'PENDING' || doc.status === 'PROCESSING')) {
        startPolling(doc.id)
      }
    })
  } finally {
    loading.value = false
  }
}

const handleSizeChange = (_size: number) => {
  pageSize.value = _size
  currentPage.value = 1
  handleRefresh()
}

const handlePageChange = (page: number) => {
  currentPage.value = page
  handleRefresh()
}

// ── 轮询逻辑 ─────────────────────────────────────────
const startPolling = (docId: number) => {
  if (pollingMap.has(docId)) return // 已在轮询中

  const intervalId = window.setInterval(async () => {
    try {
      const doc = await getDocument(docId)
      // 更新列表中的状态
      const idx = documents.value.findIndex(d => d.id === docId)
      if (idx !== -1) {
        documents.value[idx] = doc
      }
      // DONE 或 FAILED 时停止轮询
      if (doc.status === 'DONE' || doc.status === 'FAILED') {
        stopPolling(docId)
        handleRefresh()
      }
    } catch {
      stopPolling(docId)
    }
  }, 3000)

  pollingMap.set(docId, intervalId)
}

const stopPolling = (docId: number) => {
  const intervalId = pollingMap.get(docId)
  if (intervalId !== undefined) {
    clearInterval(intervalId)
    pollingMap.delete(docId)
  }
}

const stopAllPolling = () => {
  pollingMap.forEach((intervalId) => clearInterval(intervalId))
  pollingMap.clear()
}

// ── 上传 ──────────────────────────────────────────────
const handleUploadExceed = () => {
  ElMessage.warning('最多只能上传 1 个文件')
}

const beforeUpload = (file: File) => {
  const allowedExts = ['.txt', '.md', '.pdf']
  const ext = '.' + file.name.split('.').pop()?.toLowerCase()

  if (!allowedExts.includes(ext)) {
    ElMessage.error('只支持 txt/md/pdf 文件')
    return false
  }
  if (file.size > 10 * 1024 * 1024) {
    ElMessage.error('文件大小不能超过 10MB')
    return false
  }
  return true
}

const handleUploadChange = async (uploadFile: any) => {
  const file = uploadFile.raw || uploadFile
  if (!file) return

  uploadLoading.value = true
  try {
    await uploadDocument(kbId, file)
    notifySuccess('上传成功，文档处理中...')
    uploadDialogVisible.value = false
    handleRefresh()
  } catch (e: any) {
    ElMessage.error(e?.message || '上传失败')
  } finally {
    uploadLoading.value = false
  }
}

// ── 删除 ──────────────────────────────────────────────
const handleDelete = (row: Document) => {
  confirm(`确定删除文档「${row.name}」吗？`, async () => {
    await deleteDocument(row.id!)
    stopPolling(row.id!)
    notifySuccess('删除成功')
    handleRefresh()
  }).catch(() => {})
}

// ── 分块 ──────────────────────────────────────────────
const handleViewChunks = async (row: Document) => {
  chunksDialogVisible.value = true
  chunksLoading.value = true
  expandedChunks.value.clear()
  try {
    chunksList.value = await getDocumentChunks(row.id!)
  } catch {
    ElMessage.error('获取分块失败')
    chunksList.value = []
  } finally {
    chunksLoading.value = false
  }
}

const toggleChunkExpand = (chunkId: number) => {
  if (expandedChunks.value.has(chunkId)) {
    expandedChunks.value.delete(chunkId)
  } else {
    expandedChunks.value.add(chunkId)
  }
}

const formatContent = (content?: string) => {
  if (!content) return ''
  return content.length > 200 ? content.substring(0, 200) + '...' : content
}

// ── 返回 ──────────────────────────────────────────────
const goBack = () => {
  router.push('/knowledge-bases')
}

// ── 表格列 ────────────────────────────────────────────
const columns = [
  { label: '文件名', prop: 'name', width: 250 },
  { label: '类型', prop: 'fileType', width: 80 },
  { label: '大小', prop: 'fileSize', width: 100, slot: 'fileSize' },
  { label: '分块数', prop: 'chunkCount', width: 80 },
  { label: '状态', prop: 'status', width: 120, slot: 'status' },
  { label: '创建时间', prop: 'createdAt', width: 180 },
  { label: '操作', width: 160, slot: 'action' }
]

const formatFileSize = (bytes?: number) => {
  if (!bytes) return '-'
  if (bytes < 1024) return bytes + ' B'
  if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + ' KB'
  return (bytes / (1024 * 1024)).toFixed(1) + ' MB'
}

const statusType = (status?: string) => {
  switch (status) {
    case 'PENDING': return 'info'
    case 'PROCESSING': return 'primary'
    case 'DONE': return 'success'
    case 'FAILED': return 'danger'
    default: return 'info'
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
          返回知识库列表
        </el-button>
        <div class="kb-title">
          <h1 class="page-title">{{ kbName }}</h1>
          <span class="page-desc">文档管理</span>
        </div>
      </div>
      <el-button type="primary" @click="uploadDialogVisible = true">
        <el-icon><Upload /></el-icon>
        上传文档
      </el-button>
    </div>

    <!-- 文档列表 -->
    <el-table
      v-loading="loading"
      :data="documents"
      :row-height="56"
      style="width: 100%"
    >
      <el-table-column v-for="col in columns" :key="String(col.prop)" :label="col.label" :width="col.width">
        <template #default="{ row }">
          <!-- 文件大小格式化 -->
          <template v-if="col.slot === 'fileSize'">{{ formatFileSize(row.fileSize) }}</template>

          <!-- 状态标签 -->
          <template v-else-if="col.slot === 'status'">
            <el-tag :type="statusType(row.status)" size="small">
              <el-icon v-if="row.status === 'PROCESSING'" class="is-loading"><Loading /></el-icon>
              {{ row.status }}
            </el-tag>
            <el-tooltip v-if="row.status === 'FAILED' && row.errorMessage" placement="top">
              <template #content>
                <span style="max-width: 300px; word-break: break-all;">{{ row.errorMessage }}</span>
              </template>
              <el-icon style="margin-left: 4px; cursor: help;"><Warning /></el-icon>
            </el-tooltip>
          </template>

          <!-- 操作列 -->
          <template v-else-if="col.slot === 'action'">
            <el-button
              type="primary"
              link
              size="small"
              :disabled="row.status === 'PROCESSING'"
              @click="handleViewChunks(row)"
            >
              查看分块
            </el-button>
            <el-button
              type="danger"
              link
              size="small"
              style="margin-left: 8px"
              :disabled="row.status === 'PROCESSING'"
              @click="handleDelete(row)"
            >
              删除
            </el-button>
          </template>

          <!-- 默认文本 -->
          <template v-else>{{ row[col.prop as keyof typeof row] }}</template>
        </template>
      </el-table-column>

      <template #empty>
        <el-empty description="暂无文档，点击右上角上传" />
      </template>
    </el-table>

    <!-- 分页 -->
    <div class="pagination-wrapper">
      <el-pagination
        background
        layout="total, sizes, prev, pager, next"
        :total="total"
        :page-sizes="[20, 50, 100]"
        :page="currentPage"
        :page-size="pageSize"
        @size-change="handleSizeChange"
        @current-change="handlePageChange"
      />
    </div>

    <!-- 上传弹窗 -->
    <el-dialog v-model="uploadDialogVisible" title="上传文档" width="480px" destroy-on-close>
      <div class="upload-area">
        <el-upload
          ref="uploadRef"
          drag
          action="#"
          :auto-upload="false"
          :show-file-list="true"
          :limit="1"
          :accept="'.txt,.md,.pdf'"
          :on-exceed="handleUploadExceed"
          :before-upload="beforeUpload"
          :on-change="handleUploadChange"
        >
          <el-icon class="upload-icon"><UploadFilled /></el-icon>
          <div class="upload-text">将文件拖到此处，或<em>点击上传</em></div>
          <template #tip>
            <div class="upload-tip">支持 txt/md/pdf，大小不超过 10MB</div>
          </template>
        </el-upload>
      </div>
      <template #footer>
        <el-button @click="uploadDialogVisible = false">关闭</el-button>
      </template>
    </el-dialog>

    <!-- 分块弹窗 -->
    <el-dialog v-model="chunksDialogVisible" title="文档分块" width="720px" destroy-on-close>
      <div v-loading="chunksLoading">
        <div v-if="chunksList.length === 0" class="empty-chunks">
          <el-empty description="暂无分块数据" />
        </div>
        <div v-else class="chunks-list">
          <div
            v-for="chunk in chunksList"
            :key="chunk.id"
            class="chunk-item"
          >
            <div class="chunk-header" @click="toggleChunkExpand(chunk.id!)">
              <span class="chunk-index">#{{ (chunk.chunkIndex ?? 0) + 1 }}</span>
              <span class="chunk-preview">{{ formatContent(chunk.content) }}</span>
              <el-icon>
                <ArrowDown v-if="!expandedChunks.has(chunk.id!)" />
                <ArrowUp v-else />
              </el-icon>
            </div>
            <div v-if="expandedChunks.has(chunk.id!)" class="chunk-full-content">
              {{ chunk.content }}
            </div>
          </div>
        </div>
      </div>
      <template #footer>
        <el-button @click="chunksDialogVisible = false">关闭</el-button>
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
  align-items: center;
  justify-content: space-between;
  gap: var(--space-4, 16px);
  margin-bottom: var(--space-4, 16px);
}

.header-left {
  display: flex;
  align-items: center;
  gap: 16px;
}

.kb-title {
  display: flex;
  align-items: baseline;
  gap: 12px;
}

.page-title {
  font-size: var(--text-2xl, 24px);
  font-weight: 600;
  color: var(--text-primary, #18181b);
  letter-spacing: var(--tracking-tight, -0.02em);
  margin: 0;
}

.page-desc {
  font-size: var(--text-sm, 12px);
  color: var(--text-secondary, #52525b);
}

.pagination-wrapper {
  display: flex;
  justify-content: flex-end;
  padding-top: 12px;
  margin-top: 12px;
  border-top: 1px solid var(--table-border, #e4e4e7);
}

/* 上传区域 */
.upload-area {
  padding: 20px;
}

.upload-icon {
  font-size: 48px;
  color: #909399;
  margin-bottom: 12px;
}

.upload-text {
  font-size: 14px;
  color: #606266;
}

.upload-text em {
  color: #409eff;
  font-style: normal;
}

.upload-tip {
  font-size: 12px;
  color: #909399;
  margin-top: 8px;
}

/* 分块列表 */
.chunks-list {
  max-height: 60vh;
  overflow-y: auto;
}

.chunk-item {
  border: 1px solid #e4e4e7;
  border-radius: 4px;
  margin-bottom: 8px;
}

.chunk-header {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 12px;
  cursor: pointer;
  background: #fafafa;
}

.chunk-header:hover {
  background: #f0f0f0;
}

.chunk-index {
  font-weight: 600;
  color: #409eff;
  min-width: 40px;
}

.chunk-preview {
  flex: 1;
  color: #606266;
  font-size: 13px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.chunk-full-content {
  padding: 12px;
  font-size: 13px;
  line-height: 1.8;
  color: #303133;
  white-space: pre-wrap;
  word-break: break-all;
  border-top: 1px solid #e4e4e7;
}

.empty-chunks {
  padding: 40px;
  text-align: center;
}
</style>
