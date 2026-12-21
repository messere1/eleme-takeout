<script setup>
// 积分批次列表：按到期时间展示，已过期批次置灰划线。
import { lotExpired } from '@/domain/points'
import { formatDateTime, formatInteger } from '@/utils/format'

defineProps({
  lots: { type: Array, default: () => [] },
  error: { type: String, default: '' },
})
</script>

<template>
  <section class="card">
    <h3>积分批次</h3>
    <p class="hint">按到期时间升序；已用或已过期的批次不计入可用积分。</p>
    <p v-if="error" class="error-box" data-testid="lots-error">{{ error }}</p>
    <p v-else-if="!lots.length" class="muted" data-testid="lots-empty">暂无积分批次</p>
    <ul v-else class="lot-list">
      <li v-for="lot in lots" :key="lot.id" :data-testid="`lot-${lot.id}`" class="lot-row" :class="{ expired: lotExpired(lot) }">
        <span class="lot-remaining">{{ formatInteger(lot.remainingPoints) }}<small> / {{ formatInteger(lot.grantedPoints) }}</small></span>
        <span class="lot-expiry">{{ lotExpired(lot) ? '已过期' : `到期 ${formatDateTime(lot.expiresAt, '—')}` }}</span>
      </li>
    </ul>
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
.card h3 {
  margin: 0;
  font-size: 1rem;
}
.hint {
  margin: 0;
  color: #a07a55;
  font-size: 0.8rem;
}
.lot-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
}
.lot-row {
  display: flex;
  flex-direction: row;
  align-items: center;
  justify-content: space-between;
  gap: 0.8rem;
  padding: 0.7rem 0;
  border-bottom: 1px dashed #f0f0f0;
}
.lot-row:last-child {
  border-bottom: none;
}
.lot-remaining small {
  color: #aaa;
  font-weight: 400;
}
.lot-expiry {
  color: #888;
  font-size: 0.82rem;
}
.lot-row.expired .lot-remaining {
  color: #bbb;
  text-decoration: line-through;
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
