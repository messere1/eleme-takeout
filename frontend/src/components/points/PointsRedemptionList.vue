<script setup>
// 积分兑换记录列表。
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
          <span class="entry-type">{{ record.itemName }} ×{{ record.quantity }}</span>
          <small>配送费 ¥{{ ((record.deliveryFeeCents ?? 0) / 100).toFixed(2) }}</small>
          <span class="entry-delta minus">−{{ formatInteger(record.usedPoints) }}</span>
        </div>
        <div class="entry-meta">
          <span>{{ formatDateTime(record.createdAt, '—') }}</span>
          <RouterLink :to="`/orders/${record.orderId}`">查看订单 ›</RouterLink>
        </div>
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
  flex-direction: row;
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
