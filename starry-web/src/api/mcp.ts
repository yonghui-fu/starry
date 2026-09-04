import { get, post, put, del } from '@/utils/request'
import type { PageResult, PageQuery } from '@/types'

/**
 * MCP Server 实体
 */
export interface McpServer {
  id?: number
  name: string
  endpoint: string
  description?: string
  enabled: 0 | 1
  createdAt?: string
  updatedAt?: string
}

/**
 * MCP Server 列表项（含工具数）
 */
export interface McpServerListItem extends McpServer {
  toolCount: number
}

/**
 * MCP 工具（mcp_tool 表，连通性测试时从 tools/list 同步）
 */
export interface McpTool {
  id?: number
  serverId?: number
  name: string
  description?: string
  inputSchema?: Record<string, any>
  createdAt?: string
}

/**
 * MCP Server 详情（含工具列表）
 */
export interface McpServerDetail {
  server: McpServer
  tools: McpTool[]
}

/**
 * 连通性测试结果
 */
export interface McpServerTestResult {
  success: boolean
  latencyMs: number
  toolCount: number
  toolList: McpTool[]
  errorMessage: string | null
}

export interface McpServerPageQuery extends PageQuery {
  name?: string
  enabled?: number
}

export interface McpServerCreateDTO {
  name: string
  endpoint: string
  description?: string
  enabled: 0 | 1
}

export interface McpServerUpdateDTO extends McpServerCreateDTO {}

/**
 * MCP Server 表单数据（创建/编辑）
 */
export interface McpServerFormData {
  name?: string
  endpoint?: string
  description?: string
  enabled?: 0 | 1
}

/**
 * 分页获取 MCP Server 列表
 */
export const getMcpServerList = (query: McpServerPageQuery) =>
  get<PageResult<McpServerListItem>>('/v1/mcp-servers', { params: query })

/**
 * 获取 MCP Server 详情（含工具列表）
 */
export const getMcpServerDetail = (id: number) =>
  get<McpServerDetail>(`/v1/mcp-servers/${id}`)

/**
 * 创建 MCP Server
 */
export const createMcpServer = (data: McpServerCreateDTO) =>
  post<McpServer>('/v1/mcp-servers', data)

/**
 * 更新 MCP Server
 */
export const updateMcpServer = (id: number, data: McpServerUpdateDTO) =>
  put<McpServer>(`/v1/mcp-servers/${id}`, data)

/**
 * 删除 MCP Server（逻辑删除）
 */
export const deleteMcpServer = (id: number) =>
  del<void>(`/v1/mcp-servers/${id}`)

/**
 * 测试连通性（成功则同步工具列表）
 */
export const testMcpServer = (id: number) =>
  post<McpServerTestResult>(`/v1/mcp-servers/${id}/test`)
