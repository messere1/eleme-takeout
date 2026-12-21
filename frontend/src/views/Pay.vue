<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getOrder, payOrder } from '@/api/order'
import { listCoupons, useCoupon } from '@/api/v2/coupons'
import { secondsUntil, useNow } from '@/composables/useNow'
import { formatDuration, formatMoney } from '@/utils/format'
import { readWallet, writeWallet } from '@/api/wallet'

const wallet = ref(null)
const points = ref(0)
const quote = ref(null)
const quoting = ref(false)
const walletMode = computed(() => order.value?.settlementMode === 'WALLET')
const stale = computed(() => !quote.value || Date.parse(quote.value.expiresAt) <= now.value)

const cents = (value) => Math.round(Number(value) * 100)
const funding = computed(() => {
  if (!wallet.value || stale.value || quote.value.bonusLimit == null) return null
  const limit = cents(quote.value.bonusLimit)
  const bonus = cents(wallet.value.bonusBalance) >= limit ? limit : 0
  const remainder = cents(quote.value.payableAmount) - bonus
  const principal = Math.min(remainder, cents(wallet.value.withdrawableAmount))
  const credit = Math.min(remainder - principal, cents(wallet.value.availableCredit ?? 0))
  return { bonus, principal, credit, shortfall: remainder - principal - credit }
})

async function refreshQuote() {
  quoting.value = true
  message.value = ''
  quote.value = null
  try {
    wallet.value = await readWallet()
    quote.value = await writeWallet(`/orders/${orderId}/checkout-quotes`, { pointsToUse: points.value })
  } catch (error) {
    message.value = error.message
  } finally {
    quoting.value = false
  }
}

const route = useRoute()
const router = useRouter()
const orderId = Number(route.params.id)

const order = ref(null)
const message = ref('')
const paying = ref(false)
const coupons = ref([])
const selectedCouponId = ref('')
const { now } = useNow(1000)

const hasDeadline = computed(() => Boolean(order.value?.paymentDeadline))
const remaining = computed(() => (
  hasDeadline.value ? secondsUntil(order.value.paymentDeadline, now.value) : null
))
const countdown = computed(() => (remaining.value === null ? '' : formatDuration(remaining.value)))
const expired = computed(() => hasDeadline.value && remaining.value === 0)

watch(expired, (isExpired) => {
  if (isExpired && order.value) order.value.status = 'CANCELLED'
})

const selectedCoupon = computed(() => coupons.value.find((c) => c.couponId === selectedCouponId.value) || null)
const discount = computed(() => {
  if (!selectedCoupon.value || !order.value) return 0
  return Math.min(Number(order.value.totalAmount) || 0, Number(selectedCoupon.value.amount) || 0)
})
const payable = computed(() => Math.max(0, (Number(order.value?.totalAmount) || 0) - discount.value))

async function loadCoupons() {
  try {
    const data = await listCoupons({ status: 'UNUSED', page: 1, size: 100 })
    const total = Number(order.value?.totalAmount) || 0
    coupons.value = (data?.items || []).filter((c) => total >= (Number(c.minSpend) || 0))
  } catch {
    coupons.value = []
  }
}

onMounted(async () => {
  try {
    order.value = await getOrder(orderId)
    if (walletMode.value && !expired.value) await refreshQuote()
    else if (!walletMode.value) await loadCoupons()
  } catch (error) {
    message.value = '无法加载订单：' + (error?.message || '请稍后重试')
  }
})

async function pay() {
  if (paying.value) return
  message.value = ''
  paying.value = true
  try {
    if (walletMode.value) {
      if (stale.value || funding.value?.shortfall > 0) return
      await writeWallet(`/orders/${orderId}/payments`, { quoteId: quote.value.quoteId, method: 'WALLET' })
    } else {
      if (selectedCoupon.value) await useCoupon(selectedCoupon.value.couponId, orderId)
      await payOrder(orderId)
    }
    router.push(`/orders/${orderId}`)
  } catch (error) {
    message.value = '支付接口暂不可用：' + (error?.message || '')
  } finally {
    paying.value = false
  }
}
</script>

