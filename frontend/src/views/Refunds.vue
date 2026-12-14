<script setup>
// 退款管理（顾客侧，SRS V2.0 FR-S / §7.5）：
// 列表展示处理中/通过/驳回/失败原因，并可对已支付订单发起退款（金额 + 原因 + 最多 3 张凭证）。
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { describeError, fieldErrorsOf } from '@/api/v2/client'
import { applyRefund, listRefunds } from '@/api/v2/refunds'
import { REFUND_STATUS_TEXT, parseEvidenceUrls, refundStatusText, validateRefundInput } from '@/domain/refund'
import { usePagedList } from '@/composables/usePagedList'
import { formatDateTime, formatMoney } from '@/utils/format'

const PAGE_SIZE = 10
const router = useRouter()

// 从个人中心进来的页面保留“返回我的”；直接打开链接时退回个人中心。
function goBack() {
  router.push('/profile')
}

const status = ref('')
const {
  items,
  page,
  totalPages,
  total,
  loading,
  error: loadError,
  load,
} = usePagedList(
  ({ page: nextPage, size, filter }) => listRefunds({ status: filter || undefined, page: nextPage, size }),
  { pageSize: PAGE_SIZE, errorText: describeError, getFilter: () => status.value },
)

const open = ref(true)
const orderId = ref('')
const amount = ref('')
const reason = ref('')
const evidence = ref('')
const submitting = ref(false)
const formError = ref('')
const fieldErrors = ref({})
const message = ref('')

const STATUS_OPTIONS = [['', '全部状态'], ...Object.entries(REFUND_STATUS_TEXT)]

const evidenceUrls = computed(() => parseEvidenceUrls(evidence.value))

const blockedReason = computed(() => validateRefundInput(
  { orderId: orderId.value, amount: amount.value, reason: reason.value, evidenceUrls: evidenceUrls.value },
  { requireOrderId: true, evidenceLabel: '凭证' },
))
const canSubmit = computed(() => !blockedReason.value && !submitting.value)
const showBlocked = computed(
  () => !!blockedReason.value && (!!String(orderId.value).trim() || !!amount.value.trim() || !!reason.value.trim()),
)

async function submit() {
  if (!canSubmit.value) {
    formError.value = blockedReason.value
    return
  }
  submitting.value = true
  formError.value = ''
  fieldErrors.value = {}
  message.value = ''
  try {
    const data = await applyRefund(Number(String(orderId.value).trim()), {
      amount: amount.value.trim(),
      reason: reason.value.trim(),
      evidenceUrls: evidenceUrls.value,
    })
    message.value = `退款申请已提交（#${data.refundId}），状态：${refundStatusText(data.status)}`
    amount.value = ''
    reason.value = ''
    evidence.value = ''
    await load(1)
  } catch (error) {
    formError.value = describeError(error)
    fieldErrors.value = fieldErrorsOf(error)
  } finally {
    submitting.value = false
  }
}

onMounted(() => load(1))
</script>

