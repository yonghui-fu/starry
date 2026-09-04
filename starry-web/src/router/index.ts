import { createRouter, createWebHistory } from 'vue-router'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/',
      redirect: '/chat'
    },
    {
      path: '/provider',
      name: 'Provider',
      component: () => import('@/views/provider/ProviderList.vue')
    },
    {
      path: '/agent',
      name: 'Agent',
      component: () => import('@/views/agent/AgentList.vue')
    },
    {
      path: '/mcp',
      name: 'McpServer',
      component: () => import('@/views/mcp/McpServerList.vue')
    },
    {
      path: '/mcp/:id',
      name: 'McpServerDetail',
      component: () => import('@/views/mcp/McpServerDetail.vue')
    },
    {
      path: '/chat',
      name: 'Chat',
      component: () => import('@/views/chat/ChatView.vue')
    },
    {
      path: '/knowledge-bases',
      name: 'KnowledgeBase',
      component: () => import('@/views/knowledge/KnowledgeList.vue')
    },
    {
      path: '/knowledge-bases/:kbId/documents',
      name: 'DocumentList',
      component: () => import('@/views/knowledge/DocumentList.vue')
    },
    {
      path: '/workflows',
      name: 'WorkflowList',
      component: () => import('@/views/workflow/WorkflowList.vue')
    },
    {
      path: '/workflows/create',
      name: 'WorkflowCreate',
      component: () => import('@/views/workflow/WorkflowCreate.vue')
    },
    {
      path: '/workflows/edit/:id',
      name: 'WorkflowEdit',
      component: () => import('@/views/workflow/WorkflowEdit.vue')
    }
  ]
})

export default router