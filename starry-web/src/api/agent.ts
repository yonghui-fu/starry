import { get, post, put, del } from '@/utils/request'
import type { PageResult, PageQuery } from '@/types'

/**
 * Agent 实体
 */
export interface Agent {
  id?: number
  name: string
  description: string
  systemPrompt: string
  modelConfigId: number
  temperature: number
  maxTokens: number
  maxContextTurns: number
  knowledgeBaseId?: number
  workflowId?: number
  enabled: 0 | 1
  createdAt?: string
  updatedAt?: string
}

/**
 * Agent 工具关联
 */
export interface AgentToolVO {
  id: number
  name: string
  type: string
}

/**
 * Agent 详情（含工具列表）
 */
export interface AgentDetailDTO {
  agent: Agent
  tools: AgentToolVO[]
}

/**
 * Agent 分页查询
 */
export interface AgentPageQuery extends PageQuery {
  name?: string
  enabled?: number
}

/**
 * 创建 Agent DTO
 */
export interface AgentCreateDTO {
  name: string
  description: string
  systemPrompt: string
  modelConfigId?: number
  temperature: number
  maxTokens: number
  maxContextTurns: number
  knowledgeBaseId?: number
  workflowId?: number
  enabled: 0 | 1
  toolIds?: number[]
}

/**
 * 更新 Agent DTO（不含 toolIds）
 */
export interface AgentUpdateDTO {
  name: string
  description: string
  systemPrompt: string
  modelConfigId: number
  temperature: number
  maxTokens: number
  maxContextTurns: number
  knowledgeBaseId?: number
  workflowId?: number
  enabled: 0 | 1
}

/**
 * 替换工具列表 DTO
 */
export interface ReplaceToolsDTO {
  toolIds: number[]
}

/**
 * 分页获取 Agent 列表
 */
export const getAgentList = (query: AgentPageQuery) =>
  get<PageResult<Agent>>('/v1/agents', { params: query })

/**
 * 获取 Agent 详情
 */
export const getAgentDetail = (id: number) =>
  get<AgentDetailDTO>(`/v1/agents/${id}`)

/**
 * 创建 Agent
 */
export const createAgent = (data: AgentCreateDTO) =>
  post<Agent>('/v1/agents', data)

/**
 * 更新 Agent 基本信息
 */
export const updateAgent = (id: number, data: AgentUpdateDTO) =>
  put<Agent>(`/v1/agents/${id}`, data)

/**
 * 删除 Agent
 */
export const deleteAgent = (id: number) =>
  del<void>(`/v1/agents/${id}`)

/**
 * 全量替换工具列表
 */
export const replaceAgentTools = (id: number, data: ReplaceToolsDTO) =>
  put<void>(`/v1/agents/${id}/tools`, data)

/**
 * 解绑单个工具
 */
export const unbindAgentTool = (agentId: number, toolId: number) =>
  del<void>(`/v1/agents/${agentId}/tools/${toolId}`)