<template>
  <section class="pay-page">
    <header class="pay-head">
      <RouterLink :to="`/orders/${orderId}`" class="pay-back">← 返回订单</RouterLink>
      <h2>收银台</h2>
      <span v-if="order && hasDeadline" class="countdown-pill" :class="{ urgent: expired }">
        {{ expired ? '已超时' : countdown }}
      </span>
    </header>

    <p v-if="message" class="pay-message">{{ message }}</p>

    <template v-if="order">
      <div class="pay-box">
        <div class="pay-order-meta">
          <p class="order-no">订单号：{{ order.orderNo }}</p>
          <span class="mode-badge">{{ walletMode ? '钱包结算' : '快捷支付' }}</span>
        </div>

        <div class="amount">
          <span>订单金额</span>
          <strong>¥{{ formatMoney(order.totalAmount) }}</strong>
        </div>

        <div v-if="walletMode" class="wallet-pay-panel">
          <div class="wallet-pay-top">
            <div class="wallet-bal-info">
              <span class="wallet-bal-label">钱包可用余额</span>
              <strong class="num">¥{{ wallet?.availableAmount ?? '—' }}</strong>
            </div>
            <RouterLink to="/wallet" class="recharge-link">去充值 ›</RouterLink>
          </div>

          <p class="wallet-rule-note">赠金足够时抵扣积分优惠后应付金额的 45%，不足时本单不用赠金。差额优先使用本金。</p>

          <div v-if="funding" class="funding-box">
            <p class="funding-line">
              预计使用赠金 ¥{{ formatMoney(funding.bonus / 100) }} · 本金 ¥{{ formatMoney(funding.principal / 100) }}
            </p>
            <p v-if="funding.credit" class="funding-credit">
              将自动使用 VIP 授信 ¥{{ formatMoney(funding.credit / 100) }}
            </p>
            <p v-if="funding.shortfall" role="alert" class="funding-shortfall">
              还差 ¥{{ formatMoney(funding.shortfall / 100) }}，请充值后重新计算。
            </p>
          </div>

          <div class="points-bar">
            <label class="points-field">
              <span>使用积分</span>
              <input
                type="number"
                min="0"
                v-model.number="points"
                :disabled="quoting || paying"
                @input="quote = null"
              />
            </label>
            <button type="button" class="quote-btn" :disabled="quoting || paying" @click="refreshQuote">
              {{ quoting ? '计算中…' : '重新计算应付金额' }}
            </button>
          </div>

          <p v-if="quote && !stale" class="quote-ok">
            已抵扣 ¥{{ quote.pointsDiscount }} · 报价有效至 {{ new Date(quote.expiresAt).toLocaleTimeString() }}
          </p>
          <p v-else class="quote-pending">{{ quoting ? '正在计算…' : '请重新计算后支付' }}</p>
        </div>

        <div v-if="coupons.length" class="coupon-block" data-testid="pay-coupons">
          <p class="coupon-title">选择红包</p>
          <label
            v-for="coupon in coupons"
            :key="coupon.couponId"
            class="coupon-row"
            :data-testid="`pay-coupon-${coupon.couponId}`"
          >
            <input v-model="selectedCouponId" type="radio" name="coupon" :value="coupon.couponId" />
            <span class="coupon-face num">¥{{ Number(coupon.amount).toFixed(0) }}</span>
            <span class="coupon-desc">
              {{ coupon.title }}
              <em v-if="Number(coupon.minSpend) > 0">满 {{ Number(coupon.minSpend).toFixed(0) }} 可用</em>
            </span>
          </label>
          <label class="coupon-row none">
            <input v-model="selectedCouponId" type="radio" name="coupon" value="" />
            <span class="coupon-desc">不使用红包</span>
          </label>
        </div>

        <div v-if="discount > 0" class="discount-line" data-testid="pay-discount">
          <span>红包抵扣</span><span class="num">-¥{{ formatMoney(discount) }}</span>
        </div>

        <div class="amount payable">
          <span>实付金额</span>
          <strong data-testid="pay-amount">¥{{ formatMoney(walletMode ? (quote?.payableAmount ?? order.totalAmount) : payable) }}</strong>
        </div>

        <p class="tip">
          <template v-if="hasDeadline">请在 {{ countdown }} 内完成支付，超时订单将自动取消并回补库存</template>
          <template v-else>请在 15 分钟内完成支付，超时订单将自动取消并回补库存</template>
        </p>
      </div>

      <button
        class="pay-btn"
        :disabled="paying || (walletMode && (stale || funding?.shortfall > 0)) || expired || order.status === 'CANCELLED'"
        data-testid="pay-submit"
        @click="pay"
      >
        {{ paying ? '支付中…' : '立即支付' }}
      </button>
    </template>
  </section>
