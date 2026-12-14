<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getOrder, payOrder } from '@/api/order'
import { listCoupons, useCoupon } from '@/api/v2/coupons'

const route = useRoute()
const router = useRouter()
const orderId = Number(route.params.id)

const order = ref(null)
const message = ref('')
const paying = ref(false)
const coupons = ref([])
const selectedCouponId = ref('')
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
    await loadCoupons()
    timer=setInterval(()=>{now.value=Date.now();if(expired.value){clearInterval(timer);order.value.status='CANCELLED'}},1000)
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
    // 先核销红包，再走支付；红包核销失败就不支付，避免「券扣了单没成」
    if (selectedCoupon.value) {
      await useCoupon(selectedCoupon.value.couponId, orderId)
    }
    await payOrder(orderId)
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
          <strong>¥{{ fmt(order.totalAmount) }}</strong>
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
          <span>红包抵扣</span><span>-¥{{ fmt(discount) }}</span>
        </div>

        <div class="amount payable">
          <span>实付金额</span>
          <strong data-testid="pay-amount">¥{{ fmt(payable) }}</strong>
        </div>
        <p class="tip">
          <template v-if="hasDeadline">请在 {{ countdown }} 内完成支付，超时订单将自动取消并回补库存</template>
          <template v-else>请在 15 分钟内完成支付，超时订单将自动取消并回补库存</template>
        </p>
      </div>
      <button class="pay-btn" :disabled="paying || expired || order.status === 'CANCELLED'" data-testid="pay-submit" @click="pay">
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