<template>
  <section class="refunds-page">
    <button class="page-back" data-testid="refunds-back" @click="goBack">← 返回我的</button>
    <header class="head">
      <div>
        <h2>退款管理</h2>
        <p class="muted">退款通过后金额退回钱包，首次退款额外退回积分。</p>
      </div>
      <button class="ghost" data-testid="refund-toggle" @click="open = !open">{{ open ? '收起发起表单' : '发起退款' }}</button>
    </header>

    <form v-if="open" class="card" data-testid="refund-form" @submit.prevent="submit">
      <h3>发起退款</h3>
      <label class="field">
        <span>订单 ID</span>
        <input v-model="orderId" data-testid="refund-order-id" inputmode="numeric" placeholder="如 12" />
        <small v-if="fieldErrors.orderId" class="field-error">{{ fieldErrors.orderId }}</small>
      </label>
      <label class="field">
        <span>退款金额（元）</span>
        <input v-model="amount" data-testid="refund-amount" inputmode="decimal" placeholder="如 12.50" />
        <small v-if="fieldErrors.amount" class="field-error">{{ fieldErrors.amount }}</small>
      </label>
      <label class="field">
        <span>退款原因</span>
        <input v-model="reason" data-testid="refund-reason" maxlength="255" placeholder="如 菜品洒漏" />
        <small v-if="fieldErrors.reason" class="field-error">{{ fieldErrors.reason }}</small>
      </label>
      <label class="field">
        <span>凭证图片 URL（每行一个，最多 3 个，可留空）</span>
        <textarea v-model="evidence" data-testid="refund-evidence" rows="2" placeholder="https://..."></textarea>
        <small v-if="fieldErrors.evidenceUrls" class="field-error">{{ fieldErrors.evidenceUrls }}</small>
      </label>
      <p v-if="showBlocked" class="form-error" data-testid="refund-hint">{{ blockedReason }}</p>
      <p v-if="formError" class="form-error" data-testid="refund-form-error">{{ formError }}</p>
      <p v-if="message" class="ok" data-testid="refund-message">{{ message }}</p>
      <div class="row-actions">
        <button type="submit" class="primary" :disabled="!canSubmit" data-testid="refund-submit">
          {{ submitting ? '提交中…' : '提交退款申请' }}
        </button>
      </div>
    </form>

    <section class="card">
      <div class="card-head">
        <h3>我的退款</h3>
        <select v-model="status" data-testid="refund-status-filter" @change="load(1)">
          <option v-for="[key, label] in STATUS_OPTIONS" :key="key || 'all'" :value="key">{{ label }}</option>
        </select>
      </div>

      <p v-if="loading" class="muted">加载中…</p>
      <p v-else-if="loadError" class="error-box" data-testid="refund-load-error">{{ loadError }}</p>
      <p v-else-if="!items.length" class="muted" data-testid="refund-empty">暂无退款记录</p>

      <ul v-else class="refund-list">
        <li v-for="refund in items" :key="refund.refundId" :data-testid="`refund-${refund.refundId}`" class="refund-row">
          <div class="refund-main">
            <span class="refund-order">订单 #{{ refund.orderId }}</span>
            <span class="refund-amount">¥{{ formatMoney(refund.amount) }}</span>
          </div>
          <div class="refund-meta">
            <span class="badge" :class="String(refund.status).toLowerCase()">{{ refundStatusText(refund.status) }}</span>
            <span>{{ formatDateTime(refund.createdAt, '—') }}</span>
          </div>
          <p class="refund-reason">{{ refund.reason }}</p>
          <p class="refund-settle">
            钱包退回 ¥{{ formatMoney(refund.walletRefundedAmount) }}
            · 退回积分 {{ refund.pointsReturned || 0 }}
            <span v-if="refund.handledAt">· 处理于 {{ formatDateTime(refund.handledAt, '—') }}</span>
          </p>
        </li>
      </ul>

      <div v-if="totalPages > 1" class="pager">
        <button :disabled="page <= 1 || loading" data-testid="refund-prev" @click="load(page - 1)">上一页</button>
        <span>第 {{ page }} / {{ totalPages }} 页（{{ total }} 条）</span>
        <button :disabled="page >= totalPages || loading" data-testid="refund-next" @click="load(page + 1)">下一页</button>
      </div>
    </section>
  </section>
</template>

<style scoped>
.refunds-page {
  max-width: 46rem;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 1rem;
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
.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.6rem;
  flex-wrap: wrap;
}
.card-head select {
  border: 1px solid #eee;
  border-radius: 10px;
  padding: 0.45rem 0.7rem;
  font: inherit;
  background: #fff;
}
.field {
  display: flex;
  flex-direction: column;
  gap: 0.3rem;
  font-size: 0.85rem;
  color: #666;
}
.field input,
.field textarea {
  border: 1px solid #eee;
  border-radius: 10px;
  padding: 0.55rem 0.7rem;
  font: inherit;
  resize: vertical;
}
.field-error {
  color: #d4380d;
}
.row-actions {
  display: flex;
  justify-content: flex-end;
}
.primary {
  border: none;
  border-radius: 999px;
  padding: 0.55rem 1.4rem;
  background: var(--brand-gradient);
  color: #fff;
  font-weight: 700;
  cursor: pointer;
}
.primary:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
.ghost {
  border: 1px solid #eee;
  background: #fff;
  border-radius: 999px;
  padding: 0.4rem 1rem;
  cursor: pointer;
  color: #666;
}
.refund-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
}
.refund-row {
  padding: 0.8rem 0;
  border-bottom: 1px dashed #f0f0f0;
  display: flex;
  flex-direction: column;
  gap: 0.3rem;
}
.refund-row:last-child {
  border-bottom: none;
}
.refund-main,
.refund-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.8rem;
}
.refund-main {
  font-weight: 600;
}
.refund-amount {
  color: #ff5000;
}
.refund-meta {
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
.badge.rejected,
.badge.failed {
  background: #fdecea;
  color: #c62828;
}
.badge.pending {
  background: #fff6e5;
  color: #b26a00;
}
.refund-reason {
  margin: 0;
  font-size: 0.88rem;
  color: #444;
  word-break: break-all;
}
.refund-settle {
  margin: 0;
  color: #888;
  font-size: 0.8rem;
}
.form-error {
  margin: 0;
  color: #d4380d;
  font-size: 0.84rem;
}
.ok {
  margin: 0;
  color: #2f9e44;
  font-size: 0.86rem;
}
.muted {
  margin: 0;
  color: #999;
  font-size: 0.84rem;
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
.error-box {
  margin: 0;
  background: #fff7f5;
  border: 1px solid #ffd9cc;
  border-radius: 10px;
  padding: 0.6rem 0.9rem;
  color: #b3261e;
  font-size: 0.86rem;
}

.page-back {
  align-self: flex-start;
  border: none;
  background: transparent;
  color: #888;
  font-size: 0.85rem;
  cursor: pointer;
  padding: 0.1rem 0;
}
.page-back:hover {
  color: #ff5a1f;
}
</style>
