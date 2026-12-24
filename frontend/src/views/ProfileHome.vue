<script setup>
// 「我的」首页：美团/饿了么风格会员卡片布局，头像/昵称在最上面，个人信息保留「个人资料」入口，
// 订单入口与订单页四个页签对齐；退款记录并入「我的订单」，不再单列。
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { getProfile } from '@/api/user'
import { listOrders } from '@/api/order'
import { getMyWallet } from '@/api/v2/wallet'
import { getMyPoints } from '@/api/v2/points'
import { listCoupons } from '@/api/v2/coupons'
import { summarizeOrderCounts } from '@/domain/order'
import { maskPhone } from '@/utils/format'

const router = useRouter()

const profile = ref(null)
const orders = ref([])
const wallet = ref(null)
const points = ref(null)
const coupons = ref([])
const loading = ref(true)

const nickname = computed(() => profile.value?.nickname || profile.value?.username || '未登录')
const avatar = computed(() => profile.value?.avatarUrl || '')
const maskedPhone = computed(() => maskPhone(profile.value?.phone))

// 订单计数规则与订单列表页共用领域策略。
const counts = computed(() => summarizeOrderCounts(orders.value))

const couponCount = computed(() => coupons.value.filter((c) => c.status === 'UNUSED').length)
const pointBalance = computed(() => points.value?.availablePoints ?? 0)
const balance = computed(() => wallet.value?.availableAmount ?? '0.00')
const withdrawable = computed(() => wallet.value?.withdrawableAmount ?? '0.00')

