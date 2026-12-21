<script setup>
// 店内视图切换：点菜 / 评价 / 商家信息。
defineProps({
  activeTab: { type: String, default: 'menu' },
  shopId: { type: [Number, String], required: true },
  reviewSummary: { type: Object, default: null },
})

const emit = defineEmits(['update:activeTab'])
</script>

<template>
  <nav class="store-tabs" role="tablist">
    <button type="button" class="store-tab" :class="{ active: activeTab === 'menu' }" @click="emit('update:activeTab', 'menu')">
      点菜
    </button>
    <RouterLink :to="`/shops/${shopId}/reviews`" class="store-tab link-tab">
      评价 {{ reviewSummary ? `(${reviewSummary.total})` : '' }}
    </RouterLink>
    <button type="button" class="store-tab" :class="{ active: activeTab === 'info' }" @click="emit('update:activeTab', 'info')">
      商家信息
    </button>
  </nav>
</template>

<style scoped>
.store-tabs {
  display: flex;
  align-items: center;
  gap: 1.4rem;
  border-bottom: 1px solid #f0f1f5;
  padding: 0 0.25rem;
}
.store-tab {
  position: relative;
  border: none;
  background: transparent;
  padding: 0.55rem 0.2rem;
  font-size: 0.95rem;
  font-weight: 600;
  color: var(--text-secondary);
  text-decoration: none;
  cursor: pointer;
}
.store-tab.active {
  color: var(--text-primary);
  font-weight: 600;
}
.store-tab.active::after {
  content: '';
  position: absolute;
  left: 0;
  right: 0;
  bottom: -1px;
  height: 3px;
  border-radius: 999px;
  background: var(--brand-gradient);
}
</style>
