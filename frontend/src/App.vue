<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { session } from '@/utils/session'
import { getUnreadCount } from '@/api/v2/chat'

const router = useRouter()
const logged = ref(false)
const role = ref('')
const unread = ref(0)
let unreadTimer = null

const LOCATIONS = [
  '天津大学北洋园校区 · 诚园6斋',
  '天津大学北洋园校区 · 郑东图书馆',
  '天津大学北洋园校区 · 55教学楼',
  '天津大学卫津路校区 · 第26教学楼',
  '海河教育园 · 雅观路商业街',
]
const STORAGE_LOC_KEY = 'takeout_active_location'
const currentLocation = ref(LOCATIONS[0])
const locationPickerOpen = ref(false)

const isStorefront = computed(() => !role.value || role.value === 'CUSTOMER')

function loadLocation() {
  try {
    const saved = localStorage.getItem(STORAGE_LOC_KEY)
    if (saved) currentLocation.value = saved
  } catch {
    /* 忽略存储受限场景 */
  }
}

function chooseLocation(addr) {
  currentLocation.value = addr
  locationPickerOpen.value = false
  try {
    localStorage.setItem(STORAGE_LOC_KEY, addr)
  } catch {
    /* 忽略 */
  }
}

function refresh() {
  const auth = session.load()
  logged.value = Boolean(auth)
  role.value = auth?.role || ''
}

async function refreshUnread() {
  if (!logged.value) {
    unread.value = 0
    return
  }
  try {
    const data = await getUnreadCount(role.value)
    unread.value = Number(data?.total) || 0
  } catch {
    unread.value = 0
  }
}

function logout() {
  session.clear()
  router.push('/')
}

onMounted(() => {
  loadLocation()
  refresh()
  refreshUnread()
  unreadTimer = setInterval(refreshUnread, 15000)
  window.addEventListener('auth-change', onAuthChange)
})
onBeforeUnmount(() => {
  if (unreadTimer) clearInterval(unreadTimer)
  window.removeEventListener('auth-change', onAuthChange)
})

function onAuthChange() {
  refresh()
  refreshUnread()
}
</script>

