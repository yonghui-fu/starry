<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ArrowLeft } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { getWorkflowDetail, updateWorkflow } from '@/api/workflow'
import { notifySuccess } from '@/utils/notify'

const router = useRouter()
const route = useRoute()

const form = ref({
  name: '',
  description: '',
  config: ''
})

const loading = ref(false)
const workflowId = ref<number>(0)

// 预填智能客服分类工作流 JSON 示例（不含 name，name 由表单字段提供）
const exampleWorkflow = {
  nodes: [
    { "nodeKey": "START", "type": "START", "name": "开始", "config": {} },
    {
      "nodeKey": "classify",
      "type": "LLM",
      "name": "问题分类",
      "config": {
        "modelConfigId": 1,
        "prompt": "根据用户输入判断问题类型，返回：售前/售后/技术支持。用户输入：{{start.userMessage}}",
        "outputVariable": "intent"
      }
    },
    {
      "nodeKey": "router",
      "type": "CONDITION",
      "name": "路由分发",
      "config": {
        "expression": "{{classify.intent}}",
        "outputVariable": "route"
      }
    },
    { "nodeKey": "presale", "type": "LLM", "name": "售前咨询", "config": { "modelConfigId": 1, "prompt": "你是产品顾问...", "outputVariable": "answer" } },
    { "nodeKey": "aftersale", "type": "LLM", "name": "售后服务", "config": { "modelConfigId": 1, "prompt": "你是售后客服...", "outputVariable": "answer" } },
    { "nodeKey": "techsupport", "type": "LLM", "name": "技术支持", "config": { "modelConfigId": 1, "prompt": "你是技术工程师...", "outputVariable": "answer" } },
    { "nodeKey": "END", "type": "END", "name": "结束", "config": { "outputVariable": "final.answer" } }
  ],
  "edges": [
    { "sourceNodeKey": "START", "targetNodeKey": "classify", "condition": null },
    { "sourceNodeKey": "classify", "targetNodeKey": "router", "condition": null },
    { "sourceNodeKey": "router", "targetNodeKey": "presale", "condition": "售前" },
    { "sourceNodeKey": "router", "targetNodeKey": "aftersale", "condition": "售后" },
    { "sourceNodeKey": "router", "targetNodeKey": "techsupport", "condition": "技术支持" },
    { "sourceNodeKey": "presale", "targetNodeKey": "END", "condition": null },
    { "sourceNodeKey": "aftersale", "targetNodeKey": "END", "condition": null },
    { "sourceNodeKey": "techsupport", "targetNodeKey": "END", "condition": null }
  ]
}

const handleFormat = () => {
  try {
    const parsed = JSON.parse(form.value.config)
    form.value.config = JSON.stringify(parsed, null, 2)
  } catch {
    ElMessage.error('JSON 格式错误，无法格式化')
  }
}

const handleSubmit = async () => {
  if (!form.value.name.trim()) {
    ElMessage.error('请输入工作流名称')
    return
  }
  if (!form.value.config.trim()) {
    ElMessage.error('请输入工作流配置')
    return
  }

  // 校验并解析 JSON
  let parsed: { nodes: any[]; edges: any[] }
  try {
    parsed = JSON.parse(form.value.config)
  } catch {
    ElMessage.error('工作流配置不是合法的 JSON 格式')
    return
  }

  if (!Array.isArray(parsed.nodes) || parsed.nodes.length === 0) {
    ElMessage.error('节点列表不能为空')
    return
  }
  if (!Array.isArray(parsed.edges)) {
    ElMessage.error('请提供有效的 edges 配置')
    return
  }

  await updateWorkflow({
    id: workflowId.value,
    name: form.value.name,
    description: form.value.description || undefined,
    nodes: parsed.nodes,
    edges: parsed.edges
  })
  notifySuccess('更新成功')
  router.push('/workflows')
}

const handleBack = () => {
  router.push('/workflows')
}

const handleLoadExample = () => {
  form.value.config = JSON.stringify(exampleWorkflow, null, 2)
}

onMounted(async () => {
  workflowId.value = Number(route.params.id)
  loading.value = true
  try {
    const detail = await getWorkflowDetail(workflowId.value)
    form.value.name = detail.name
    form.value.description = detail.description || ''
    form.value.config = JSON.stringify({ nodes: detail.nodes, edges: detail.edges }, null, 2)
  } catch {
    ElMessage.error('加载工作流详情失败')
    router.push('/workflows')
  } finally {
    loading.value = false
  }
})
</script>

<template>
  <div class="page-content">
    <div class="page-header">
      <el-button text @click="handleBack">
        <el-icon><ArrowLeft /></el-icon>
        返回
      </el-button>
    </div>

    <div class="form-card">
      <h2 class="form-title">编辑工作流</h2>

      <el-form :model="form" label-position="top">
        <el-form-item label="名称" required>
          <el-input v-model="form.name" placeholder="请输入工作流名称" maxlength="100" show-word-limit />
        </el-form-item>

        <el-form-item label="描述">
          <el-input
            v-model="form.description"
            type="textarea"
            :rows="3"
            placeholder="请输入工作流描述（可选）"
            maxlength="500"
            show-word-limit
          />
        </el-form-item>

        <el-form-item label="工作流配置" required>
          <div class="config-editor-wrapper">
            <div class="editor-toolbar">
              <el-button size="small" @click="handleLoadExample">加载示例</el-button>
              <el-button size="small" type="primary" plain @click="handleFormat">格式化</el-button>
            </div>
            <el-input
              v-model="form.config"
              type="textarea"
              :rows="20"
              placeholder="请输入工作流 JSON 配置"
              class="config-textarea"
            />
          </div>
        </el-form-item>

        <el-form-item>
          <el-button type="primary" @click="handleSubmit">提交</el-button>
          <el-button @click="handleBack">取消</el-button>
        </el-form-item>
      </el-form>
    </div>
  </div>
</template>

<style scoped>
.page-content {
  padding: var(--page-padding, 24px);
  min-height: calc(100vh - var(--header-height, 56px));
  background: var(--bg-base, #fafafa);
}

.page-header {
  margin-bottom: var(--space-4, 16px);
}

.form-card {
  background: #fff;
  border-radius: var(--radius-lg, 12px);
  padding: 32px;
  max-width: 800px;
}

.form-title {
  font-size: 20px;
  font-weight: 600;
  margin: 0 0 24px;
  color: var(--text-primary, #18181b);
}

.config-editor-wrapper {
  width: 100%;
}

.editor-toolbar {
  display: flex;
  gap: 8px;
  margin-bottom: 8px;
}

.config-textarea :deep(.el-input__inner) {
  font-family: 'Monaco', 'Menlo', 'Ubuntu Mono', monospace;
  font-size: 13px;
  line-height: 1.6;
}
</style>
