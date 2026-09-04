<template>
  <div class="app-layout">
    <!-- 侧边栏 -->
    <aside class="sidebar" :class="{ 'is-collapsed': isCollapsed }">
      <!-- Logo 区域 -->
      <div class="sidebar-header">
        <div class="logo">
          <span class="logo-text">Starry</span>
          <span class="logo-subtitle">AI Agent Platform</span>
        </div>
      </div>

      <!-- 导航菜单 -->
      <nav class="sidebar-nav">
        <router-link
          v-for="item in menuItems"
          :key="item.path"
          :to="item.path"
          class="nav-item"
          :class="{ 'is-active': isActive(item.path) }"
        >
          <el-icon class="nav-icon"><component :is="item.icon" /></el-icon>
          <span class="nav-text">{{ item.label }}</span>
          <span class="nav-indicator"></span>
        </router-link>
      </nav>

      <!-- 底部区域 -->
      <div class="sidebar-footer">
        <button class="collapse-btn" @click="toggleCollapse">
          <el-icon :size="16">
            <ArrowLeft v-if="!isCollapsed" />
            <ArrowRight v-else />
          </el-icon>
          <span v-if="!isCollapsed" class="btn-text">收起</span>
        </button>
        <div class="version">v1.0.0</div>
      </div>
    </aside>

    <!-- 右侧内容区 -->
    <div class="content-wrapper">
      <!-- 顶部导航栏 -->
      <header class="top-header">
        <div class="breadcrumb">
          <el-breadcrumb separator="/">
            <el-breadcrumb-item :to="{ path: '/' }">首页</el-breadcrumb-item>
            <el-breadcrumb-item v-for="item in breadcrumbs" :key="item.path">
              {{ item.title }}
            </el-breadcrumb-item>
          </el-breadcrumb>
        </div>
        <div class="user-info">
          <span class="username">Admin</span>
          <el-avatar :size="32" class="avatar">A</el-avatar>
        </div>
      </header>

      <!-- 主内容区 -->
      <main class="main-content">
        <router-view />
      </main>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed } from 'vue'
import { useRoute } from 'vue-router'
import {
  Setting,
  User,
  ChatDotRound,
  ArrowLeft,
  ArrowRight,
  Document,
  Operation,
  Tools
} from '@element-plus/icons-vue'

const route = useRoute()
const isCollapsed = ref(false)

const menuItems = [
  { path: '/provider', label: '模型管理', icon: Setting, title: '模型管理' },
  { path: '/agent', label: 'Agent 管理', icon: User, title: 'Agent 管理' },
  { path: '/mcp', label: 'MCP 工具', icon: Tools, title: 'MCP 工具' },
  { path: '/workflows', label: '工作流', icon: Operation, title: '工作流' },
  { path: '/knowledge-bases', label: '知识库', icon: Document, title: '知识库' },
  { path: '/chat', label: '对话', icon: ChatDotRound, title: '对话' }
]

const breadcrumbs = computed(() => {
  const current = menuItems.find(item => route.path.startsWith(item.path))
  return current ? [{ title: current.title, path: current.path }] : []
})

const isActive = (path: string) => {
  return route.path.startsWith(path)
}

const toggleCollapse = () => {
  isCollapsed.value = !isCollapsed.value
}

// 浏览器宽度小于 1200px 时自动折叠
const mediaQuery = window.matchMedia('(max-width: 1199px)')
const handleMediaChange = (e: MediaQueryListEvent | MediaQueryList) => {
  isCollapsed.value = e.matches
}
handleMediaChange(mediaQuery)
mediaQuery.addEventListener('change', handleMediaChange)
</script>

<style scoped>
/* ══════════════════════════════════════════════════════════════════════
   布局
   ══════════════════════════════════════════════════════════════════════ */
.app-layout {
  display: flex;
  width: 100vw;
  height: 100vh;
  overflow: hidden;
}

