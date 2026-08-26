<template>
  <div class="page-title" :class="{ 'has-description': description || $slots.description }">
    <div class="title-left">
      <h1 class="title">{{ title }}</h1>
      <p v-if="description" class="description">{{ description }}</p>
      <slot name="description" />
    </div>
    <div class="title-right">
      <slot />
    </div>
  </div>
</template>

<script setup lang="ts">
defineProps<{
  title: string
  description?: string
}>()
</script>

<style scoped>
.page-title {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-4, 16px);
  margin-bottom: var(--space-6, 24px);
}

.page-title.has-description {
  align-items: center;
}

.title-left {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.title {
  font-size: var(--text-xl, 20px);
  font-weight: 600;
  color: var(--text-primary, #18181b);
  letter-spacing: var(--tracking-tight, -0.02em);
  line-height: var(--leading-tight, 1.25);
  margin: 0;
}

.description {
  font-size: var(--text-sm, 12px);
  color: var(--text-secondary, #52525b);
  margin: 0;
  line-height: var(--leading-normal, 1.5);
}

.title-right {
  display: flex;
  align-items: center;
  gap: var(--space-3, 12px);
  flex-shrink: 0;
}
</style>