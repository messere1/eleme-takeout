<script setup>
// 订单结算（SRS V2.0 FR-S / §7.5）：报价 -> 钱包支付 -> 确认收货。
// 报价有效期以服务器 expiresAt 为准，过期必须重新报价，支付按钮禁止重复点击。
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getOrder } from '@/api/order'
import { describeError } from '@/api/v2/client'
import { getMyPoints } from '@/api/v2/points'
import { confirmReceipt, createQuote, payWithWallet } from '@/api/v2/settlement'
import { getMyWallet } from '@/api/v2/wallet'

const route = useRoute()
const router = useRouter()
const orderId = Number(route.params.id)

const order = ref(null)
const loadError = ref('')
const wallet = ref(null)
const points = ref(null)

const pointsToUse = ref('')
const quoting = ref(false)
const quote = ref(null)
const quoteError = ref('')
const now = ref(Date.now())

const paying = ref(false)
const payError = ref('')
const payment = ref(null)

const confirming = ref(false)
const confirmError = ref('')
const confirmed = ref(null)
let timer

const settlementMode = computed(() => order.value?.settlementMode || 'LEGACY')
const walletPayable = computed(() => settlementMode.value === 'WALLET')

const quoteRemaining = computed(() => {
  if (!quote.value?.expiresAt) return null
  return Math.max(0, Math.floor((new Date(quote.value.expiresAt).getTime() - now.value) / 1000))
})
const quoteValid = computed(() => quote.value && quoteRemaining.value !== null && quoteRemaining.value > 0)

const countdown = computed(() => {
  if (quoteRemaining.value === null) return ''
  const m = String(Math.floor(quoteRemaining.value / 60)).padStart(2, '0')
  const s = String(quoteRemaining.value % 60).padStart(2, '0')
  return `${m}:${s}`
})

const availablePoints = computed(() => Number(points.value?.availablePoints || 0))
const availableAmount = computed(() => (wallet.value ? Number(wallet.value.availableAmount) : null))

const pointsHint = computed(() => {
  if (!points.value) return ''
  return `可用积分 ${availablePoints.value}`
})

const pointsBlockedReason = computed(() => {
  const raw = String(pointsToUse.value).trim()
  if (!raw) return ''
  if (!/^\d+$/.test(raw)) return '积分必须是非负整数'
  if (Number(raw) > availablePoints.value) return `积分不能超过可用积分 ${availablePoints.value}`
  return ''
})

const canQuote = computed(() => !quoting.value && !pointsBlockedReason.value)

function fmt(value) {
  return (Number(value) || 0).toFixed(2)
}

function fmtTime(value) {
  return value ? String(value).replace('T', ' ').slice(0, 16) : '—'
}

onMounted(async () => {
  timer = setInterval(() => {
    now.value = Date.now()
  }, 1000)
  try {
    order.value = await getOrder(orderId)
  } catch (error) {
    loadError.value = describeError(error)
  }
  // 钱包/积分拿不到不应阻塞订单展示，仅隐藏「余额不足」等辅助信息。
  wallet.value = await getMyWallet().catch(() => null)
  points.value = await getMyPoints().catch(() => null)
})

onBeforeUnmount(() => clearInterval(timer))

async function fetchQuote() {
  if (!canQuote.value || !walletPayable.value) return
  quoteError.value = ''
  payment.value = null
  payError.value = ''
  quoting.value = true
  try {
    quote.value = await createQuote(orderId, { pointsToUse: Number(String(pointsToUse.value).trim() || 0) })
  } catch (error) {
    quote.value = null
    quoteError.value = describeError(error)
  } finally {
    quoting.value = false
  }
}

async function pay() {
  if (paying.value || !quoteValid.value || payment.value) return
  paying.value = true
  payError.value = ''
  try {
    payment.value = await payWithWallet(orderId, { quoteId: quote.value.quoteId })
    // 支付响应只保证金额与时间；订单状态以服务端再查为准，避免覆盖成 undefined。
    try {
      order.value = await getOrder(orderId)
    } catch {
      /* 忽略：支付结果已拿到，订单号展示仍可用 */
    }
  } catch (error) {
    payError.value = describeError(error)
    // 报价失效时清掉，避免用户继续点击已失效的应付金额。
    if (error?.code === 'QUOTE_EXPIRED') {
      quote.value = null
      quoteError.value = '报价已过期，请重新报价'
    }
  } finally {
    paying.value = false
  }
}