.content-wrapper {
  flex: 1;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.main-content {
  flex: 1;
  overflow: auto;
  background: var(--bg-base, #fafafa);
}

/* ══════════════════════════════════════════════════════════════════════
   顶部导航栏
   ══════════════════════════════════════════════════════════════════════ */
.top-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: var(--header-height, 56px);
  padding: 0 var(--page-padding, 24px);
  background: var(--bg-surface, #ffffff);
  border-bottom: 1px solid var(--table-border, #e4e4e7);
  flex-shrink: 0;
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

/* ══════════════════════════════════════════════════════════════════════
   侧边栏
   ══════════════════════════════════════════════════════════════════════ */
.sidebar {
  width: var(--sidebar-width, 240px);
  height: 100vh;
  display: flex;
  flex-direction: column;
  background: var(--sidebar-bg, #0f0f14);
  border-right: 1px solid var(--sidebar-border, rgba(255, 255, 255, 0.06));
  transition: width 0.3s cubic-bezier(0.4, 0, 0.2, 1);
  position: relative;
  overflow: hidden;
  flex-shrink: 0;
}

.sidebar.is-collapsed {
  width: var(--sidebar-width-collapsed, 64px);
}

/* 顶部 Logo */
.sidebar-header {
  padding: 24px 20px;
  border-bottom: 1px solid var(--sidebar-border, rgba(255, 255, 255, 0.06));
}

.logo {
  display: flex;
  flex-direction: column;
  gap: 4px;
  overflow: hidden;
}

.logo-text {
  font-size: 24px;
  font-weight: 700;
  letter-spacing: -0.02em;
  background: var(--primary-glow, linear-gradient(135deg, #818cf8 0%, #6366f1 50%, #4f46e5 100%));
  -webkit-background-clip: text;
  -webkit-text-fill-color: transparent;
  background-clip: text;
  white-space: nowrap;
}

.logo-subtitle {
  font-size: 11px;
  font-weight: 500;
  letter-spacing: 0.05em;
  text-transform: uppercase;
  color: var(--sidebar-text, #71717a);
  white-space: nowrap;
}

/* 折叠时隐藏文字 */
.is-collapsed .logo-text,
.is-collapsed .logo-subtitle {
  opacity: 0;
  width: 0;
  overflow: hidden;
}

/* ══════════════════════════════════════════════════════════════════════
   导航菜单
   ══════════════════════════════════════════════════════════════════════ */
.sidebar-nav {
  flex: 1;
  padding: 16px 12px;
  display: flex;
  flex-direction: column;
  gap: 4px;
  overflow: hidden;
}

.nav-item {
  position: relative;
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 12px;
  border-radius: var(--radius-md, 8px);
  text-decoration: none;
  color: var(--sidebar-text, #71717a);
  font-size: 14px;
  font-weight: 500;
  transition: all 0.15s ease;
  overflow: hidden;
}

.nav-item:hover {
  background: var(--sidebar-item-hover, rgba(255, 255, 255, 0.04));
  color: var(--sidebar-text-hover, #a1a1aa);
}

.nav-item.is-active {
  background: var(--sidebar-item-active, rgba(99, 102, 241, 0.15));
  color: var(--sidebar-text-active, #ffffff);
}

/* 选中态左侧指示线 */
.nav-indicator {
  position: absolute;
  left: 0;
  top: 50%;
  transform: translateY(-50%);
  width: 3px;
  height: 0;
  background: var(--primary-500, #6366f1);
  border-radius: 0 2px 2px 0;
  transition: height 0.2s ease;
}

.nav-item.is-active .nav-indicator {
  height: 20px;
}

/* 图标 */
.nav-icon {
  flex-shrink: 0;
  width: 20px;
  height: 20px;
  font-size: 18px;
}

/* 文字（折叠时隐藏） */
.nav-text {
  white-space: nowrap;
  overflow: hidden;
  transition: opacity 0.2s ease;
}

.is-collapsed .nav-text {
  opacity: 0;
  width: 0;
}

/* ══════════════════════════════════════════════════════════════════════
   底部
   ══════════════════════════════════════════════════════════════════════ */
.sidebar-footer {
  padding: 16px 12px;
  border-top: 1px solid var(--sidebar-border, rgba(255, 255, 255, 0.06));
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.collapse-btn {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  width: 100%;
  padding: 8px 12px;
  background: transparent;
  border: 1px solid var(--sidebar-border, rgba(255, 255, 255, 0.1));
  border-radius: var(--radius-md, 8px);
  color: var(--sidebar-text, #71717a);
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.15s ease;
}

.collapse-btn:hover {
  background: var(--sidebar-item-hover, rgba(255, 255, 255, 0.04));
  border-color: rgba(255, 255, 255, 0.15);
  color: var(--sidebar-text-hover, #a1a1aa);
}

.btn-text {
  white-space: nowrap;
  overflow: hidden;
  transition: opacity 0.2s ease;
}

.is-collapsed .btn-text {
  opacity: 0;
  width: 0;
}

.version {
  text-align: center;
  font-size: 11px;
  color: var(--sidebar-text, #52525b);
  font-weight: 500;
  letter-spacing: 0.02em;
}

/* ══════════════════════════════════════════════════════════════════════
   滚动条美化
   ══════════════════════════════════════════════════════════════════════ */
.sidebar-nav::-webkit-scrollbar {
  width: 4px;
}

.sidebar-nav::-webkit-scrollbar-track {
  background: transparent;
}

.sidebar-nav::-webkit-scrollbar-thumb {
  background: rgba(255, 255, 255, 0.1);
  border-radius: 4px;
}

.sidebar-nav::-webkit-scrollbar-thumb:hover {
  background: rgba(255, 255, 255, 0.2);
}

/* ══════════════════════════════════════════════════════════════════════
   响应式：窄屏隐藏非关键列
   ══════════════════════════════════════════════════════════════════════ */
@media (max-width: 1199px) {
  .hidden-col {
    display: none !important;
  }
}
</style>
