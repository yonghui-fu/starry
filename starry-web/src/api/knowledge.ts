import { get, post, put, del } from '@/utils/request'
import type { PageResult, PageQuery } from '@/types'

/**
 * 知识库
 */
export interface KnowledgeBase {
  id?: number
  name: string
  description?: string
  enabled?: 0 | 1
  createdAt?: string
  updatedAt?: string
}

export interface KnowledgePageQuery extends PageQuery {
  name?: string
}

/**
 * 文档
 */
export interface Document {
  id?: number
  knowledgeBaseId?: number
  name?: string
  fileType?: string
  fileSize?: number
  status?: 'PENDING' | 'PROCESSING' | 'DONE' | 'FAILED'
  errorMessage?: string
  chunkCount?: number
  createdAt?: string
  updatedAt?: string
}

/**
 * 文档分块
 */
export interface DocumentChunk {
  id?: number
  documentId?: number
  content?: string
  chunkIndex?: number
  vectorId?: number
}

/**
 * 分页获取知识库列表
 */
export const getKnowledgeBaseList = (query: KnowledgePageQuery) =>
  get<PageResult<KnowledgeBase>>('/v1/knowledge-bases', { params: query })

/**
 * 获取知识库详情
 */
export const getKnowledgeBase = (id: number) =>
  get<KnowledgeBase>(`/v1/knowledge-bases/${id}`)

/**
 * 创建知识库
 */
export const createKnowledgeBase = (data: { name: string; description?: string }) =>
  post<KnowledgeBase>('/v1/knowledge-bases', data)

/**
 * 更新知识库
 */
export const updateKnowledgeBase = (id: number, data: { name?: string; description?: string; enabled?: 0 | 1 }) =>
  put<KnowledgeBase>(`/v1/knowledge-bases/${id}`, data)

/**
 * 删除知识库
 */
export const deleteKnowledgeBase = (id: number) =>
  del<void>(`/v1/knowledge-bases/${id}`)

// ══════════════════════════════════════════════════════
// 文档相关
// ══════════════════════════════════════════════════════

/**
 * 分页获取知识库下的文档列表
 */
export const getDocumentList = (kbId: number, query: PageQuery) =>
  get<PageResult<Document>>(`/v1/knowledge-bases/${kbId}/documents`, { params: query })

/**
 * 上传文档
 */
export const uploadDocument = (kbId: number, file: File) => {
  const formData = new FormData()
  formData.append('file', file)
  return post<Document>(`/v1/knowledge-bases/${kbId}/documents`, formData, {
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}

/**
 * 获取文档详情（用于轮询状态）
 */
export const getDocument = (id: number) =>
  get<Document>(`/v1/documents/${id}`)

/**
 * 获取文档分块列表
 */
export const getDocumentChunks = (id: number) =>
  get<DocumentChunk[]>(`/v1/documents/${id}/chunks`)

/**
 * 删除文档
 */
export const deleteDocument = (id: number) =>
  del<void>(`/v1/documents/${id}`)