const orderEntries = computed(() => [
  { key: 'ALL', label: '全部', icon: 'all', count: counts.value.all },
  { key: 'TO_RECEIVE', label: '待收货/使用', icon: 'receive', count: counts.value.toReceive },
  { key: 'TO_REVIEW', label: '待评价', icon: 'review', count: counts.value.toReview },
  { key: 'AFTER_SALE', label: '退款/售后', icon: 'refund', count: counts.value.afterSale },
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
      <span v-else class="me-avatar placeholder" aria-hidden="true">
        <svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="#ff5500" stroke-width="1.8"><circle cx="12" cy="8" r="4"/><path d="M4 20a8 8 0 0 1 16 0"/></svg>
      </span>
      <div class="me-id">
        <div class="me-name-row">
          <strong class="me-name" data-testid="profile-nickname-text">{{ nickname }}</strong>
          <span class="vip-chip" :class="{ gold: wallet?.vip }">{{ wallet?.vip ? 'VIP 会员' : '普通会员' }}</span>
        </div>
        <span class="me-phone" data-testid="profile-phone-text">{{ maskedPhone }}</span>
      </div>
      <RouterLink to="/profile/edit" class="me-edit" data-testid="profile-edit">设置</RouterLink>
    </header>

    <!-- 积分权益横幅 -->
    <RouterLink to="/points" class="me-banner" data-testid="profile-banner">
      <div>
        <span class="banner-tag">积分权益</span>
        <strong>积分可抵现，下单享优惠</strong>
        <span>每 100 积分可抵扣 ¥1，还可兑换满减红包</span>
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

    <!-- 我的订单：和订单页四个页签一致 -->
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
          <span class="entry-ico" :class="`tone-${entry.icon}`" aria-hidden="true">
            <svg v-if="entry.icon === 'all'" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M4 2v20l2-1 2 1 2-1 2 1 2-1 2 1 2-1 2 1V2l-2 1-2-1-2 1-2-1-2 1-2-1-2 1Z"/><path d="M8 7h8M8 11h8M8 15h5"/></svg>
            <svg v-else-if="entry.icon === 'receive'" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M16.5 9.4 7.55 4.24"/><path d="M21 16V8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4A2 2 0 0 0 3 8v8a2 2 0 0 0 1 1.73l7 4a2 2 0 0 0 2 0l7-4A2 2 0 0 0 21 16Z"/><polyline points="3.29 7 12 12 20.71 7"/><line x1="12" y1="22" x2="12" y2="12"/></svg>
            <svg v-else-if="entry.icon === 'review'" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2Z"/><path d="M8 9h8M8 13h5"/></svg>
            <svg v-else width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M3 7v6h6"/><path d="M21 17a9 9 0 0 0-9-9 9 9 0 0 0-6 2.3L3 13"/></svg>
          </span>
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
          <b class="num">¥{{ balance }}</b><span>可用余额</span>
        </RouterLink>
        <RouterLink to="/wallet" class="wallet-cell">
          <b class="num">¥{{ withdrawable }}</b><span>可提现</span>
        </RouterLink>
        <RouterLink to="/wallet" class="wallet-cell">
          <b class="num">¥{{ wallet?.bonusBalance ?? '0.00' }}</b><span>含赠金</span>
        </RouterLink>
        <RouterLink to="/wallet" class="wallet-cell">
          <b class="num">¥{{ wallet?.availableCredit ?? '0.00' }}</b><span>可用授信</span>
        </RouterLink>
      </div>
    </section>

    <section class="me-card">
      <div class="card-head"><h3>更多功能</h3></div>
      <div class="func-grid">
        <RouterLink to="/profile/edit" class="func" data-testid="profile-func-info">
          <span class="func-ico ico-orange" aria-hidden="true">
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M19 21v-2a4 4 0 0 0-4-4H9a4 4 0 0 0-4 4v2"/><circle cx="12" cy="7" r="4"/></svg>
          </span>
          <span>个人资料</span>
        </RouterLink>
        <RouterLink to="/wallet" class="func" data-testid="profile-link-wallet">
          <span class="func-ico ico-blue" aria-hidden="true">
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M19 7V4a1 1 0 0 0-1-1H5a2 2 0 0 0 0 4h15a1 1 0 0 1 1 1v4h-3a2 2 0 0 0 0 4h3a1 1 0 0 0 1-1v-2a1 1 0 0 0-1-1"/><path d="M3 5v14a2 2 0 0 0 2 2h15a1 1 0 0 0 1-1v-4"/></svg>
          </span>
          <span>钱包</span>
        </RouterLink>
        <RouterLink to="/points" class="func" data-testid="profile-link-points">
          <span class="func-ico ico-gold" aria-hidden="true">
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><polygon points="12 2 15.09 8.26 22 9.27 17 14.14 18.18 21.02 12 17.77 5.82 21.02 7 14.14 2 9.27 8.91 8.26 12 2"/></svg>
          </span>
          <span>积分商城</span>
        </RouterLink>
        <RouterLink to="/coupons" class="func" data-testid="profile-link-coupons">
          <span class="func-ico ico-rose" aria-hidden="true">
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M2 9a3 3 0 0 1 0 6v2a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-2a3 3 0 0 1 0-6V7a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2Z"/><path d="M13 5v2M13 17v2M13 11v2"/></svg>
          </span>
          <span>红包卡券</span>
        </RouterLink>
      </div>
    </section>

    <p v-if="loading" class="me-loading">加载中…</p>
  </section>
</template>

<style scoped>
.me-page {
  max-width: 48rem;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 0.85rem;
  padding-bottom: 0.5rem;
}
.me-header {
  display: flex;
  align-items: center;
  gap: 0.95rem;
  background: linear-gradient(135deg, #ff7a00 0%, #ff4500 100%);
  color: #ffffff;
  border-radius: 18px;
  padding: 1.25rem 1.3rem;
  box-shadow: 0 8px 24px rgba(255, 69, 0, 0.22);
}
.me-avatar {
  width: 3.7rem;
  height: 3.7rem;
  border-radius: 50%;
  object-fit: cover;
  background: #ffffff;
  border: 2.5px solid rgba(255, 255, 255, 0.85);
}
.me-avatar.placeholder {
  display: grid;
  place-items: center;
  font-size: 1.65rem;
}
.me-id {
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
  flex: 1;
  min-width: 0;
}
.me-name-row {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  flex-wrap: wrap;
}
.me-name {
  font-size: 1.25rem;
  font-weight: 800;
  color: #ffffff;
}
.vip-chip {
  font-size: 0.68rem;
  font-weight: 800;
  background: #ffd100;
  color: #2b1700;
  padding: 0.12rem 0.5rem;
  border-radius: 999px;
}
.me-phone {
  color: rgba(255, 255, 255, 0.88);
  font-size: 0.84rem;
  letter-spacing: 0.02em;
}
.me-edit {
  text-decoration: none;
  color: #e64500;
  background: #ffffff;
  border-radius: 999px;
  padding: 0.36rem 0.95rem;
  font-size: 0.84rem;
  font-weight: 700;
}
.me-banner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  text-decoration: none;
  color: #ffe3a3;
  background: linear-gradient(135deg, #27231f 0%, #3d3124 100%);
  border-radius: 16px;
  padding: 0.95rem 1.2rem;
  box-shadow: 0 6px 18px rgba(15, 23, 42, 0.14);
}
.banner-tag {
  display: inline-block;
  font-size: 0.66rem;
  font-weight: 800;
  color: #2b1700;
  background: #ffd100;
  border-radius: 5px;
  padding: 0.08rem 0.42rem;
  margin-bottom: 0.25rem;
}
.me-banner strong {
  display: block;
  font-size: 1.02rem;
  color: #fff3d1;
}
.me-banner span {
  font-size: 0.78rem;
  color: rgba(255, 235, 189, 0.8);
}
.me-banner em {
  font-style: normal;
  font-size: 0.82rem;
  font-weight: 700;
  background: linear-gradient(135deg, #ffe047, #ffb800);
  color: #2b1700;
  padding: 0.34rem 0.8rem;
  border-radius: 999px;
  white-space: nowrap;
}
.me-stats {
  box-shadow: var(--shadow-card);
  border: 1px solid var(--border-soft);
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 0.6rem;
  background: #ffffff;
  border-radius: 16px;
  padding: 0.95rem 0.5rem;
  text-align: center;
}
.stat {
  border: none;
  background: transparent;
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
  text-decoration: none;
  color: var(--text-secondary);
  cursor: pointer;
}
.stat b {
  color: #ff4500;
  font-size: 1.2rem;
  font-weight: 800;
}
.stat span {
  font-size: 0.78rem;
}
.me-card {
  box-shadow: var(--shadow-card);
  border: 1px solid var(--border-soft);
  background: #ffffff;
  border-radius: 16px;
  padding: 1rem 1.15rem;
}
.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 0.8rem;
}
.card-head h3 {
  margin: 0;
  font-size: 1rem;
  font-weight: 800;
}
.more {
  border: none;
  background: transparent;
  color: var(--text-muted);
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
  gap: 0.32rem;
  padding: 0.5rem 0.2rem;
  border-radius: 12px;
  cursor: pointer;
  color: var(--text-secondary);
}
.order-entry:hover {
  background: #fff6f0;
}
.entry-ico {
  width: 2.55rem;
  height: 2.55rem;
  border-radius: 13px;
  display: grid;
  place-items: center;
  background: #fff4ec;
  color: #ea4b00;
  transition: transform 0.16s ease;
}
.order-entry:hover .entry-ico {
  transform: translateY(-2px);
}
.entry-ico.tone-all { background: #fff3eb; color: #ea4b00; }
.entry-ico.tone-receive { background: #edf5ff; color: #1d4ed8; }
.entry-ico.tone-review { background: #fef9e7; color: #b45309; }
.entry-ico.tone-refund { background: #f3f0ff; color: #6d28d9; }
.entry-label {
  font-size: 0.78rem;
  white-space: nowrap;
}
.entry-badge {
  position: absolute;
  top: 0.12rem;
  right: 0.65rem;
  min-width: 1.08rem;
  height: 1.08rem;
  padding: 0 0.25rem;
  border-radius: 999px;
  background: #ff2b2b;
  color: #ffffff;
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
  color: var(--text-secondary);
  padding: 0.45rem 0.2rem;
  border-radius: 12px;
  background: #f8f9fb;
}
.wallet-cell b {
  color: var(--text-primary);
  font-size: 1.05rem;
  font-weight: 800;
}
.wallet-cell span {
  font-size: 0.74rem;
  color: var(--text-muted);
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
  color: var(--text-secondary);
  font-size: 0.8rem;
  font-weight: 500;
  padding: 0.55rem 0;
  border-radius: 12px;
}
.func:hover {
  background: #fff6f0;
  color: #ff4500;
}
.func-ico {
  width: 2.55rem;
  height: 2.55rem;
  border-radius: 13px;
  display: grid;
  place-items: center;
  transition: transform 0.16s ease;
}
.func:hover .func-ico {
  transform: translateY(-2px);
}
.func-ico.ico-orange { background: #fff3eb; color: #ea4b00; }
.func-ico.ico-blue { background: #edf5ff; color: #1d4ed8; }
.func-ico.ico-gold { background: #fef7e0; color: #b45309; }
.func-ico.ico-rose { background: #fff0f3; color: #e11d48; }
.me-name, .vip-chip, .banner-tag, .card-head h3, .stat b, .wallet-cell b {
  font-weight: 600;
}
.stat b, .wallet-cell b, .me-phone {
  font-family: var(--font-num);
  font-variant-numeric: tabular-nums;
}
.me-loading {
  text-align: center;
  color: var(--text-muted);
  font-size: 0.82rem;
}
@media (max-width: 520px) {
  .me-header { padding: 1rem 0.95rem; gap: 0.75rem; border-radius: 14px; }
  .me-avatar { width: 3.1rem; height: 3.1rem; }
  .me-name { font-size: 1.08rem; }
  .me-banner { padding: 0.82rem 0.95rem; border-radius: 14px; }
  .me-banner strong { font-size: 0.94rem; }
  .me-card { padding: 0.88rem 0.9rem; border-radius: 14px; }
  .entry-label { font-size: 0.73rem; }
  .wallet-grid,
  .func-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>
