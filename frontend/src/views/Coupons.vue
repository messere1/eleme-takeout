<script setup>
// 红包卡券：积分兑换来的红包都在这里；支付时在收银台选用。
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { listCoupons } from '@/api/v2/coupons'

const router = useRouter()
const coupons = ref([])
const loading = ref(true)
const error = ref('')
const activeTab = ref('UNUSED')

const TABS = [
  { key: 'UNUSED', label: '可用' },
  { key: 'USED', label: '已使用' },
  { key: 'EXPIRED', label: '已过期' },
]

function fmtDate(value) {
  if (!value) return ''
  return String(value).replace('T', ' ').slice(0, 10)
}

const visible = computed(() => coupons.value.filter((c) => c.status === activeTab.value))
const counts = computed(() => ({
  UNUSED: coupons.value.filter((c) => c.status === 'UNUSED').length,
  USED: coupons.value.filter((c) => c.status === 'USED').length,
  EXPIRED: coupons.value.filter((c) => c.status === 'EXPIRED').length,
}))

onMounted(async () => {
  try {
    const data = await listCoupons({ page: 1, size: 100 })
    coupons.value = data?.items || []
  } catch (e) {
    error.value = e?.message || '红包加载失败（V2 服务未启动？）'
  } finally {
    loading.value = false
  }
})

function use(coupon) {
  router.push({ path: '/orders', query: { tab: 'TO_RECEIVE', coupon: coupon.couponId } })
}
</script>

<template>
  <section class="coupons-page">
    <RouterLink to="/profile" class="back" data-testid="coupons-back">← 返回我的</RouterLink>
    <header class="cp-head">
      <h2>红包卡券</h2>
      <p>积分兑换的红包，在收银台选择即可抵扣。</p>
    </header>

    <nav class="cp-tabs" role="tablist" data-testid="coupons-tabs">
      <button
        v-for="tab in TABS"
        :key="tab.key"
        type="button"
        role="tab"
        class="cp-tab"
        :class="{ active: activeTab === tab.key }"
        :data-testid="`coupons-tab-${tab.key}`"
        @click="activeTab = tab.key"
      >
        {{ tab.label }}<span v-if="counts[tab.key]" class="count">{{ counts[tab.key] }}</span>
      </button>
    </nav>

    <p v-if="error" class="cp-error" data-testid="coupons-error">{{ error }}</p>
    <p v-else-if="loading" class="cp-empty">加载中…</p>

    <ul v-else-if="visible.length" class="cp-list">
      <li
        v-for="coupon in visible"
        :key="coupon.couponId"
        class="cp-card"
        :class="{ disabled: coupon.status !== 'UNUSED' }"
        :data-testid="`coupon-${coupon.couponId}`"
      >
        <div class="cp-amount">
          <span class="unit">¥</span><strong>{{ Number(coupon.amount).toFixed(0) }}</strong>
          <em v-if="Number(coupon.minSpend) > 0">满 {{ Number(coupon.minSpend).toFixed(0) }} 可用</em>
          <em v-else>无门槛</em>
        </div>
        <div class="cp-info">
          <strong class="cp-title">{{ coupon.title }}</strong>
          <span class="cp-exp">{{ coupon.status === 'USED' ? `已用于订单 #${coupon.usedOrderId ?? ''}` : `有效期至 ${fmtDate(coupon.expiresAt)}` }}</span>
        </div>
        <button
          v-if="coupon.status === 'UNUSED'"
          type="button"
          class="cp-use"
          :data-testid="`coupon-use-${coupon.couponId}`"
          @click="use(coupon)"
        >去使用</button>
        <span v-else class="cp-state">{{ coupon.status === 'USED' ? '已使用' : '已过期' }}</span>
      </li>
    </ul>
    <div v-else class="cp-empty" data-testid="coupons-empty">
      {{ activeTab === 'UNUSED' ? '还没有可用红包，去积分商城兑换吧' : '这里空空如也' }}
      <RouterLink v-if="activeTab === 'UNUSED'" to="/points" class="go-points">去积分商城 ›</RouterLink>
    </div>
  </section>
</template>

<style scoped>
.coupons-page {
  max-width: 36rem;
  margin: 0 auto;
  padding-bottom: 1rem;
}
.back {
  display: inline-block;
  color: #888;
  text-decoration: none;
  font-size: 0.85rem;
  margin-bottom: 0.5rem;
}
.cp-head h2 {
  margin: 0;
}
.cp-head p {
  margin: 0.25rem 0 0.9rem;
  color: #999;
  font-size: 0.85rem;
}
.cp-tabs {
  display: flex;
  gap: 0.4rem;
  margin-bottom: 0.9rem;
}
.cp-tab {
  border: none;
  background: #f5f6f8;
  color: #555;
  border-radius: 999px;
  padding: 0.35rem 0.95rem;
  cursor: pointer;
  font-size: 0.88rem;
}
.cp-tab.active {
  background: #ff5000;
  color: #fff;
  font-weight: 600;
}
.count {
  margin-left: 0.3rem;
  font-size: 0.75rem;
  opacity: 0.85;
}
.cp-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 0.65rem;
}
.cp-card {
  display: flex;
  align-items: center;
  gap: 0.9rem;
  background: linear-gradient(135deg, #fff5ec, #ffe3cf);
  border-radius: 14px;
  padding: 0.9rem 1rem;
}
.cp-card.disabled {
  background: #f6f6f6;
  color: #999;
}
.cp-amount {
  min-width: 5.2rem;
  display: flex;
  flex-direction: column;
  align-items: center;
  color: #ff4d00;
}
.cp-amount strong {
  font-size: 1.9rem;
  line-height: 1;
}
.cp-amount .unit {
  font-size: 0.9rem;
  align-self: flex-start;
  margin-left: 0.9rem;
}
.cp-amount em {
  font-style: normal;
  font-size: 0.7rem;
  color: #b26a3c;
}
.cp-info {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
  min-width: 0;
}
.cp-title {
  font-size: 0.96rem;
}
.cp-exp {
  font-size: 0.76rem;
  color: #999;
}
.cp-use {
  border: none;
  background: #ff5000;
  color: #fff;
  border-radius: 999px;
  padding: 0.4rem 0.95rem;
  cursor: pointer;
  font-size: 0.85rem;
  white-space: nowrap;
}
.cp-state {
  font-size: 0.8rem;
  color: #aaa;
}
.cp-empty {
  text-align: center;
  color: #999;
  padding: 2rem 0;
  font-size: 0.9rem;
}
.go-points {
  display: block;
  margin-top: 0.6rem;
  color: #ff6a00;
  text-decoration: none;
  font-size: 0.85rem;
}
.cp-error {
  color: #d23c00;
  font-size: 0.85rem;
}
</style>
