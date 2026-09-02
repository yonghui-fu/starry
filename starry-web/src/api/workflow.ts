import { get, post, put, del } from '@/utils/request'
import type { PageResult, PageQuery } from '@/types'

export interface Workflow {
  id: number
  name: string
  description?: string
  status: 'DRAFT' | 'PUBLISHED'
  createdAt: string
  updatedAt: string
}

export interface NodeRequest {
  nodeKey: string
  type: string
  name: string
  config: Record<string, any>
}

export interface EdgeRequest {
  sourceNodeKey: string
  targetNodeKey: string
  condition?: string | null
}

export interface WorkflowCreateDTO {
  name: string
  description?: string
  nodes: NodeRequest[]
  edges: EdgeRequest[]
}

export interface WorkflowDetailDTO extends Workflow {
  nodes: NodeRequest[]
  edges: EdgeRequest[]
}

export type WorkflowUpdateDTO = Partial<WorkflowCreateDTO>

export interface WorkflowPageQuery extends PageQuery {
  name?: string
}

export const getWorkflowList = (query: WorkflowPageQuery) =>
  get<PageResult<Workflow>>('/v1/workflows', { params: query })

export const getWorkflowDetail = (id: number) =>
  get<WorkflowDetailDTO>(`/v1/workflows/${id}`)

export const createWorkflow = (data: WorkflowCreateDTO) =>
  post<Workflow>('/v1/workflows', data)

export const updateWorkflow = (data: WorkflowUpdateDTO & { id: number }) =>
  put<Workflow>(`/v1/workflows/${data.id}`, data)

export const deleteWorkflow = (id: number) =>
  del<void>(`/v1/workflows/${id}`)
