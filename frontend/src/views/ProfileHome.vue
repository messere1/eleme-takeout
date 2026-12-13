<script setup>
// 「我的」首页：头像/昵称在最上面，个人信息合并成一条「个人资料」入口，
// 订单入口与订单页四个页签对齐；退款记录并入「我的订单」，不再单列。
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { getProfile } from '@/api/user'
import { listOrders } from '@/api/order'
import { getMyWallet } from '@/api/v2/wallet'
import { getMyPoints } from '@/api/v2/points'
import { listCoupons } from '@/api/v2/coupons'

const router = useRouter()

const profile = ref(null)
const orders = ref([])
const wallet = ref(null)
const points = ref(null)
const coupons = ref([])
const loading = ref(true)

const nickname = computed(() => profile.value?.nickname || profile.value?.username || '未登录')
const avatar = computed(() => profile.value?.avatarUrl || '')
const maskedPhone = computed(() => {
  const phone = String(profile.value?.phone || '')
  if (phone.length < 7) return phone || '未绑定手机号'
  return `${phone.slice(0, 3)}****${phone.slice(-4)}`
})

const REVIEW_WINDOW_DAYS = 7

const counts = computed(() => {
  const list = orders.value
  const completed = list.filter((o) => o.status === 'COMPLETED')
  return {
    all: list.length,
    toReceive: list.filter((o) => ['CREATED', 'ACCEPTED', 'DELIVERING', 'DELIVERED'].includes(o.status)).length,
    toReview: completed.filter((o) => Date.now() - new Date(o.createdAt || 0).getTime() <= REVIEW_WINDOW_DAYS * 86400000).length,
    afterSale: list.filter((o) => o.status === 'CANCELLED' || String(o.status).startsWith('REFUND')).length,
  }
})

const couponCount = computed(() => coupons.value.filter((c) => c.status === 'UNUSED').length)
const pointBalance = computed(() => points.value?.availablePoints ?? 0)
const balance = computed(() => wallet.value?.availableAmount ?? '0.00')
const withdrawable = computed(() => wallet.value?.withdrawableAmount ?? '0.00')

const orderEntries = computed(() => [
  { key: 'ALL', label: '全部', icon: '🧾', count: counts.value.all },
  { key: 'TO_RECEIVE', label: '待收货/使用', icon: '📦', count: counts.value.toReceive },
  { key: 'TO_REVIEW', label: '待评价', icon: '💬', count: counts.value.toReview },
  { key: 'AFTER_SALE', label: '退款/售后', icon: '↩️', count: counts.value.afterSale },
])

function goOrders(tab) {
  router.push({ path: '/orders', query: { tab } })
}

onMounted(async () => {
  const [me, orderPage, walletData, pointsData, couponPage] = await Promise.allSettled([
    getProfile(),
    listOrders({ page: 1, size: 100 }),
    getMyWallet(),
    getMyPoints(),
    listCoupons({ status: 'UNUSED' }),
  ])
  if (me.status === 'fulfilled') profile.value = me.value
  if (orderPage.status === 'fulfilled') orders.value = orderPage.value?.items || []
  if (walletData.status === 'fulfilled') wallet.value = walletData.value
  if (pointsData.status === 'fulfilled') points.value = pointsData.value
  if (couponPage.status === 'fulfilled') coupons.value = couponPage.value?.items || []
  loading.value = false
})
</script>

<template>
  <section class="me-page">
    <!-- 头像 + 昵称：页面最上面 -->
    <header class="me-header" data-testid="profile-header">
      <img v-if="avatar" class="me-avatar" :src="avatar" alt="头像" />
      <span v-else class="me-avatar placeholder">👤</span>
      <div class="me-id">
        <strong class="me-name" data-testid="profile-nickname-text">{{ nickname }}</strong>
        <span class="me-phone" data-testid="profile-phone-text">{{ maskedPhone }}</span>
      </div>
      <RouterLink to="/profile/edit" class="me-edit" data-testid="profile-edit">设置</RouterLink>
    </header>

    <RouterLink to="/points" class="me-banner" data-testid="profile-banner">
      <div>
        <strong>积分当钱花</strong>
        <span>100 积分 = ¥1，下单可抵现</span>
      </div>
      <em>去看看 ›</em>
    </RouterLink>

    <div class="me-stats">
      <button type="button" class="stat" data-testid="profile-stat-review" @click="goOrders('TO_REVIEW')">
        <b>{{ counts.toReview }}</b><span>待评价</span>
      </button>
      <RouterLink to="/coupons" class="stat" data-testid="profile-stat-coupons">
        <b>{{ couponCount }} 张</b><span>红包卡券</span>
      </RouterLink>
      <RouterLink to="/points" class="stat" data-testid="profile-stat-points">
        <b>{{ pointBalance }}</b><span>积分</span>
      </RouterLink>
    </div>

    <!-- 我的订单：和订单页四个页签一致，退款记录并入这里 -->
    <section class="me-card">
      <div class="card-head">
        <h3>我的订单</h3>
        <button type="button" class="more" data-testid="profile-more-orders" @click="goOrders('ALL')">全部 ›</button>
      </div>
      <div class="order-grid">
        <button
          v-for="entry in orderEntries"
          :key="entry.key"
          type="button"
          class="order-entry"
          :data-testid="`profile-order-${entry.key.toLowerCase().replace('_', '-')}`"
          @click="goOrders(entry.key)"
        >
          <span class="entry-ico">{{ entry.icon }}</span>
          <span class="entry-label">{{ entry.label }}</span>
          <i v-if="entry.count" class="entry-badge">{{ entry.count }}</i>
        </button>
      </div>
    </section>

    <section class="me-card">
      <div class="card-head">
        <h3>我的钱包</h3>
        <RouterLink to="/wallet" class="more" data-testid="profile-more-wallet">查看全部 ›</RouterLink>
      </div>
      <div class="wallet-grid">
        <RouterLink to="/wallet" class="wallet-cell">
          <b>¥{{ balance }}</b><span>账户余额</span>
        </RouterLink>
        <RouterLink to="/wallet" class="wallet-cell">
          <b>¥{{ withdrawable }}</b><span>可提现</span>
        </RouterLink>
        <RouterLink to="/coupons" class="wallet-cell">
          <b>{{ couponCount }}</b><span>红包可用</span>
        </RouterLink>
        <RouterLink to="/points" class="wallet-cell">
          <b>{{ pointBalance }}</b><span>可用积分</span>
        </RouterLink>
      </div>
    </section>

    <section class="me-card">
      <div class="card-head"><h3>更多功能</h3></div>
      <div class="func-grid">
        <RouterLink to="/profile/edit" class="func" data-testid="profile-func-info">
          <span class="func-ico">📝</span><span>个人资料</span>
        </RouterLink>
        <RouterLink to="/wallet" class="func" data-testid="profile-link-wallet">
          <span class="func-ico">💰</span><span>钱包</span>
        </RouterLink>
        <RouterLink to="/points" class="func" data-testid="profile-link-points">
          <span class="func-ico">🎁</span><span>积分商城</span>
        </RouterLink>
        <RouterLink to="/coupons" class="func" data-testid="profile-link-coupons">
          <span class="func-ico">🧧</span><span>红包卡券</span>
        </RouterLink>
      </div>
    </section>

    <p v-if="loading" class="me-loading">加载中…</p>
  </section>
