<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getOrder, payOrder } from '@/api/order'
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
const now = ref(Date.now())
let timer

const hasDeadline = computed(()=>!!order.value?.paymentDeadline)

const remaining = computed(()=>{
  if(!hasDeadline.value) return null
  return Math.max(0,Math.floor((new Date(order.value.paymentDeadline).getTime()-now.value)/1000))
})
const countdown = computed(()=>{
  if(remaining.value===null) return ''
  return `${String(Math.floor(remaining.value/60)).padStart(2,'0')}:${String(remaining.value%60).padStart(2,'0')}`
})
const expired = computed(()=>hasDeadline.value && remaining.value===0)

function fmt(value) {
  return (Number(value) || 0).toFixed(2)
}

onMounted(async () => {
  try {
    order.value = await getOrder(orderId)
    timer=setInterval(()=>{now.value=Date.now();if(expired.value){clearInterval(timer);order.value.status='CANCELLED'}},1000)
    if (walletMode.value && !expired.value) await refreshQuote()
  } catch (error) {
    message.value = '无法加载订单：' + (error?.message || '请稍后重试')
  }
})
onBeforeUnmount(()=>clearInterval(timer))

async function pay() {
  if (paying.value) return
  message.value = ''
  paying.value = true
  try {
    if (walletMode.value) {
      await writeWallet(`/orders/${orderId}/payments`, { quoteId: quote.value.quoteId, method: "WALLET" })
    } else await payOrder(orderId)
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
          <span>应付金额</span>
          <strong>¥{{ fmt(quote?.payableAmount ?? order.totalAmount) }}</strong>
        </div>
        <template v-if="walletMode">
          <RouterLink to="/wallet">钱包余额 ¥{{ wallet?.availableAmount ?? "—" }} · 去充值</RouterLink>
          <p>赠金足够时抵扣积分优惠后应付金额的 45%，不足时本单不用赠金。差额优先使用本金。</p>
          <template v-if="funding">
            <p>预计使用赠金 ¥{{ fmt(funding.bonus / 100) }} · 本金 ¥{{ fmt(funding.principal / 100) }}</p>
            <p v-if="funding.credit">将自动使用 VIP 授信 ¥{{ fmt(funding.credit / 100) }}</p>
            <p v-if="funding.shortfall" role="alert">还差 ¥{{ fmt(funding.shortfall / 100) }}，请充值后重新计算。</p>
          </template>
          <label>使用积分 <input type="number" min="0" v-model.number="points" :disabled="quoting || paying" @input="quote = null"></label>
          <button :disabled="quoting || paying" @click="refreshQuote">重新计算应付金额</button>
          <p v-if="quote && !stale">已抵扣 ¥{{ quote.pointsDiscount }} · 报价有效至 {{ new Date(quote.expiresAt).toLocaleTimeString() }}</p>
          <p v-else>{{ quoting ? "正在计算…" : "请重新计算后支付" }}</p>
        </template>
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
  max-width: 30rem;
  margin: 1.5rem auto;
  background: #fff;
  border-radius: var(--card-radius);
  padding: 1.5rem;
  box-shadow: 0 6px 24px rgba(0, 0, 0, 0.06);
}
.pay-page h2 { margin: 0 0 1rem; }
.pay-message { color: #e34d1c; }
.pay-box { display: flex; flex-direction: column; gap: 0.75rem; }
.order-no { color: #999; }
.amount { display: flex; justify-content: space-between; align-items: baseline; }
.amount strong { color: #ff2f00; font-size: 2rem; }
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
