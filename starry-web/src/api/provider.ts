import { get, post, put, del } from '@/utils/request'
import type { PageResult, PageQuery } from '@/types'

/**
 * 模型提供商
 */
export interface Provider {
  id?: number
  name: string
  type: string
  baseUrl: string
  authConfig: Record<string, any>
  enabled: 0 | 1
  createdAt?: string
  updatedAt?: string
}

/**
 * 提供商列表项（含模型数和健康状态）
 */
export interface ProviderListItem extends Provider {
  modelCount: number
  healthStatus: string
  modelList: ModelConfig[]
}

export interface ProviderHealth {
  status: 'UP' | 'DOWN' | 'DEGRADED' | 'UNKNOWN'
  latencyMs: number
}

export interface ModelConfig {
  id?: number
  providerId: number
  name: string
  modelId: string
  contextSize?: number
  extraParams?: Record<string, any>
  enabled: 0 | 1
}

export interface ProviderPageQuery extends PageQuery {
  type?: string
  enabled?: number
}

export interface ConnectionTestResult {
  success: boolean
  latencyMs: number
  modelCount: number
  modelList: ModelConfig[]
  errorMessage: string | null
}

/**
 * 提供商表单数据（创建/编辑）
 */
export interface ProviderFormData {
  name?: string
  type?: string
  baseUrl?: string
  apiKey?: string
  authConfig?: Record<string, any>
  enabled?: 0 | 1
}

export interface ProviderCreateDTO {
  name: string
  type: string
  baseUrl: string
  authConfig: Record<string, any>
  enabled: 0 | 1
}

export interface ProviderUpdateDTO extends ProviderCreateDTO {}

/**
 * 分页获取提供商列表
 */
export const getProviderList = (query: ProviderPageQuery) =>
  get<PageResult<ProviderListItem>>('/v1/providers', { params: query })

/**
 * 创建提供商
 */
export const createProvider = (data: ProviderCreateDTO) =>
  post<Provider>('/v1/providers', data)

/**
 * 更新提供商
 */
export const updateProvider = (id: number, data: ProviderUpdateDTO) =>
  put<Provider>(`/v1/providers/${id}`, data)

/**
 * 删除提供商
 */
export const deleteProvider = (id: number) =>
  del<void>(`/v1/providers/${id}`)

/**
 * 测试提供商连接
 */
export const testConnection = (id: number) =>
  post<ConnectionTestResult>(`/v1/providers/${id}/test-connection`)
