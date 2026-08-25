<template>
  <header class="page-header">
    <!-- 面包屑 -->
    <div class="breadcrumb">
      <el-breadcrumb separator="/">
        <el-breadcrumb-item :to="{ path: '/' }">首页</el-breadcrumb-item>
        <el-breadcrumb-item v-for="item in breadcrumbs" :key="item.path">
          {{ item.title }}
        </el-breadcrumb-item>
      </el-breadcrumb>
    </div>

    <!-- 用户信息 -->
    <div class="user-info">
      <span class="username">Admin</span>
      <el-avatar :size="32" class="avatar">A</el-avatar>
    </div>
  </header>
</template>

<script setup lang="ts">
interface BreadcrumbItem {
  title: string
  path?: string
}

defineProps<{
  breadcrumbs?: BreadcrumbItem[]
}>()
</script>

<style scoped>
.page-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: var(--header-height, 56px);
  padding: 0 var(--page-padding, 24px);
  background: var(--bg-surface, #ffffff);
  border-bottom: 1px solid var(--table-border, #e4e4e7);
}

.breadcrumb :deep(.el-breadcrumb__item) {
  font-size: 13px;
}

.breadcrumb :deep(.el-breadcrumb__inner) {
  color: var(--text-secondary, #52525b);
}

.breadcrumb :deep(.el-breadcrumb__inner.is-link:hover) {
  color: var(--primary-600, #4f46e5);
}

.breadcrumb :deep(.el-breadcrumb__separator) {
  color: var(--text-tertiary, #a1a1aa);
}

.user-info {
  display: flex;
  align-items: center;
  gap: 10px;
}

.username {
  font-size: 13px;
  font-weight: 500;
  color: var(--text-secondary, #52525b);
}

.avatar {
  background: var(--primary-500, #6366f1);
  color: #fff;
  font-size: 13px;
  font-weight: 600;
}
</style>
