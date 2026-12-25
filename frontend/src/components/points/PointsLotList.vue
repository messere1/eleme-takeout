<script setup>
import { lotExpired } from '@/domain/points'
import { formatDateTime, formatInteger } from '@/utils/format'

defineProps({
  lots: { type: Array, default: () => [] },
  error: { type: String, default: '' },
})

function remainPct(lot) {
  const granted = Number(lot.grantedPoints) || 0
  if (granted <= 0) return 0
  return Math.min(100, Math.max(0, Math.round((Number(lot.remainingPoints) / granted) * 100)))
}

function expiringSoon(lot) {
  if (lotExpired(lot) || !lot.expiresAt) return false
  const ms = Date.parse(lot.expiresAt) - Date.now()
  return ms > 0 && ms <= 30 * 24 * 3600 * 1000
}
</script>

<template>
  <section class="card">
    <h3>积分批次</h3>
    <p class="hint">按到期时间升序优先扣减；已用或已过期的批次不计入可用积分。</p>
    <p v-if="error" class="error-box" data-testid="lots-error">{{ error }}</p>
    <p v-else-if="!lots.length" class="muted" data-testid="lots-empty">暂无积分批次</p>
    <ul v-else class="lot-list">
      <li
        v-for="lot in lots"
        :key="lot.id"
        :data-testid="`lot-${lot.id}`"
        class="lot-row"
        :class="{ expired: lotExpired(lot) }"
      >
        <div class="lot-top">
          <span class="lot-remaining num">
            {{ formatInteger(lot.remainingPoints) }}<small> / {{ formatInteger(lot.grantedPoints) }} 积分</small>
          </span>
          <span class="lot-badge" :class="{ expired: lotExpired(lot), soon: expiringSoon(lot) }">
            {{ lotExpired(lot) ? '已过期' : expiringSoon(lot) ? '即将到期' : '有效' }}
          </span>
        </div>
        <div class="lot-bar" aria-hidden="true">
          <div class="lot-bar-fill" :style="{ width: remainPct(lot) + '%' }"></div>
        </div>
        <span class="lot-expiry">{{ lotExpired(lot) ? '已过期失效' : `有效期至 ${formatDateTime(lot.expiresAt, '—')}` }}</span>
      </li>
    </ul>
  </section>
</template>

<style scoped>
.card {
  background: #fff;
  border: 1px solid var(--border-soft);
  border-radius: 16px;
  padding: 1.1rem 1.25rem;
  box-shadow: var(--shadow-card);
  display: flex;
  flex-direction: column;
  gap: 0.65rem;
}
.card h3 {
  margin: 0;
  font-size: 1.02rem;
  font-weight: 600;
}
.hint {
  margin: 0;
  color: #9e6b3b;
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
  flex-direction: column;
  gap: 0.42rem;
  padding: 0.8rem 0;
  border-bottom: 1px dashed var(--border-line);
}
.lot-row:last-child {
  border-bottom: none;
}
.lot-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
}
.lot-remaining {
  font-size: 1.05rem;
  font-weight: 700;
  color: var(--text-primary);
}
.lot-remaining small {
  color: var(--text-muted);
  font-weight: 400;
  font-size: 0.82rem;
}
.lot-badge {
  padding: 0.14rem 0.55rem;
  border-radius: 999px;
  font-size: 0.74rem;
  font-weight: 600;
  background: #edf9f0;
  color: #1f7a3e;
}
.lot-badge.soon {
  background: #fff5ed;
  color: #d94600;
}
.lot-badge.expired {
  background: #f2f4f7;
  color: #8b93a0;
}
.lot-bar {
  height: 0.36rem;
  border-radius: 999px;
  background: #f1f3f7;
  overflow: hidden;
}
.lot-bar-fill {
  height: 100%;
  border-radius: 999px;
  background: var(--brand-gradient);
}
.lot-row.expired .lot-bar-fill {
  background: #cbd2dc;
}
.lot-expiry {
  color: var(--text-muted);
  font-size: 0.78rem;
}
.lot-row.expired .lot-remaining {
  color: #b4bcc8;
  text-decoration: line-through;
}
.muted {
  color: var(--text-muted);
  text-align: center;
  padding: 1.2rem 0;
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
