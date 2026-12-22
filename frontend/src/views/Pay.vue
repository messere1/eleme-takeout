<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getOrder, payOrder } from '@/api/order'
import { getMyPoints } from '@/api/v2/points'
import { listCoupons, useCoupon } from '@/api/v2/coupons'
import { secondsUntil, useNow } from '@/composables/useNow'
import { formatDuration, formatMoney } from '@/utils/format'
import { readWallet, writeWallet } from '@/api/wallet'

const wallet = ref(null)
const points = ref(0)
const pointsAccount = ref(null)
const quote = ref(null)
const quoting = ref(false)
const walletMode = computed(() => order.value?.settlementMode === 'WALLET')
const stale = computed(() => !quote.value || Date.parse(quote.value.expiresAt) <= now.value)

const availablePoints = computed(() => Number(pointsAccount.value?.availablePoints || 0))
// 积分抵现只对钱包结算订单开放；输入需为非负整数且不超过可用积分。
const pointsBlockedReason = computed(() => {
  const value = Number(points.value)
  if (!Number.isFinite(value) || !Number.isInteger(value) || value < 0) return '使用积分需为非负整数'
  if (pointsAccount.value && value > availablePoints.value) return `可用积分仅 ${availablePoints.value} 分`
  return ''
})
const canQuotePoints = computed(() => !quoting.value && !paying.value && !pointsBlockedReason.value)
// 已生效报价里的积分抵扣金额（报价过期后不再展示）。
const pointsDiscount = computed(() => {
  if (!walletMode.value || stale.value || !quote.value) return 0
  return Number(quote.value.pointsDiscount) || 0
})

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
  if (!canQuotePoints.value) {
    message.value = pointsBlockedReason.value
    return
  }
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

async function loadPoints() {
  try {
    pointsAccount.value = await getMyPoints()
  } catch {
    pointsAccount.value = null
  }
}

function useAllPoints() {
  if (!availablePoints.value) return
  points.value = availablePoints.value
  quote.value = null
  refreshQuote()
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
    if (walletMode.value && !expired.value) await Promise.all([refreshQuote(), loadPoints()])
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
    <header class="pay-hero">
      <RouterLink :to="`/orders/${orderId}`" class="pay-back">← 返回订单</RouterLink>
      <div class="hero-main">
        <h2>收银台</h2>
        <p class="hero-sub">确认订单金额，完成支付后商家开始备餐</p>
      </div>
      <span v-if="order && hasDeadline" class="countdown-pill" :class="{ urgent: expired }">
        {{ expired ? '已超时' : countdown }}
      </span>
    </header>

    <div class="pay-body">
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

          <div class="points-panel" data-testid="pay-points">
            <div class="points-head">
              <strong>积分抵现<em class="points-tag">可直接抵现金</em></strong>
              <span class="points-balance" data-testid="pay-points-balance">
                <template v-if="pointsAccount">可用 {{ availablePoints }} 积分</template>
                <template v-else>积分余额暂不可用</template>
              </span>
            </div>
            <div class="points-bar">
              <label class="points-field">
                <span>使用积分</span>
                <input
                  type="number"
                  min="0"
                  :max="availablePoints || undefined"
                  v-model.number="points"
                  :disabled="quoting || paying"
                  data-testid="pay-points-input"
                  @input="quote = null"
                />
              </label>
              <button type="button" class="quote-btn" data-testid="pay-quote-btn" :disabled="!canQuotePoints" @click="refreshQuote">
                {{ quoting ? '计算中…' : '重新计算应付金额' }}
              </button>
              <button type="button" class="all-points-btn" data-testid="pay-use-all-points" :disabled="!availablePoints || quoting || paying" @click="useAllPoints">
                全部使用
              </button>
            </div>
            <p v-if="pointsBlockedReason" class="points-hint error" data-testid="pay-points-hint">{{ pointsBlockedReason }}</p>
            <p v-else class="points-hint" data-testid="pay-points-hint">
              <template v-if="pointsAccount && availablePoints === 0">暂无可用积分：完成订单或发表评价可获得积分。</template>
              <template v-else>100 积分约抵 ¥1，实际抵扣与上限以报价为准；积分在支付时直接抵扣现金。</template>
            </p>
            <p v-if="quote && !stale" class="quote-ok" data-testid="pay-quote-ok">
              已抵扣 ¥{{ quote.pointsDiscount }} · 报价有效至 {{ new Date(quote.expiresAt).toLocaleTimeString() }}
            </p>
            <p v-else class="quote-pending">{{ quoting ? '正在计算…' : '请重新计算后支付' }}</p>
          </div>
        </div>

        <p v-if="!walletMode" class="legacy-points-note" data-testid="pay-legacy-note">
          该订单为旧版（LEGACY）结算，不支持积分抵现；钱包结算订单可在支付时使用积分抵扣现金。
        </p>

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

        <div v-if="pointsDiscount > 0" class="discount-line" data-testid="pay-points-discount">
          <span>积分抵扣</span><span class="num">-¥{{ formatMoney(pointsDiscount) }}</span>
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
      <p class="pay-foot-note">支付即表示确认订单信息无误 · 可在订单页查看配送进度</p>
    </template>
    </div>
  </section>
</template>

<style scoped>
.pay-page {
  max-width: 36rem;
  margin: 1.25rem auto;
  display: flex;
  flex-direction: column;
  border-radius: 20px;
  overflow: hidden;
  box-shadow: 0 14px 40px rgba(255, 85, 0, 0.12), 0 2px 8px rgba(15, 23, 42, 0.06);
}
.pay-hero {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.85rem;
  flex-wrap: wrap;
  padding: 1.15rem 1.4rem 1.05rem;
  background: var(--brand-gradient);
  color: #ffffff;
}
.pay-hero::after {
  content: "";
  position: absolute;
  right: -2.5rem;
  top: -3.5rem;
  width: 10rem;
  height: 10rem;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.12);
  pointer-events: none;
}
.hero-main {
  flex: 1;
  min-width: 8rem;
  position: relative;
  z-index: 1;
}
.pay-hero h2 {
  margin: 0;
  font-size: 1.3rem;
  font-weight: 700;
  color: #ffffff;
  letter-spacing: 0.02em;
}
.hero-sub {
  margin: 0.2rem 0 0;
  font-size: 0.78rem;
  color: rgba(255, 255, 255, 0.86);
}
.pay-back {
  position: relative;
  z-index: 1;
  color: #ffffff;
  text-decoration: none;
  font-size: 0.84rem;
  font-weight: 500;
  padding: 0.28rem 0.7rem;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.16);
  white-space: nowrap;
}
.pay-back:hover {
  background: rgba(255, 255, 255, 0.28);
}
.countdown-pill {
  position: relative;
  z-index: 1;
  padding: 0.24rem 0.7rem;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.94);
  color: #d94600;
  font-family: var(--font-num);
  font-size: 0.84rem;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}