<template>
  <header class="brand-bar" :class="{ vibrant: isStorefront }">
    <div class="brand-inner">
      <div class="brand-left">
        <RouterLink :to="role === 'MERCHANT' ? '/merchant' : role === 'ADMIN' ? '/admin' : role === 'RIDER' ? '/rider' : '/'" class="brand-title">
          <span class="brand-logo" aria-hidden="true">
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M3 12h18a9 9 0 0 1-18 0ZM9 21h6M9 8c-2-2 2-2 0-4m6 4c-2-2 2-2 0-4"/></svg>
          </span>
          <span class="brand-text">
            <h1>轻量级外卖服务平台</h1>
          </span>
        </RouterLink>

        <div v-if="isStorefront" class="location-wrap">
          <button
            type="button"
            class="location-pill"
            data-testid="location-picker"
            @click="locationPickerOpen = !locationPickerOpen"
          >
            <svg class="loc-svg" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" aria-hidden="true"><path d="M20 10c0 6-8 12-8 12s-8-6-8-12a8 8 0 0 1 16 0Z"/><circle cx="12" cy="10" r="3"/></svg>
            <span class="loc-text">{{ currentLocation }}</span>
            <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" aria-hidden="true"><path d="m6 9 6 6 6-6"/></svg>
          </button>
          <div v-if="locationPickerOpen" class="location-menu">
            <div class="location-menu-head">
              <span>选择配送地址</span>
              <button type="button" class="loc-close" aria-label="关闭" @click="locationPickerOpen = false">✕</button>
            </div>
            <button
              v-for="addr in LOCATIONS"
              :key="addr"
              type="button"
              class="location-option"
              :class="{ active: currentLocation === addr }"
              @click="chooseLocation(addr)"
            >
              <span>{{ addr }}</span>
              <em v-if="currentLocation === addr">当前</em>
            </button>
          </div>
        </div>
      </div>

      <div class="brand-actions">
        <RouterLink v-if="isStorefront && logged" to="/coupons" class="quick-pill">红包卡券</RouterLink>
        <RouterLink v-if="isStorefront && logged" to="/wallet" class="quick-pill">钱包</RouterLink>
        <button v-if="logged" class="nav-link logout" @click="logout">退出登录</button>
        <RouterLink v-else to="/login" class="nav-link logout">登录 / 注册</RouterLink>
      </div>
    </div>
  </header>

  <main class="shell" :class="{ storefront: isStorefront }">
    <RouterView />
  </main>

  <nav v-if="role === 'MERCHANT'" class="tabbar merchant">
    <RouterLink to="/merchant" class="tab">
      <svg class="tab-svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" aria-hidden="true"><path d="M3 9 5 4h14l2 5M4 9h16v11H4z"/><path d="M9 20v-6h6v6"/></svg>
      <span>店铺</span>
    </RouterLink>
    <RouterLink to="/merchant/products" class="tab">
      <svg class="tab-svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" aria-hidden="true"><path d="M4 6h16M4 12h16M4 18h10"/></svg>
      <span>商品管理</span>
    </RouterLink>
    <RouterLink to="/merchant/orders" class="tab">
      <svg class="tab-svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" aria-hidden="true"><rect x="5" y="3" width="14" height="18" rx="2"/><path d="M9 8h6M9 12h6M9 16h4"/></svg>
      <span>订单管理</span>
    </RouterLink>
    <RouterLink to="/merchant/refunds" class="tab" data-testid="tab-merchant-refunds">
      <svg class="tab-svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" aria-hidden="true"><path d="M9 14 4 9l5-5"/><path d="M20 20v-7a4 4 0 0 0-4-4H4"/></svg>
      <span>退款</span>
    </RouterLink>
    <RouterLink to="/merchant/messages" class="tab" data-testid="tab-merchant-messages">
      <svg class="tab-svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" aria-hidden="true"><path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z"/></svg>
      <span>消息</span>
      <i v-if="unread" class="dot-badge">{{ unread > 99 ? '99+' : unread }}</i>
    </RouterLink>
    <RouterLink to="/merchant/profile" class="tab">
      <svg class="tab-svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" aria-hidden="true"><circle cx="12" cy="8" r="4"/><path d="M4 20a8 8 0 0 1 16 0"/></svg>
      <span>我的</span>
    </RouterLink>
  </nav>

  <nav v-else-if="role === 'ADMIN'" class="tabbar single">
    <RouterLink to="/admin" class="tab">
      <svg class="tab-svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" aria-hidden="true"><path d="M12 3 4 7v6c0 5 3.5 8 8 9 4.5-1 8-4 8-9V7l-8-4Z"/></svg>
      <span>系统管理</span>
    </RouterLink>
  </nav>

  <nav v-else-if="role === 'RIDER'" class="tabbar duo">
    <RouterLink to="/rider" class="tab">
      <svg class="tab-svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" aria-hidden="true"><circle cx="6.5" cy="17.5" r="2.5"/><circle cx="17.5" cy="17.5" r="2.5"/><path d="M9 17.5h5l2-6.5h-4l-1-3H7"/></svg>
      <span>配送台</span>
    </RouterLink>
    <RouterLink to="/rider/messages" class="tab" data-testid="tab-rider-messages">
      <svg class="tab-svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" aria-hidden="true"><path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z"/></svg>
      <span>消息</span>
      <i v-if="unread" class="dot-badge">{{ unread > 99 ? '99+' : unread }}</i>
    </RouterLink>
  </nav>

  <nav v-else class="tabbar">
    <RouterLink to="/" class="tab">
      <svg class="tab-svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" aria-hidden="true"><path d="m3 10 9-7 9 7v10a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z"/></svg>
      <span>首页</span>
    </RouterLink>
    <RouterLink to="/cart" class="tab">
      <svg class="tab-svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" aria-hidden="true"><circle cx="9" cy="20" r="1.5"/><circle cx="18" cy="20" r="1.5"/><path d="M3 4h2l2.4 11h11.2l2-8H6.5"/></svg>
      <span>购物车</span>
    </RouterLink>
    <RouterLink to="/orders" class="tab">
      <svg class="tab-svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" aria-hidden="true"><rect x="5" y="3" width="14" height="18" rx="2"/><path d="M9 8h6M9 12h6M9 16h4"/></svg>
      <span>订单</span>
    </RouterLink>
    <RouterLink to="/messages" class="tab" data-testid="tab-messages">
      <svg class="tab-svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" aria-hidden="true"><path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z"/></svg>
      <span>消息</span>
      <i v-if="unread" class="dot-badge">{{ unread > 99 ? '99+' : unread }}</i>
    </RouterLink>
    <RouterLink to="/profile" class="tab">
      <svg class="tab-svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" aria-hidden="true"><circle cx="12" cy="8" r="4"/><path d="M4 20a8 8 0 0 1 16 0"/></svg>
      <span>我的</span>
    </RouterLink>
  </nav>
