<template>
  <div class="page-content">
    <slot />
  </div>
</template>

<style scoped>
.page-content {
  padding: var(--page-padding, 24px);
  min-height: calc(100vh - var(--header-height, 56px));
  background: var(--bg-base, #fafafa);
}
</style>