<script setup>
// 积分明细列表：类型筛选 + 分页，数据加载由父页面通过 usePagedList 提供。
import { POINT_ENTRY_TYPES, pointEntryTypeText } from '@/domain/points'
import { formatDateTime, formatInteger } from '@/utils/format'

defineProps({
  items: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  page: { type: Number, default: 1 },
  totalPages: { type: Number, default: 1 },
})

const emit = defineEmits(['filter-change', 'prev', 'next'])
const type = defineModel('type', { type: String, default: '' })
</script>

<template>
  <section class="card">
    <div class="card-head">
      <h3>积分明细</h3>
      <select v-model="type" data-testid="points-type-filter" @change="emit('filter-change')">
        <option v-for="[key, label] in POINT_ENTRY_TYPES" :key="key || 'all'" :value="key">{{ label }}</option>
      </select>
    </div>
    <p v-if="loading" class="muted">加载中…</p>
    <p v-else-if="error" class="error-box" data-testid="entries-error">{{ error }}</p>
    <p v-else-if="!items.length" class="muted" data-testid="entries-empty">暂无积分明细</p>
    <ul v-else class="entry-list">
      <li v-for="entry in items" :key="entry.id" :data-testid="`entry-${entry.id}`" class="entry-row">
        <div class="entry-main">
          <span class="entry-type">{{ pointEntryTypeText(entry.type) }}</span>
          <span class="entry-delta" :class="{ minus: Number(entry.delta) < 0 }">
            {{ Number(entry.delta) > 0 ? '+' : '' }}{{ formatInteger(entry.delta) }}
          </span>
        </div>
        <div class="entry-meta">
          <span>{{ formatDateTime(entry.createdAt, '—') }}</span>
          <span>余额 {{ formatInteger(entry.balanceAfter) }}</span>
          <span v-if="entry.ruleVersion">规则 v{{ entry.ruleVersion }}</span>
        </div>
      </li>
    </ul>
    <div v-if="totalPages > 1" class="pager">
      <button :disabled="page <= 1 || loading" data-testid="entries-prev" @click="emit('prev')">上一页</button>
      <span>第 {{ page }} / {{ totalPages }} 页</span>
      <button :disabled="page >= totalPages || loading" data-testid="entries-next" @click="emit('next')">下一页</button>
    </div>
  </section>
</template>

<style scoped>
.card {
  background: #fff;
  border-radius: var(--card-radius);
  padding: 1rem 1.2rem;
  box-shadow: 0 6px 24px rgba(0, 0, 0, 0.06);
  display: flex;
  flex-direction: column;
  gap: 0.6rem;
}
.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.6rem;
  flex-wrap: wrap;
}
.card-head h3,
.card h3 {
  margin: 0;
  font-size: 1rem;
}
.card-head select {
  border: 1px solid #eee;
  border-radius: 10px;
  padding: 0.45rem 0.7rem;
  font: inherit;
  background: #fff;
}
.entry-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
}
.entry-row {
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
  padding: 0.7rem 0;
  border-bottom: 1px dashed #f0f0f0;
}
.entry-row:last-child {
  border-bottom: none;
}
.entry-main {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.8rem;
}
.entry-meta {
  display: flex;
  gap: 0.8rem;
  color: #aaa;
  font-size: 0.78rem;
  flex-wrap: wrap;
}
.entry-type {
  font-weight: 600;
}
.entry-delta {
  color: #2f9e44;
  font-weight: 700;
}
.entry-delta.minus {
  color: #d4380d;
}
.pager {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.6rem;
  font-size: 0.85rem;
  color: #888;
}
.pager button {
  border: 1px solid #eee;
  background: #fff;
  border-radius: 999px;
  padding: 0.3rem 0.9rem;
  cursor: pointer;
}
.pager button:disabled {
  color: #ccc;
  cursor: not-allowed;
}
.muted {
  color: #aaa;
  text-align: center;
  margin: 0;
}
.error-box {
  margin: 0;
  background: #fff7f5;
  border: 1px solid #ffd9cc;
  border-radius: 10px;
  padding: 0.6rem 0.9rem;
  color: #b3261e;
  font-size: 0.86rem;
}
</style>