</template>

<style scoped>
.brand-bar {
  position: sticky;
  top: 0;
  z-index: 30;
  background: #ffffff;
  border-bottom: 1px solid var(--border-line);
  color: var(--text-primary);
}
.brand-bar.vibrant {
  background: linear-gradient(135deg, #ff7012 0%, #ff4d00 100%);
  border-bottom-color: transparent;
  color: #ffffff;
  box-shadow: 0 2px 14px rgba(255, 77, 0, 0.18);
}
.brand-inner {
  max-width: 76rem;
  margin: 0 auto;
  padding: 0.62rem 1rem;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
}
.brand-left {
  display: flex;
  align-items: center;
  gap: 0.85rem;
  min-width: 0;
  flex: 1;
}
.brand-title {
  display: flex;
  align-items: center;
  gap: 0.55rem;
  text-decoration: none;
  color: inherit;
  flex-shrink: 0;
}
.brand-logo {
  display: grid;
  place-items: center;
  flex-shrink: 0;
  width: 2.2rem;
  height: 2.2rem;
  color: #e64500;
  background: #ffd100;
  border-radius: 10px;
}
.brand-bar:not(.vibrant) .brand-logo {
  color: #fff;
  background: var(--brand-gradient);
}
.brand-text h1 {
  margin: 0;
  font-size: 1rem;
  line-height: 1.25;
  font-weight: 600;
  color: inherit;
}
.location-wrap {
  position: relative;
  min-width: 0;
  max-width: 19rem;
}
.location-pill {
  display: inline-flex;
  align-items: center;
  gap: 0.32rem;
  max-width: 100%;
  border: 1px solid rgba(255, 255, 255, 0.25);
  background: rgba(255, 255, 255, 0.15);
  color: #fff;
  border-radius: 999px;
  padding: 0.28rem 0.72rem;
  font-size: 0.8rem;
  font-weight: 500;
  cursor: pointer;
  transition: background 0.15s ease;
}
.location-pill:hover {
  background: rgba(255, 255, 255, 0.24);
}
.loc-svg { flex-shrink: 0; }
.loc-text {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.location-menu {
  position: absolute;
  top: calc(100% + 0.45rem);
  left: 0;
  width: min(20rem, 84vw);
  background: #fff;
  color: var(--text-primary);
  border-radius: 14px;
  padding: 0.6rem;
  box-shadow: 0 12px 30px rgba(15, 23, 42, 0.16);
  border: 1px solid var(--border-line);
  display: flex;
  flex-direction: column;
  gap: 0.2rem;
  z-index: 50;
}
.location-menu-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0.2rem 0.45rem 0.45rem;
  font-size: 0.8rem;
  font-weight: 600;
  color: var(--text-secondary);
  border-bottom: 1px solid #f2f4f7;
}
.loc-close {
  border: none;
  background: transparent;
  color: var(--text-muted);
  cursor: pointer;
}
.location-option {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.5rem;
  border: none;
  background: transparent;
  border-radius: 8px;
  padding: 0.5rem 0.6rem;
  text-align: left;
  font-size: 0.84rem;
  color: var(--text-primary);
  cursor: pointer;
}
.location-option:hover { background: #fff5ef; }
.location-option.active {
  background: #fff1e6;
  color: #e04600;
  font-weight: 600;
}
.location-option em {
  font-style: normal;
  font-size: 0.7rem;
  background: var(--brand-primary);
  color: #fff;
  border-radius: 999px;
  padding: 0.08rem 0.45rem;
  flex-shrink: 0;
}
.brand-actions {
  display: flex;
  align-items: center;
  gap: 0.45rem;
  flex-shrink: 0;
}
.quick-pill {
  text-decoration: none;
  color: #fff;
  background: rgba(255, 255, 255, 0.16);
  border: 1px solid rgba(255, 255, 255, 0.22);
  border-radius: 999px;
  padding: 0.28rem 0.72rem;
  font-size: 0.78rem;
  font-weight: 500;
}
.quick-pill:hover { background: rgba(255, 255, 255, 0.26); }
.nav-link.logout {
  border: 1px solid rgba(255, 255, 255, 0.3);
  background: #ffffff;
  color: #e04600;
  font-weight: 600;
  font-size: 0.82rem;
  border-radius: 999px;
  padding: 0.32rem 0.92rem;
  cursor: pointer;
  text-decoration: none;
  flex-shrink: 0;
}
.brand-bar:not(.vibrant) .nav-link.logout {
  border-color: #ffd8c2;
  background: #fff6f0;
}
.shell {
  max-width: 56rem;
  margin: 0 auto;
  padding: 1rem 1rem calc(4.9rem);
  min-height: calc(100vh - 6rem);
}
.shell.storefront { max-width: 76rem; }
.tabbar {
  position: fixed;
  left: 50%;
  transform: translateX(-50%);
  bottom: 0;
  width: 100%;
  max-width: 48rem;
  background: rgba(255, 255, 255, 0.96);
  backdrop-filter: blur(12px);
  border-top: 1px solid rgba(15, 23, 42, 0.07);
  box-shadow: 0 -4px 18px rgba(15, 23, 42, 0.05);
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  z-index: 20;
  padding-bottom: env(safe-area-inset-bottom);
  border-radius: 16px 16px 0 0;
}
.tabbar.merchant { grid-template-columns: repeat(6, 1fr); }
.tabbar.single { grid-template-columns: 1fr; }
.tabbar.duo { grid-template-columns: repeat(2, 1fr); }
.tab {
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 3px;
  padding: 0.5rem 0 0.52rem;
  color: var(--text-secondary);
  text-decoration: none;
  font-size: 0.72rem;
  font-weight: 500;
  transition: color 0.15s ease;
}
.tab-svg {
  width: 1.28rem;
  height: 1.28rem;
}
.tab.router-link-exact-active {
  color: var(--brand-primary);
  font-weight: 600;
}
.tab.router-link-exact-active::after {
  content: '';
  position: absolute;
  top: 0;
  width: 1.5rem;
  height: 2.5px;
  border-radius: 0 0 4px 4px;
  background: var(--brand-gradient);
}
.dot-badge {
  position: absolute;
  top: 0.2rem;
  right: calc(50% - 1.3rem);
  min-width: 1.05rem;
  height: 1.05rem;
  padding: 0 0.25rem;
  border-radius: 999px;
  background: #ff2b2b;
  color: #fff;
  font-size: 0.6rem;
  font-style: normal;
  display: grid;
  place-items: center;
}
@media (max-width: 720px) {
  .quick-pill { display: none; }
  .location-wrap { max-width: 10.5rem; }
  .brand-text h1 { font-size: 0.94rem; }
  .tabbar { border-radius: 0; }
}
@media (max-width: 520px) {
  .location-wrap { display: none; }
}
</style>