async function confirm() {
  if (confirming.value) return
  confirming.value = true
  confirmError.value = ''
  try {
    confirmed.value = await confirmReceipt(orderId)
    order.value = { ...order.value, status: confirmed.value.status }
  } catch (error) {
    confirmError.value = describeError(error)
  } finally {
    confirming.value = false
  }
}
</script>

<template>
  <section class="checkout-page">
    <button class="back-btn" data-testid="checkout-back" @click="router.push(order ? `/orders/${order.id}` : '/orders')">← 返回订单</button>

    <p v-if="loadError" class="error-box" data-testid="checkout-load-error">{{ loadError }}</p>

    <template v-if="order">
      <header class="head">
        <div>
          <h2>{{ order.orderNo }}</h2>
          <p class="muted">{{ fmtTime(order.createdAt) }} · 状态 {{ order.status }} · {{ order.paymentStatus }}</p>
        </div>
        <span class="mode-pill" :class="{ legacy: !walletPayable }">
          {{ walletPayable ? '钱包结算' : '旧版结算' }}
        </span>
      </header>

      <div v-if="!walletPayable" class="notice" data-testid="checkout-legacy-tip">
        <p>该订单使用旧版结算方式，请前往收银台完成支付。</p>
        <RouterLink :to="`/orders/${order.id}/pay`" class="link-btn">去收银台 →</RouterLink>
      </div>

      <template v-else>
        <section v-if="payment" class="success" data-testid="checkout-success">
          <h3>支付成功</h3>
          <dl>
            <dt>订单金额</dt><dd>¥{{ fmt(payment.orderAmount) }}</dd>
            <dt>使用积分</dt><dd>{{ payment.pointsUsed }}</dd>
            <dt>积分抵扣</dt><dd>¥{{ fmt(payment.pointsDiscount) }}</dd>
            <dt>实付金额</dt><dd data-testid="paid-amount">¥{{ fmt(payment.paidAmount) }}</dd>
            <dt>支付时间</dt><dd>{{ fmtTime(payment.paidAt) }}</dd>
          </dl>
          <div class="row-actions">
            <RouterLink :to="`/orders/${order.id}`" class="link-btn">查看订单 →</RouterLink>
            <button v-if="order.status === 'DELIVERED'" data-testid="checkout-confirm" :disabled="confirming" @click="confirm">
              {{ confirming ? '确认中…' : '确认收货' }}
            </button>
          </div>
        </section>

        <template v-else>
          <section class="summary">
            <h3>订单金额</h3>
            <p class="order-amount" data-testid="checkout-order-amount">¥{{ fmt(order.totalAmount) }}</p>
            <p v-if="availableAmount !== null" class="muted" data-testid="checkout-wallet-balance">
              钱包可用 ¥{{ fmt(availableAmount) }}
              <span v-if="Number(availableAmount) < Number(order.totalAmount)" class="warn">（可能不足，可用积分抵扣）</span>
            </p>
          </section>

          <section class="points-box">
            <label class="field">
              <span>使用积分（100 积分 ≈ ¥1，实际抵扣以报价为准）</span>
              <input
                v-model="pointsToUse"
                data-testid="checkout-points-input"
                inputmode="numeric"
                autocomplete="off"
                placeholder="0"
              />
            </label>
            <p class="muted">{{ pointsHint }}<span v-if="pointsBlockedReason" class="warn"> · {{ pointsBlockedReason }}</span></p>
            <button class="primary" :disabled="!canQuote" data-testid="checkout-quote" @click="fetchQuote">
              {{ quoting ? '报价中…' : quote ? '重新报价' : '获取报价' }}
            </button>
            <p v-if="quoteError" class="form-error" data-testid="checkout-quote-error">{{ quoteError }}</p>
          </section>

          <section v-if="quote" class="quote" data-testid="checkout-quote">
            <h3>报价明细</h3>
            <dl>
              <dt>订单金额</dt><dd>¥{{ fmt(quote.orderAmount) }}</dd>
              <dt>使用积分</dt><dd>{{ quote.pointsToUse }}</dd>
              <dt>积分抵扣</dt><dd>−¥{{ fmt(quote.pointsDiscount) }}</dd>
              <dt>应付金额</dt><dd class="payable" data-testid="quote-payable">¥{{ fmt(quote.payableAmount) }}</dd>
            </dl>
            <p class="expiry" :class="{ expired: !quoteValid }" data-testid="quote-expiry">
              <template v-if="quoteValid">报价 {{ countdown }} 后过期</template>
              <template v-else>报价已过期，请重新报价</template>
            </p>
            <p v-if="quoteError" class="form-error">{{ quoteError }}</p>
            <button
              class="primary pay-btn"
              data-testid="checkout-pay"
              :disabled="!quoteValid || paying"
              @click="pay"
            >{{ paying ? '支付中…' : '钱包支付' }}</button>
            <p v-if="payError" class="form-error" data-testid="checkout-pay-error">{{ payError }}</p>
          </section>

          <section v-if="confirmed" class="success" data-testid="checkout-confirmed">
            <h3>已确认收货</h3>
            <p class="muted">
              结算流水 {{ confirmed.settlementTransactionId || '—' }}
              · 积分事件 {{ confirmed.pointsEventId || '—' }}
            </p>
          </section>
        </template>
      </template>
    </template>

    <p v-else-if="!loadError" class="muted">订单加载中…</p>
  </section>
