<script setup>
// 钱包资金流水列表：类型筛选 + 分页 + 收支方向展示，加载逻辑由父页面注入。
import {
  WALLET_TRANSACTION_TYPES,
  isOutflow,
  walletTxnStatusText,
  walletTxnTypeText,
} from '@/domain/wallet'
import { formatDateTime, formatMoney } from '@/utils/format'

defineProps({
  items: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  page: { type: Number, default: 1 },
  totalPages: { type: Number, default: 1 },
  total: { type: Number, default: 0 },
  wallet: { type: Object, default: null },
})

const emit = defineEmits(['filter-change', 'prev', 'next'])
const type = defineModel('type', { type: String, default: '' })
</script>

<template>
  <section class="txns">
    <div class="txns-head">
      <h3>资金流水</h3>
      <select v-model="type" data-testid="txn-type-filter" @change="emit('filter-change')">
        <option v-for="[key, label] in WALLET_TRANSACTION_TYPES" :key="key || 'all'" :value="key">{{ label }}</option>
      </select>
    </div>

    <p v-if="loading" class="muted">流水加载中…</p>
    <p v-else-if="error" class="error-box" data-testid="txn-error">{{ error }}</p>
    <p v-else-if="!items.length" class="muted" data-testid="txn-empty">暂无资金流水</p>

    <ul v-else class="txn-list">
      <li v-for="txn in items" :key="txn.id" :data-testid="`txn-${txn.id}`" class="txn-row">
        <div class="txn-main">
          <span class="txn-type">{{ walletTxnTypeText(txn.type) }}</span>
          <span class="txn-amount" :class="{ out: isOutflow(txn, wallet) }">
            {{ isOutflow(txn, wallet) ? '−' : '+' }}¥{{ formatMoney(txn.amount) }}
          </span>
        </div>
        <div class="txn-meta">
          <span>{{ formatDateTime(txn.createdAt, '—') }}</span>
          <span class="txn-status" :class="String(txn.status).toLowerCase()">{{ walletTxnStatusText(txn.status) }}</span>
        </div>
      </li>
    </ul>

    <div v-if="totalPages > 1" class="pager">
      <button :disabled="page <= 1 || loading" data-testid="txn-prev" @click="emit('prev')">上一页</button>
      <span data-testid="txn-page">第 {{ page }} / {{ totalPages }} 页（{{ total }} 笔）</span>
      <button :disabled="page >= totalPages || loading" data-testid="txn-next" @click="emit('next')">下一页</button>
    </div>
  </section>
</template>

<style scoped>
.txns {
  background: #fff;
  border-radius: var(--card-radius);
  padding: 1rem 1.2rem;
  box-shadow: 0 6px 24px rgba(0, 0, 0, 0.06);
  display: flex;
  flex-direction: column;
  gap: 0.6rem;
}
.txns h3 {
  margin: 0;
  font-size: 1rem;
}
.txns-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.6rem;
  flex-wrap: wrap;
}
.txns-head select {
  border: 1px solid #eee;
  border-radius: 10px;
  padding: 0.55rem 0.7rem;
  font: inherit;
  color: #333;
  background: #fff;
}
.txn-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
}
.txn-row {
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
  padding: 0.7rem 0;
  border-bottom: 1px dashed #f0f0f0;
}
.txn-row:last-child {
  border-bottom: none;
}
.txn-main,
.txn-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.8rem;
}
.txn-type {
  font-weight: 600;
}
.txn-amount {
  color: #2f9e44;
  font-weight: 700;
}
.txn-amount.out {
  color: #333;
}
.txn-meta {
  color: #aaa;
  font-size: 0.8rem;
}
.txn-status {
  border-radius: 999px;
  padding: 0.05rem 0.5rem;
  background: #f2f2f2;
  color: #777;
}
.txn-status.succeeded {
  background: #eaf7ee;
  color: #2f9e44;
}
.txn-status.failed {
  background: #fdecea;
  color: #c62828;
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
  background: #fff7f5;
  border: 1px solid #ffd9cc;
  border-radius: 12px;
  padding: 0.8rem 1rem;
  color: #b3261e;
  margin: 0;
  font-size: 0.88rem;
}
</style>
