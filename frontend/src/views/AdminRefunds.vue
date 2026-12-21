<script setup>
// 管理端 · 退款审批（SRS V2.0 FR-A02 / FR-S06 / §7.5）。
// 平台在商家超时未处理时可强制介入；通过后由后台退款执行器原路退回钱包并回滚积分。
import { computed, onMounted, reactive, ref } from 'vue'
import AdminShell from '@/components/AdminShell.vue'
import { describeError } from '@/api/v2/client'
import { decideAdminRefund, listAdminRefunds } from '@/api/v2/refunds'
import { formatDateTime, formatMoney } from '@/utils/format'

const STATUS_TEXT = { PENDING: '待处理', APPROVED: '已通过', REJECTED: '已驳回', FAILED: '执行失败' }
const STATUS_FILTERS = [
  { value: 'PENDING', label: '待处理' },
  { value: 'APPROVED', label: '已通过' },
  { value: 'REJECTED', label: '已驳回' },
  { value: 'FAILED', label: '执行失败' },
  { value: 'ALL', label: '全部' },
]

const filters = reactive({ status: 'PENDING', orderId: '', page: 1, size: 10 })
const data = ref(null)
const loading = ref(false)
const error = ref('')
const draft = reactive({})
const busyId = ref(null)
const message = ref({ type: '', text: '' })

const rows = computed(() => data.value?.items || [])
const totalPages = computed(() => data.value?.totalPages || 1)

const fmtAmount = (value) => `¥${formatMoney(value)}`
const fmtTime = (value) => formatDateTime(value, '—')

async function load() {
  loading.value = true
  error.value = ''
  try {
    data.value = await listAdminRefunds({
      status: filters.status === 'ALL' ? undefined : filters.status,
      orderId: filters.orderId.trim() || undefined,
      page: filters.page,
      size: filters.size,
    })
    for (const refund of data.value?.items || []) {
      if (!draft[refund.refundId]) draft[refund.refundId] = { note: '' }
    }
  } catch (err) {
    data.value = null
    error.value = describeError(err)
  } finally {
    loading.value = false
  }
}

function setStatusFilter(value) {
  filters.status = value
  filters.page = 1
  load()
}

function goPage(value) {
  const next = Math.min(Math.max(1, value), totalPages.value)
  if (next === filters.page) return
  filters.page = next
  load()
}

function noteFor(refund) {
  return draft[refund.refundId]?.note ?? ''
}

async function decide(refund, approved) {
  message.value = { type: '', text: '' }
  const note = noteFor(refund).trim()
  if (!approved && !note) {
    message.value = { type: 'error', text: '驳回时必须填写原因' }
    return
  }
  busyId.value = refund.refundId
  try {
    const result = await decideAdminRefund(refund.refundId, approved ? 'APPROVED' : 'REJECTED')
    if (result.status === 'APPROVED') {
      message.value = {
        type: 'ok',
        text: `退款 ${refund.refundId} 已通过：退回钱包 ${fmtAmount(result.walletRefundedAmount)}，返还积分 ${result.pointsReturned || 0}`,
      }
    } else {
      message.value = { type: 'ok', text: `退款 ${refund.refundId} 已驳回` }
    }
    await load()
  } catch (err) {
    message.value = { type: 'error', text: describeError(err) }
  } finally {
    busyId.value = null
  }
}

onMounted(load)
</script>