</template>

<style scoped>
.checkout-page {
  max-width: 40rem;
  margin: 0 auto;
  background: #fff;
  border-radius: var(--card-radius);
  padding: 1.4rem;
  box-shadow: 0 6px 24px rgba(0, 0, 0, 0.06);
  display: flex;
  flex-direction: column;
  gap: 0.9rem;
}
.back-btn {
  align-self: flex-start;
  border: none;
  background: transparent;
  color: #666;
  cursor: pointer;
  padding: 0;
}
.back-btn:hover {
  color: #ff6a00;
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
  font-size: 1.1rem;
  word-break: break-all;
}
.mode-pill {
  background: #fff1e8;
  color: #ff5000;
  border-radius: 999px;
  padding: 0.2rem 0.8rem;
  font-size: 0.8rem;
  white-space: nowrap;
}
.mode-pill.legacy {
  background: #f3f3f3;
  color: #888;
}
.notice {
  background: #fff7f0;
  border: 1px solid #ffe3cf;
  border-radius: 10px;
  padding: 0.8rem 1rem;
  color: #8a4b00;
  display: flex;
  flex-direction: column;
  gap: 0.5rem;
}
.notice p {
  margin: 0;
  font-size: 0.88rem;
}
.summary h3,
.quote h3,
.success h3 {
  margin: 0;
  font-size: 1rem;
}
.order-amount {
  margin: 0.3rem 0 0;
  font-size: 2rem;
  font-weight: 800;
  color: #ff2f00;
}
.points-box,
.quote,
.success {
  border: 1px solid #f0f0f0;
  border-radius: 12px;
  padding: 0.9rem 1rem;
  display: flex;
  flex-direction: column;
  gap: 0.6rem;
}
.field {
  display: flex;
  flex-direction: column;
  gap: 0.3rem;
  font-size: 0.85rem;
  color: #666;
}
.field input {
  border: 1px solid #eee;
  border-radius: 10px;
  padding: 0.55rem 0.7rem;
  font: inherit;
}
.primary {
  border: none;
  border-radius: 999px;
  padding: 0.6rem 1rem;
  background: var(--brand-gradient);
  color: #fff;
  font-weight: 700;
  cursor: pointer;
}
.primary:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
.quote dl,
.success dl {
  display: grid;
  grid-template-columns: 7rem minmax(0, 1fr);
  gap: 0.35rem 0.8rem;
  margin: 0;
  font-size: 0.88rem;
}
.quote dt,
.success dt {
  color: #999;
}
.quote dd,
.success dd {
  margin: 0;
  font-weight: 600;
  word-break: break-all;
}
.payable {
  color: #ff2f00;
  font-size: 1.15rem;
}
.expiry {
  margin: 0;
  font-size: 0.82rem;
  color: #2f9e44;
}
.expiry.expired {
  color: #d4380d;
}
.pay-btn {
  width: 100%;
  padding: 0.75rem 0;
}
.success {
  background: #f6fff8;
  border-color: #d6efdc;
}
.row-actions {
  display: flex;
  align-items: center;
  gap: 0.8rem;
  flex-wrap: wrap;
}
.row-actions button {
  border: none;
  border-radius: 999px;
  padding: 0.5rem 1.2rem;
  background: var(--brand-gradient);
  color: #fff;
  font-weight: 700;
  cursor: pointer;
}
.link-btn {
  color: #ff5000;
  font-weight: 600;
  text-decoration: none;
}
.muted {
  margin: 0;
  color: #999;
  font-size: 0.82rem;
}
.warn {
  color: #d4380d;
}
.form-error {
  margin: 0;
  color: #d4380d;
  font-size: 0.84rem;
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
@media (max-width: 520px) {
  .checkout-page {
    padding: 1rem;
  }
  .quote dl,
  .success dl {
    grid-template-columns: 5.5rem minmax(0, 1fr);
  }
}
</style>
