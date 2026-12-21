<script setup>
import { formatDateTime, formatInteger } from '@/utils/format'

defineProps({
  items: { type: Array, default: () => [] },
  error: { type: String, default: '' },
})
</script>

<template>
  <section class="card">
    <h3>兑换记录</h3>
    <p v-if="error" class="error-box" data-testid="redemptions-error">{{ error }}</p>
    <p v-else-if="!items.length" class="muted" data-testid="redemptions-empty">暂无兑换记录</p>
    <ul v-else class="entry-list">
      <li v-for="record in items" :key="record.id" :data-testid="`redemption-${record.id}`" class="entry-row">
        <div class="entry-main">
          <div class="entry-title-group">
            <span class="entry-type">{{ record.itemName }} ×{{ record.quantity }}</span>
            <span class="fee-chip num">配送费 ¥{{ ((record.deliveryFeeCents ?? 0) / 100).toFixed(2) }}</span>
          </div>
          <span class="entry-delta minus num">−{{ formatInteger(record.usedPoints) }} 积分</span>
        </div>
        <div class="entry-meta">
          <span>{{ formatDateTime(record.createdAt, '—') }}</span>
          <RouterLink :to="`/orders/${record.orderId}`" class="order-link">查看配送订单 ›</RouterLink>
        </div>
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
  gap: 0.35rem;
  padding: 0.85rem 0;
  border-bottom: 1px dashed var(--border-line);
}
.entry-row:last-child {
  border-bottom: none;
}
.entry-main {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  flex-wrap: wrap;
}
.entry-title-group {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  flex-wrap: wrap;
}
.entry-type {
  font-weight: 600;
  color: var(--text-primary);
}
.fee-chip {
  font-size: 0.74rem;
  color: var(--text-secondary);
  background: var(--surface-subtle);
  padding: 0.12rem 0.5rem;
  border-radius: 6px;
}
.entry-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.8rem;
  color: var(--text-muted);
  font-size: 0.78rem;
  flex-wrap: wrap;
}
.order-link {
  color: var(--brand-primary-deep);
  text-decoration: none;
  font-weight: 600;
  background: #fff5ed;
  padding: 0.18rem 0.65rem;
  border-radius: 999px;
}
.order-link:hover {
  background: #ffe8d6;
}
.entry-delta.minus {
  color: #d4380d;
  font-weight: 700;
  font-size: 0.96rem;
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