.countdown-pill.urgent {
  background: #fff2f0;
  color: #cf1322;
}
.pay-body {
  background: #ffffff;
  padding: 1.2rem 1.5rem 1.45rem;
  display: flex;
  flex-direction: column;
}
.pay-foot-note {
  margin: 0.75rem 0 0;
  text-align: center;
  font-size: 0.74rem;
  color: var(--text-muted);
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
  padding: 0.55rem 0.75rem;
  border-radius: 12px;
  background: var(--surface-subtle);
  border: 1px solid var(--border-line);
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
  background: #fffdfb;
  border: 1px solid #ffe8d9;
  border-radius: 16px;
  padding: 1rem 1.05rem;
  display: flex;
  flex-direction: column;
  gap: 0.65rem;
  box-shadow: 0 6px 18px rgba(255, 120, 40, 0.06);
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
.points-panel {
  display: flex;
  flex-direction: column;
  gap: 0.45rem;
  padding: 0.8rem 0.9rem;
  border-radius: 14px;
  background: linear-gradient(180deg, #fffaf5 0%, #fff6ee 100%);
  border: 1px solid #ffe3cf;
}
.points-tag {
  font-style: normal;
  margin-left: 0.45rem;
  font-size: 0.66rem;
  font-weight: 600;
  color: #d9480f;
  background: #ffe9d8;
  border-radius: 999px;
  padding: 0.1rem 0.45rem;
  vertical-align: middle;
}
.points-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 0.6rem;
  flex-wrap: wrap;
}
.points-head strong {
  font-size: 0.9rem;
  color: var(--text-primary);
}
.points-balance {
  font-size: 0.8rem;
  color: var(--brand-primary-deep);
  font-weight: 600;
}
.points-hint {
  margin: 0;
  font-size: 0.76rem;
  color: var(--text-muted);
}
.points-hint.error {
  color: #b3261e;
}
.all-points-btn {
  border: 1px solid #ffc9a8;
  background: #ffffff;
  color: var(--brand-primary-deep);
  border-radius: 10px;
  padding: 0.48rem 0.85rem;
  font-size: 0.82rem;
  font-weight: 600;
  cursor: pointer;
  white-space: nowrap;
}
.all-points-btn:hover:not(:disabled) {
  background: #fff3eb;
}
.all-points-btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
.legacy-points-note {
  margin: 0;
  font-size: 0.8rem;
  color: #8a5a00;
  background: #fff9ec;
  border: 1px solid #ffe7b3;
  border-radius: 10px;
  padding: 0.5rem 0.7rem;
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
  font-size: 1.04rem;
  letter-spacing: 0.02em;
  border-radius: 999px;
  padding: 0.86rem 0;
  cursor: pointer;
  margin-top: 1rem;
  box-shadow: 0 8px 20px rgba(255, 85, 0, 0.28);
  transition: opacity 0.15s ease, transform 0.15s ease, box-shadow 0.15s ease;
}
.pay-btn:hover:not(:disabled) {
  opacity: 0.96;
  transform: translateY(-1px);
  box-shadow: 0 10px 24px rgba(255, 85, 0, 0.34);
}
.pay-btn:active:not(:disabled) {
  transform: translateY(0);
}
.pay-btn:disabled {
  background: #d9dde4;
  color: #8c95a3;
  box-shadow: none;
  cursor: not-allowed;
}
</style>