</template>

<style scoped>
.me-page {
  display: flex;
  flex-direction: column;
  gap: 0.85rem;
  padding-bottom: 0.5rem;
}
.me-header {
  display: flex;
  align-items: center;
  gap: 0.9rem;
  background: linear-gradient(135deg, #fff1e6, #ffe0cc);
  border-radius: 16px;
  padding: 1.1rem 1.2rem;
}
.me-avatar {
  width: 3.4rem;
  height: 3.4rem;
  border-radius: 50%;
  object-fit: cover;
  background: #fff;
}
.me-avatar.placeholder {
  display: grid;
  place-items: center;
  font-size: 1.6rem;
}
.me-id {
  display: flex;
  flex-direction: column;
  gap: 0.2rem;
  flex: 1;
  min-width: 0;
}
.me-name {
  font-size: 1.25rem;
  color: #2b1d00;
}
.me-phone {
  color: #8a6b4a;
  font-size: 0.85rem;
  letter-spacing: 0.02em;
}
.me-edit {
  text-decoration: none;
  color: #b34700;
  background: rgba(255, 255, 255, 0.9);
  border-radius: 999px;
  padding: 0.35rem 0.9rem;
  font-size: 0.85rem;
  font-weight: 600;
}
.me-banner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  text-decoration: none;
  color: #7a3b00;
  background: linear-gradient(135deg, #ffd8bd, #ffb37f);
  border-radius: 14px;
  padding: 0.9rem 1.1rem;
}
.me-banner strong {
  display: block;
  font-size: 1.02rem;
}
.me-banner span {
  font-size: 0.8rem;
  opacity: 0.8;
}
.me-banner em {
  font-style: normal;
  font-size: 0.85rem;
  white-space: nowrap;
}
.me-stats {
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.05);
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 0.6rem;
  background: #fff;
  border-radius: 14px;
  padding: 0.9rem 0.5rem;
  text-align: center;
}
.stat {
  border: none;
  background: transparent;
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
  text-decoration: none;
  color: #666;
  cursor: pointer;
}
.stat b {
  color: #ff5000;
  font-size: 1.15rem;
}
.stat span {
  font-size: 0.78rem;
}
.me-card {
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.05);
  background: #fff;
  border-radius: 14px;
  padding: 1rem 1.1rem;
}
.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 0.75rem;
}
.card-head h3 {
  margin: 0;
  font-size: 1rem;
}
.more {
  border: none;
  background: transparent;
  color: #999;
  font-size: 0.82rem;
  text-decoration: none;
  cursor: pointer;
}
.order-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 0.4rem;
}
.order-entry {
  position: relative;
  border: none;
  background: transparent;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 0.3rem;
  padding: 0.45rem 0.2rem;
  cursor: pointer;
  color: #555;
}
.entry-ico {
  font-size: 1.45rem;
  line-height: 1;
}
.entry-label {
  font-size: 0.78rem;
  white-space: nowrap;
}
.entry-badge {
  position: absolute;
  top: 0.1rem;
  right: 0.55rem;
  min-width: 1.05rem;
  height: 1.05rem;
  padding: 0 0.25rem;
  border-radius: 999px;
  background: #ff3b30;
  color: #fff;
  font-size: 0.62rem;
  font-style: normal;
  display: grid;
  place-items: center;
}
.wallet-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 0.5rem;
  text-align: center;
}
.wallet-cell {
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
  text-decoration: none;
  color: #666;
}
.wallet-cell b {
  color: #2b2b2b;
  font-size: 1.05rem;
}
.wallet-cell span {
  font-size: 0.75rem;
  color: #999;
}
.func-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 0.5rem;
}
.func {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 0.35rem;
  text-decoration: none;
  color: #555;
  font-size: 0.78rem;
  padding: 0.45rem 0;
}
.func-ico {
  font-size: 1.4rem;
}
.me-loading {
  text-align: center;
  color: #aaa;
  font-size: 0.82rem;
}
@media (max-width: 520px) {
  .wallet-grid,
  .func-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>
