<script setup>
// 商家退款审批（SRS V2.0 FR-S05 / §7.5）。审批结果决定钱包退回额与积分退回。
import { onMounted, ref } from 'vue'
import { describeError } from '@/api/v2/client'
import { decideMerchantRefund, listMerchantRefunds } from '@/api/v2/refunds'
import { refundStatusText } from '@/domain/refund'
import { usePagedList } from '@/composables/usePagedList'
import { formatDateTime, formatMoney } from '@/utils/format'

const PAGE_SIZE = 10
const status = ref('PENDING')
const acting = ref(0)
const message = ref('')

const STATUS_OPTIONS = [
  ['PENDING', '待处理'],
  ['APPROVED', '已通过'],
  ['REJECTED', '已驳回'],
  ['', '全部'],
]

const {
  items,
  page,
  totalPages,
  total,
  loading,
  error: loadError,
  load,
} = usePagedList(
  ({ page: nextPage, size, filter }) => listMerchantRefunds({ status: filter || undefined, page: nextPage, size }),
  { pageSize: PAGE_SIZE, errorText: describeError, getFilter: () => status.value },
)

async function decide(refund, next) {
  if (acting.value) return
  acting.value = refund.refundId
  message.value = ''
  try {
    const data = await decideMerchantRefund(refund.refundId, next)
    message.value = `退款 #${refund.refundId} 已${next === 'APPROVED' ? '通过' : '驳回'}，钱包退回 ¥${formatMoney(data.walletRefundedAmount)}，积分退回 ${data.pointsReturned || 0}`
    await load()
  } catch (error) {
    message.value = describeError(error)
  } finally {
    acting.value = 0
  }
}

onMounted(() => load(1))
</script>

<template>
  <section class="merchant-refunds">
    <header class="head">
      <div>
        <h2>退款审批</h2>
        <p class="muted">通过后退款金额进入顾客钱包；驳回不产生资金变动。</p>
      </div>
      <select v-model="status" data-testid="mrefund-status-filter" @change="load(1)">
        <option v-for="[key, label] in STATUS_OPTIONS" :key="key || 'all'" :value="key">{{ label }}</option>
      </select>
    </header>

    <p v-if="message" class="feedback" data-testid="mrefund-message">{{ message }}</p>

    <p v-if="loading" class="muted">加载中…</p>
    <p v-else-if="loadError" class="error-box" data-testid="mrefund-error">{{ loadError }}</p>
    <p v-else-if="!items.length" class="muted" data-testid="mrefund-empty">暂无退款申请</p>

    <ul v-else class="list">
      <li v-for="refund in items" :key="refund.refundId" :data-testid="`mrefund-${refund.refundId}`" class="row">
        <div class="row-main">
          <span>订单 #{{ refund.orderId }}</span>
          <strong>¥{{ formatMoney(refund.amount) }}</strong>
        </div>
        <div class="row-meta">
          <span class="badge" :class="String(refund.status).toLowerCase()">{{ refundStatusText(refund.status) }}</span>
          <span>{{ formatDateTime(refund.createdAt, '—') }}</span>
        </div>
        <p class="reason">原因：{{ refund.reason }}</p>
        <div v-if="refund.evidenceUrls?.length" class="evidence-links">
          <a v-for="url in refund.evidenceUrls" :key="url" :href="url" target="_blank" rel="noopener noreferrer">{{ url }}</a>
        </div>
        <p v-if="refund.status === 'APPROVED'" class="settled-meta num">
          钱包退回 ¥{{ formatMoney(refund.walletRefundedAmount) }}
          · 返还积分 {{ refund.pointsReturned || 0 }}
          <span v-if="refund.pointsRevoked"> · 撤销积分 {{ refund.pointsRevoked }}</span>
          <span v-if="Number(refund.rewardRecoveredAmount) > 0"> · 扣回优惠 ¥{{ formatMoney(refund.rewardRecoveredAmount) }}</span>
        </p>
        <div v-if="refund.status === 'PENDING'" class="row-actions">
          <button class="danger" :disabled="acting === refund.refundId" :data-testid="`mrefund-reject-${refund.refundId}`" @click="decide(refund, 'REJECTED')">驳回</button>
          <button class="primary" :disabled="acting === refund.refundId" :data-testid="`mrefund-approve-${refund.refundId}`" @click="decide(refund, 'APPROVED')">通过</button>
        </div>
      </li>
    </ul>

    <div v-if="totalPages > 1" class="pager">
      <button :disabled="page <= 1 || loading" @click="load(page - 1)">上一页</button>
      <span>第 {{ page }} / {{ totalPages }} 页（{{ total }} 条）</span>
      <button :disabled="page >= totalPages || loading" @click="load(page + 1)">下一页</button>
    </div>
  </section>
</template>

<style scoped>
.merchant-refunds {
  max-width: 46rem;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 0.8rem;
}
.head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 0.8rem;
  flex-wrap: wrap;
}
.head h2 {
  margin: 0;
}
.head select {
  border: 1px solid #eee;
  border-radius: 10px;
  padding: 0.45rem 0.7rem;
  font: inherit;
  background: #fff;
}
.list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 0.7rem;
}
.row {
  background: #fff;
  border: 1px solid var(--border-soft);
  border-radius: 14px;
  padding: 1rem 1.15rem;
  box-shadow: var(--shadow-card);
  display: flex;
  flex-direction: column;
  gap: 0.42rem;
}
.evidence-links {
  display: flex;
  gap: 0.4rem;
  flex-wrap: wrap;
}
.evidence-links a {
  font-size: 0.78rem;
  color: var(--brand-primary-deep);
  background: #fff5ed;
  padding: 0.16rem 0.55rem;
  border-radius: 6px;
  text-decoration: none;
}
.settled-meta {
  margin: 0;
  padding: 0.45rem 0.7rem;
  border-radius: 9px;
  background: var(--surface-subtle);
  color: var(--text-secondary);
  font-size: 0.8rem;
}
.row-main,
.row-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.8rem;
}
.row-main strong {
  color: #ff5000;
}
.row-meta {
  color: #aaa;
  font-size: 0.8rem;
}
.badge {
  border-radius: 999px;
  padding: 0.05rem 0.55rem;
  background: #f2f2f2;
  color: #777;
}
.badge.approved {
  background: #eaf7ee;
  color: #2f9e44;
}
.badge.rejected {
  background: #fdecea;
  color: #c62828;
}
.badge.pending {
  background: #fff6e5;
  color: #b26a00;
}
.reason {
  margin: 0;
  font-size: 0.88rem;
  color: #444;
  word-break: break-all;
}
.row-actions {
  display: flex;
  justify-content: flex-end;
  gap: 0.6rem;
}
.row-actions button {
  border: none;
  border-radius: 999px;
  padding: 0.45rem 1.2rem;
  font-weight: 700;
  cursor: pointer;
}
.primary {
  background: var(--brand-gradient);
  color: #fff;
}
.primary:disabled,
.danger:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
.danger {
  background: #fdecea;
  color: #c62828;
}
.feedback {
  margin: 0;
  background: #f6fff8;
  border: 1px solid #d6efdc;
  color: #23582f;
  border-radius: 10px;
  padding: 0.6rem 0.9rem;
  font-size: 0.86rem;
}
.muted {
  margin: 0;
  color: #999;
  font-size: 0.86rem;
  text-align: center;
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
