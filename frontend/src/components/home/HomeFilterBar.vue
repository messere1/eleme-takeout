<script setup>
// 店铺流筛选栏：排序策略选项 + 快捷筛选开关。
import { QUICK_FILTERS, SORT_OPTIONS } from '@/domain/storefront'

defineProps({
  sortKey: { type: String, default: 'default' },
  openOnly: { type: Boolean, default: false },
  freeDelivery: { type: Boolean, default: false },
  highRated: { type: Boolean, default: false },
})

const emit = defineEmits(['update:sortKey', 'toggle'])

function isFilterActive(key, props) {
  return key === 'openOnly' ? props.openOnly : key === 'freeDelivery' ? props.freeDelivery : props.highRated
}
</script>

<template>
  <div class="filter-bar">
    <div class="sort-tabs" role="tablist">
      <button
        v-for="opt in SORT_OPTIONS"
        :key="opt.key"
        type="button"
        class="sort-tab"
        :class="{ active: sortKey === opt.key }"
        @click="emit('update:sortKey', opt.key)"
      >{{ opt.label }}</button>
    </div>
    <div class="quick-filters">
      <button
        v-for="filter in QUICK_FILTERS"
        :key="filter.key"
        type="button"
        class="q-chip"
        :class="{ active: isFilterActive(filter.key, $props) }"
        @click="emit('toggle', filter.key)"
      >
        {{ filter.label }}
      </button>
    </div>
  </div>
</template>

<style scoped>
.filter-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.6rem;
  flex-wrap: wrap;
  background: #ffffff;
  border-radius: 14px;
  padding: 0.55rem 0.8rem;
  border: 1px solid var(--border-soft);
}
.sort-tabs {
  display: flex;
  align-items: center;
  gap: 0.25rem;
  flex-wrap: wrap;
}
.sort-tab {
  border: none;
  background: transparent;
  color: var(--text-secondary);
  font-size: 0.84rem;
  font-weight: 500;
  padding: 0.3rem 0.65rem;
  border-radius: 999px;
  cursor: pointer;
}
.sort-tab.active {
  background: #fff1e6;
  color: #ff4500;
  font-weight: 700;
}
.quick-filters {
  display: flex;
  align-items: center;
  gap: 0.4rem;
  flex-wrap: wrap;
}
.q-chip {
  border: 1px solid #e5e7eb;
  background: #f8f9fb;
  color: var(--text-secondary);
  border-radius: 999px;
  padding: 0.24rem 0.68rem;
  font-size: 0.76rem;
  cursor: pointer;
  transition: all 0.15s ease;
}
.q-chip.active {
  border-color: #ff6a00;
  background: #fff2e8;
  color: #e64500;
  font-weight: 700;
}
</style>
