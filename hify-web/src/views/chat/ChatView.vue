<template>
  <div class="page-content">
    <!-- 页面标题区 -->
    <div class="page-header">
      <div class="title-left">
        <h1 class="page-title">对话</h1>
        <p class="page-desc">与 Agent 进行智能对话</p>
      </div>
      <div class="title-right">
        <button class="btn-secondary">
          <el-icon><Refresh /></el-icon>
          新建对话
        </button>
      </div>
    </div>

    <!-- 对话区域 -->
    <div class="page-card chat-card">
      <div class="chat-container">
        <div class="empty-state">
          <el-icon class="empty-icon"><ChatDotRound /></el-icon>
          <p class="empty-text">开始一段新对话</p>
          <p class="empty-hint">选择一个 Agent 开始交流</p>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ChatDotRound, Refresh } from '@element-plus/icons-vue'
</script>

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
  margin-bottom: var(--space-6, 24px);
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

.page-card {
  background: var(--bg-surface, #ffffff);
  border-radius: var(--radius-lg, 12px);
  box-shadow: var(--shadow-sm, 0 1px 2px rgba(0, 0, 0, 0.04));
  padding: var(--card-padding, 20px);
}

.chat-card {
  min-height: calc(100vh - 200px);
  display: flex;
  flex-direction: column;
}

.chat-container {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 400px;
}

.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
}

.empty-icon {
  font-size: 48px;
  color: var(--text-tertiary, #a1a1aa);
  margin-bottom: 16px;
}

.empty-text {
  font-size: 16px;
  font-weight: 500;
  color: var(--text-primary, #18181b);
  margin: 0 0 8px 0;
}

.empty-hint {
  font-size: 14px;
  color: var(--text-secondary, #52525b);
  margin: 0;
}
</style>