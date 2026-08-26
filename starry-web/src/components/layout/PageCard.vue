<template>
  <div class="page-card">
    <slot />
  </div>
</template>

<style scoped>
.page-card {
  background: var(--bg-surface, #ffffff);
  border-radius: var(--radius-lg, 12px);
  box-shadow: var(--shadow-sm, 0 1px 2px rgba(0, 0, 0, 0.04));
  padding: var(--card-padding, 20px);
}

.page-card + .page-card {
  margin-top: var(--space-4, 16px);
}
</style>