</template>

<style scoped>
.pay-page {
  max-width: 34rem;
  margin: 1.25rem auto;
  background: #ffffff;
  border: 1px solid var(--border-soft);
  border-radius: 18px;
  padding: 1.5rem 1.6rem 1.65rem;
  box-shadow: var(--shadow-card);
}
.pay-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  margin-bottom: 1.1rem;
  padding-bottom: 0.85rem;
  border-bottom: 1px solid var(--border-line);
}
.pay-head h2 {
  margin: 0;
  font-size: 1.2rem;
  font-weight: 700;
}
.pay-back {
  color: var(--text-secondary);
  text-decoration: none;
  font-size: 0.86rem;
  font-weight: 500;
}
.pay-back:hover {
  color: var(--brand-primary);
}
.countdown-pill {
  padding: 0.2rem 0.65rem;
  border-radius: 999px;
  background: #fff3eb;
  color: #d94600;
  font-family: var(--font-num);
  font-size: 0.82rem;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}
.countdown-pill.urgent {
  background: #fff2f0;
  color: #cf1322;
}
.pay-message {
  color: #cf341c;
  background: #fff3f0;
  border: 1px solid #ffd5cc;
  border-radius: 10px;
  padding: 0.6rem 0.85rem;
  font-size: 0.86rem;
  margin: 0 0 0.9rem;
}
.pay-box {
  display: flex;
  flex-direction: column;
  gap: 0.9rem;
}
.pay-order-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.5rem;
}
.order-no {
  color: var(--text-muted);
  font-family: var(--font-num);
  font-variant-numeric: tabular-nums;
  margin: 0;
  font-size: 0.84rem;
}
.mode-badge {
  font-size: 0.75rem;
  font-weight: 600;
  padding: 0.16rem 0.58rem;
  border-radius: 999px;
  background: #f4f6f9;
  color: var(--text-secondary);
}
.amount {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
}
.amount strong {
  color: #ff3b00;
  font-family: var(--font-num);
  font-variant-numeric: tabular-nums;
  font-size: 1.65rem;
  font-weight: 700;
}
.payable {
  padding-top: 0.65rem;
  border-top: 1px dashed var(--border-line);
}
.payable strong {
  font-size: 2.05rem;
}
.wallet-pay-panel {
  background: #fffaf6;
  border: 1px solid #ffe4d1;
  border-radius: 14px;
  padding: 1rem 1.05rem;
  display: flex;
  flex-direction: column;
  gap: 0.65rem;
}
.wallet-pay-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.6rem;
}
.wallet-bal-info {
  display: flex;
  align-items: baseline;
  gap: 0.5rem;
}
.wallet-bal-label {
  font-size: 0.84rem;
  color: var(--text-secondary);
}
.wallet-bal-info strong {
  font-size: 1.15rem;
  color: var(--text-primary);
}
.recharge-link {
  font-size: 0.82rem;
  font-weight: 600;
  color: var(--brand-primary);
  text-decoration: none;
  padding: 0.24rem 0.65rem;
  border-radius: 999px;
  background: #fff0e5;
}
.wallet-rule-note {
  margin: 0;
  font-size: 0.78rem;
  color: var(--text-muted);
  line-height: 1.5;
}
.funding-box {
  background: #ffffff;
  border: 1px solid #f2e5dc;
  border-radius: 10px;
  padding: 0.65rem 0.8rem;
  display: flex;
  flex-direction: column;
  gap: 0.3rem;
}
.funding-box p {
  margin: 0;
  font-size: 0.85rem;
}
.funding-line {
  color: var(--text-primary);
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}
.funding-credit {
  color: #b56600;
}
.funding-shortfall {
  color: #cf1322;
  font-weight: 600;
}
.points-bar {
  display: flex;
  align-items: center;
  gap: 0.55rem;
  flex-wrap: wrap;
}
.points-field {
  flex: 1 1 9rem;
  display: flex;
  align-items: center;
  gap: 0.5rem;
  font-size: 0.85rem;
  color: var(--text-secondary);
}
.points-field input {
  width: 6.5rem;
  flex: 1;
  border: 1px solid #e2d8d0;
  border-radius: 10px;
  padding: 0.45rem 0.65rem;
  font-family: var(--font-num);
  font-weight: 600;
  background: #ffffff;
}
.quote-btn {
  border: 1px solid #ffc9a8;
  background: #ffffff;
  color: var(--brand-primary-deep);
  border-radius: 10px;
  padding: 0.48rem 0.85rem;
  font-size: 0.82rem;
  font-weight: 600;
  cursor: pointer;
}
.quote-btn:hover:not(:disabled) {
  background: #fff3eb;
}
.quote-btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
.quote-ok {
  margin: 0;
  font-size: 0.8rem;
  color: #1f7a3e;
  font-weight: 500;
}
.quote-pending {
  margin: 0;
  font-size: 0.8rem;
  color: #b56600;
}
.coupon-block {
  border-top: 1px dashed #f0e2d6;
  border-bottom: 1px dashed #f0e2d6;
  padding: 0.65rem 0;
  display: flex;
  flex-direction: column;
  gap: 0.48rem;
}
.coupon-title {
  margin: 0;
  font-size: 0.84rem;
  font-weight: 600;
  color: var(--text-secondary);
}
.coupon-row {
  display: flex;
  align-items: center;
  gap: 0.6rem;
  cursor: pointer;
  font-size: 0.9rem;
  padding: 0.35rem 0.5rem;
  border-radius: 9px;
}
.coupon-row:hover {
  background: #fff9f5;
}
.coupon-face {
  color: #ff5000;
  font-weight: 700;
  min-width: 2.5rem;
}
.coupon-desc em {
  font-style: normal;
  color: #b26a3c;
  font-size: 0.76rem;
  margin-left: 0.35rem;
}
.discount-line {
  display: flex;
  justify-content: space-between;
  color: #ff5000;
  font-size: 0.9rem;
  font-weight: 600;
}
.tip {
  margin: 0;
  padding: 0.55rem 0.75rem;
  border-radius: 10px;
  background: var(--surface-subtle);
  color: var(--text-secondary);
  font-size: 0.82rem;
}
.pay-btn {
  width: 100%;
  border: none;
  background: var(--brand-gradient);
  color: #fff;
  font-weight: 700;
  font-size: 1.02rem;
  border-radius: 999px;
  padding: 0.82rem 0;
  cursor: pointer;
  margin-top: 1.05rem;
  box-shadow: 0 6px 16px rgba(255, 85, 0, 0.25);
  transition: opacity 0.15s ease;
}
.pay-btn:hover:not(:disabled) {
  opacity: 0.94;
}
.pay-btn:disabled {
  background: #d9dde4;
  color: #8c95a3;
  box-shadow: none;
  cursor: not-allowed;
}
</style>
