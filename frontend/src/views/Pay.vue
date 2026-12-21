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

const cents = value => Math.round(Number(value) * 100)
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

// 到点后把本地状态标成已取消，与倒计时展示保持一致。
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
    // 红包服务不可用时不影响正常支付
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
    <h2>收银台</h2>
    <p v-if="message" class="pay-message">{{ message }}</p>

    <template v-if="order">
      <div class="pay-box">
        <p class="order-no">订单号：{{ order.orderNo }}</p>
        <div class="amount">
          <span>订单金额</span>
          <strong>¥{{ formatMoney(order.totalAmount) }}</strong>
        </div>

        <template v-if="walletMode">
          <RouterLink to="/wallet">钱包余额 ¥{{ wallet?.availableAmount ?? "—" }} · 去充值</RouterLink>
          <p>赠金足够时抵扣积分优惠后应付金额的 45%，不足时本单不用赠金。差额优先使用本金。</p>
          <template v-if="funding">
            <p>预计使用赠金 ¥{{ formatMoney(funding.bonus / 100) }} · 本金 ¥{{ formatMoney(funding.principal / 100) }}</p>
            <p v-if="funding.credit">将自动使用 VIP 授信 ¥{{ formatMoney(funding.credit / 100) }}</p>
            <p v-if="funding.shortfall" role="alert">还差 ¥{{ formatMoney(funding.shortfall / 100) }}，请充值后重新计算。</p>
          </template>
          <label>使用积分 <input type="number" min="0" v-model.number="points" :disabled="quoting || paying" @input="quote = null"></label>
          <button :disabled="quoting || paying" @click="refreshQuote">重新计算应付金额</button>
          <p v-if="quote && !stale">已抵扣 ¥{{ quote.pointsDiscount }} · 报价有效至 {{ new Date(quote.expiresAt).toLocaleTimeString() }}</p>
          <p v-else>{{ quoting ? "正在计算…" : "请重新计算后支付" }}</p>
        </template>
        <div v-if="coupons.length" class="coupon-block" data-testid="pay-coupons">
          <p class="coupon-title">选择红包</p>
          <label
            v-for="coupon in coupons"
            :key="coupon.couponId"
            class="coupon-row"
            :data-testid="`pay-coupon-${coupon.couponId}`"
          >
            <input v-model="selectedCouponId" type="radio" name="coupon" :value="coupon.couponId" />
            <span class="coupon-face">¥{{ Number(coupon.amount).toFixed(0) }}</span>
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
          <span>红包抵扣</span><span>-¥{{ formatMoney(discount) }}</span>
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
      <button class="pay-btn" :disabled="paying || (walletMode && (stale || funding?.shortfall > 0)) || expired || order.status === 'CANCELLED'" data-testid="pay-submit" @click="pay">
        {{ paying ? '支付中…' : '立即支付' }}
      </button>
    </template>
  </section>
</template>

<style scoped>
.pay-page {
  max-width: 32rem;
  margin: 1.25rem auto;
  background: #ffffff;
  border: 1px solid var(--border-soft);
  border-radius: 16px;
  padding: 1.6rem;
  box-shadow: var(--shadow-card);
}
.pay-page h2 { margin: 0 0 1rem; font-size: 1.25rem; font-weight: 600; }
.pay-message { color: #cf341c; background: #fff3f0; border: 1px solid #ffd5cc; border-radius: 10px; padding: 0.55rem 0.8rem; font-size: 0.86rem; }
.pay-box { display: flex; flex-direction: column; gap: 0.8rem; }
.order-no { color: var(--text-muted); font-family: var(--font-num); font-variant-numeric: tabular-nums; margin: 0; font-size: 0.86rem; }
.amount { display: flex; justify-content: space-between; align-items: baseline; }
.amount strong { color: #ff3b00; font-family: var(--font-num); font-variant-numeric: tabular-nums; font-size: 1.75rem; font-weight: 700; }
.payable strong { font-size: 2rem; }
.coupon-block {
  border-top: 1px dashed #f0e2d6;
  border-bottom: 1px dashed #f0e2d6;
  padding: 0.6rem 0;
  display: flex;
  flex-direction: column;
  gap: 0.45rem;
}
.coupon-title {
  margin: 0;
  font-size: 0.85rem;
  color: #999;
}
.coupon-row {
  display: flex;
  align-items: center;
  gap: 0.6rem;
  cursor: pointer;
  font-size: 0.9rem;
}
.coupon-face {
  color: #ff5000;
  font-weight: 700;
  min-width: 2.4rem;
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
}
.tip { color: #aaa; font-size: 0.85rem; }
.pay-btn {
  width: 100%;
  border: none;
  background: var(--brand-gradient);
  color: #fff;
  font-weight: 700;
  font-size: 1.05rem;
  border-radius: 999px;
  padding: 0.8rem 0;
  cursor: pointer;
  margin-top: 1rem;
}
</style>