<template>
  <AdminShell title="退款审批" subtitle="商家超时未处理时由平台介入；通过后原路退回钱包并回滚已发放积分">
    <section class="admin-card">
      <div class="card-head">
        <div class="chips">
          <button v-for="item in STATUS_FILTERS" :key="item.value" class="chip" :class="{ active: filters.status === item.value }" :data-testid="`admin-refund-filter-${item.value}`" @click="setStatusFilter(item.value)">{{ item.label }}</button>
        </div>
        <div class="filter-row">
          <input v-model="filters.orderId" class="shop-input" data-testid="admin-refund-order" placeholder="按订单 ID 过滤" inputmode="numeric" />
          <button class="ghost" :disabled="loading" @click="load">刷新</button>
        </div>
      </div>
      <p v-if="message.text" :class="message.type === 'ok' ? 'ok' : 'error-box'" data-testid="admin-refund-message">{{ message.text }}</p>
      <p v-if="loading" class="muted">加载中…</p>
      <p v-else-if="error" class="error-box" data-testid="admin-refund-error">{{ error }}</p>
      <p v-else-if="!rows.length" class="muted" data-testid="admin-refund-empty">没有符合条件的退款申请</p>
      <ul v-else class="refund-list">
        <li v-for="refund in rows" :key="refund.refundId" class="refund-row" :data-testid="`admin-refund-${refund.refundId}`">
          <div class="row-head">
            <strong>#{{ refund.refundId }} · 订单 {{ refund.orderId }}</strong>
            <span class="status" :class="`status-${refund.status}`">{{ STATUS_TEXT[refund.status] || refund.status }}</span>
            <span class="amount">{{ fmtAmount(refund.amount) }}</span>
          </div>
          <p class="order-line">申请 {{ fmtTime(refund.createdAt) }}<span v-if="refund.handledAt"> · 处理 {{ fmtTime(refund.handledAt) }}</span></p>
          <p class="reason">原因：{{ refund.reason }}</p>
          <div v-if="refund.evidenceUrls?.length" class="evidence">
            <a v-for="url in refund.evidenceUrls" :key="url" :href="url" target="_blank" rel="noopener noreferrer">{{ url }}</a>
          </div>
          <p v-if="refund.status === 'APPROVED'" class="muted num">
            已退回钱包 {{ fmtAmount(refund.walletRefundedAmount) }}，返还积分 {{ refund.pointsReturned || 0 }}
            <span v-if="refund.pointsRevoked"> · 撤销积分 {{ refund.pointsRevoked }}</span>
            <span v-if="Number(refund.rewardRecoveredAmount) > 0"> · 扣回优惠 {{ fmtAmount(refund.rewardRecoveredAmount) }}</span>
            <span v-if="Number(refund.recoveryCredit) > 0"> · 关联补偿 {{ fmtAmount(refund.recoveryCredit) }}</span>
          </p>
          <div v-if="refund.status === 'PENDING'" class="decide">
            <input v-model="draft[refund.refundId].note" :data-testid="`admin-refund-note-${refund.refundId}`" placeholder="备注/驳回原因（驳回必填）" maxlength="255" />
            <button class="primary" :disabled="busyId === refund.refundId" :data-testid="`admin-refund-approve-${refund.refundId}`" @click="decide(refund, true)">通过</button>
            <button class="danger" :disabled="busyId === refund.refundId" :data-testid="`admin-refund-reject-${refund.refundId}`" @click="decide(refund, false)">驳回</button>
          </div>
        </li>
      </ul>
      <div v-if="data && data.total > data.size" class="pager">
        <button class="ghost" :disabled="filters.page <= 1" @click="goPage(filters.page - 1)">上一页</button>
        <span class="muted">第 {{ filters.page }} / {{ totalPages }} 页 · 共 {{ data.total }} 条</span>
        <button class="ghost" :disabled="filters.page >= totalPages" @click="goPage(filters.page + 1)">下一页</button>
      </div>
    </section>
  </AdminShell>
</template>

<style scoped src="@/styles/admin.css"></style>

<style scoped>
.chips {
  display: flex;
  gap: 0.4rem;
  flex-wrap: wrap;
}
.chip {
  border: 1px solid #eee;
  background: #fff;
  border-radius: 999px;
  padding: 0.3rem 0.85rem;
  color: #666;
  font-size: 0.84rem;
  cursor: pointer;
}
.chip.active {
  background: var(--brand-gradient);
  border-color: transparent;
  color: #fff;
}
.filter-row {
  display: flex;
  gap: 0.5rem;
}
.shop-input {
  border: 1px solid #eee;
  border-radius: 999px;
  padding: 0.35rem 0.8rem;
  font: inherit;
  width: 9rem;
}
.refund-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 0.7rem;
}
.refund-row {
  border: 1px solid #f0f0f0;
  border-radius: 12px;
  padding: 0.7rem 0.9rem;
  display: flex;
  flex-direction: column;
  gap: 0.35rem;
}
.row-head {
  display: flex;
  align-items: center;
  gap: 0.6rem;
  flex-wrap: wrap;
  font-size: 0.9rem;
}
.status {
  border-radius: 999px;
  padding: 0.05rem 0.6rem;
  font-size: 0.78rem;
  background: #f2f2f2;
  color: #777;
}
.status-APPROVED {
  background: #eaf7ee;
  color: #2f9e44;
}
.status-PENDING {
  background: #fff7e6;
  color: #d48806;
}
.status-REJECTED,
.status-FAILED {
  background: #fdecea;
  color: #c62828;
}
.amount {
  margin-left: auto;
  font-weight: 700;
  color: #ff4d21;
}
.order-line,
.reason {
  margin: 0;
  font-size: 0.82rem;
  color: #888;
}
.evidence {
  margin: 0;
  padding-left: 1.1rem;
  font-size: 0.82rem;
}
.decide {
  display: flex;
  gap: 0.5rem;
  flex-wrap: wrap;
  margin-top: 0.2rem;
}
.decide input {
  flex: 1 1 12rem;
  border: 1px solid #eee;
  border-radius: 999px;
  padding: 0.4rem 0.8rem;
  font: inherit;
}
.pager {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 0.8rem;
  margin-top: 0.3rem;
}
@media (max-width: 520px) {
  .amount {
    margin-left: 0;
  }
}
</style>
