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
            <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M3 12h18a9 9 0 0 1-18 0ZM9 21h6M9 8c-2-2 2-2 0-4m6 4c-2-2 2-2 0-4"/></svg>
          </span>
          <span class="brand-text">
            <h1>轻量级外卖服务平台</h1>
            <span v-if="isStorefront" class="brand-sub">美团饿了么灵感 · V2.0 校园速达</span>
          </span>
        </RouterLink>

        <div v-if="isStorefront" class="location-wrap">
          <button
            type="button"
            class="location-pill"
            data-testid="location-picker"
            @click="locationPickerOpen = !locationPickerOpen"
          >
            <span class="loc-pin" aria-hidden="true">📍</span>
            <span class="loc-text">{{ currentLocation }}</span>
            <span class="loc-caret" aria-hidden="true">▾</span>
          </button>
          <div v-if="locationPickerOpen" class="location-menu">
            <div class="location-menu-head">
              <span>选择配送地址</span>
              <button type="button" class="loc-close" @click="locationPickerOpen = false">✕</button>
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
        <RouterLink v-if="isStorefront && logged" to="/coupons" class="quick-pill">
          🧧 领神券
        </RouterLink>
        <RouterLink v-if="isStorefront && logged" to="/wallet" class="quick-pill">
          💰 钱包
        </RouterLink>
        <button v-if="logged" class="nav-link logout" @click="logout">退出登录</button>
        <RouterLink v-else to="/login" class="nav-link logout">登录 / 注册</RouterLink>
      </div>
    </div>
  </header>

  <main class="shell" :class="{ storefront: isStorefront }">
    <RouterView />
  </main>

  <nav v-if="role === 'MERCHANT'" class="tabbar merchant">
    <RouterLink to="/merchant" class="tab"><span class="ico">🏪</span><span>店铺</span></RouterLink>
    <RouterLink to="/merchant/products" class="tab"><span class="ico">🍽️</span><span>商品管理</span></RouterLink>
    <RouterLink to="/merchant/orders" class="tab"><span class="ico">📋</span><span>订单管理</span></RouterLink>
    <RouterLink to="/merchant/refunds" class="tab" data-testid="tab-merchant-refunds"><span class="ico">↩️</span><span>退款</span></RouterLink>
    <RouterLink to="/merchant/messages" class="tab" data-testid="tab-merchant-messages"><span class="ico">💬</span><span>消息</span><i v-if="unread" class="dot-badge">{{ unread > 99 ? '99+' : unread }}</i></RouterLink>
    <RouterLink to="/merchant/profile" class="tab"><span class="ico">👤</span><span>我的</span></RouterLink>
  </nav>
  <nav v-else-if="role === 'ADMIN'" class="tabbar single"><RouterLink to="/admin" class="tab"><span class="ico">🛡️</span><span>系统管理</span></RouterLink></nav>
  <nav v-else-if="role === 'RIDER'" class="tabbar duo"><RouterLink to="/rider" class="tab"><span class="ico">🛵</span><span>配送台</span></RouterLink><RouterLink to="/rider/messages" class="tab" data-testid="tab-rider-messages"><span class="ico">💬</span><span>消息</span><i v-if="unread" class="dot-badge">{{ unread > 99 ? '99+' : unread }}</i></RouterLink></nav>
  <nav v-else class="tabbar">
    <RouterLink to="/" class="tab"><span class="ico">🏠</span><span>外卖</span></RouterLink>
    <RouterLink to="/cart" class="tab"><span class="ico">🛒</span><span>购物车</span></RouterLink>
    <RouterLink to="/orders" class="tab"><span class="ico">📋</span><span>订单</span></RouterLink>
    <RouterLink to="/messages" class="tab" data-testid="tab-messages"><span class="ico">💬</span><span>消息</span><i v-if="unread" class="dot-badge">{{ unread > 99 ? '99+' : unread }}</i></RouterLink>
    <RouterLink to="/profile" class="tab"><span class="ico">👤</span><span>我的</span></RouterLink>
  </nav>
</template>

<style scoped>
.brand-bar {
  position: sticky;
  top: 0;
  z-index: 30;
  background: #ffffff;
  border-bottom: 1px solid #eceef2;
  color: var(--text-primary);
}
.brand-bar.vibrant {
  background: linear-gradient(135deg, #ff7000 0%, #ff4500 55%, #ff2e00 100%);
  border-bottom-color: transparent;
  color: #ffffff;
  box-shadow: 0 4px 18px rgba(255, 69, 0, 0.22);
}
.brand-inner {
  max-width: 76rem;
  margin: 0 auto;
  padding: 0.6rem 1rem;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
}
.brand-left {
  display: flex;
  align-items: center;
  gap: 0.9rem;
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
  width: 2.35rem;
  height: 2.35rem;
  color: #ff4500;
  background: #ffd100;
  border-radius: 12px;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.14);
}
.brand-bar:not(.vibrant) .brand-logo {
  color: #fff;
  background: var(--brand-gradient);
}
.brand-text {
  display: flex;
  flex-direction: column;
}
.brand-text h1 {
  margin: 0;
  font-size: 1.05rem;
  line-height: 1.2;
  font-weight: 800;
  letter-spacing: -0.02em;
}
.brand-sub {
  font-size: 0.68rem;
  opacity: 0.88;
  margin-top: 1px;
}
.location-wrap {
  position: relative;
  min-width: 0;
  max-width: 19rem;
}
.location-pill {
  display: inline-flex;
  align-items: center;
  gap: 0.3rem;
  max-width: 100%;
  border: 1px solid rgba(255, 255, 255, 0.28);
  background: rgba(255, 255, 255, 0.16);
  color: #fff;
  border-radius: 999px;
  padding: 0.3rem 0.75rem;
  font-size: 0.8rem;
  font-weight: 600;
  cursor: pointer;
  backdrop-filter: blur(8px);
  transition: background 0.15s ease;
}
.location-pill:hover {
  background: rgba(255, 255, 255, 0.26);
}
.loc-text {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.loc-caret {
  font-size: 0.72rem;
  opacity: 0.9;
}
.location-menu {
  position: absolute;
  top: calc(100% + 0.45rem);
  left: 0;
  width: min(20rem, 84vw);
  background: #fff;
  color: var(--text-primary);
  border-radius: 14px;
  padding: 0.65rem;
  box-shadow: 0 12px 32px rgba(15, 23, 42, 0.18);
  border: 1px solid #eceef2;
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
  z-index: 50;
}
.location-menu-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0.2rem 0.4rem 0.45rem;
  font-size: 0.8rem;
  font-weight: 700;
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
  border-radius: 10px;
  padding: 0.5rem 0.6rem;
  text-align: left;
  font-size: 0.84rem;
  color: var(--text-primary);
  cursor: pointer;
}
.location-option:hover {
  background: #fff4ec;
}
.location-option.active {
  background: #fff1e6;
  color: #e64500;
  font-weight: 600;
}
.location-option em {
  font-style: normal;
  font-size: 0.7rem;
  background: #ff5500;
  color: #fff;
  border-radius: 999px;
  padding: 0.1rem 0.45rem;
  flex-shrink: 0;
}
.brand-actions {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  flex-shrink: 0;
}
.quick-pill {
  text-decoration: none;
  color: #fff;
  background: rgba(255, 255, 255, 0.18);
  border: 1px solid rgba(255, 255, 255, 0.26);
  border-radius: 999px;
  padding: 0.3rem 0.7rem;
  font-size: 0.78rem;
  font-weight: 600;
  transition: background 0.15s ease;
}
.quick-pill:hover {
  background: rgba(255, 255, 255, 0.28);
}
.nav-link.logout {
  border: 1px solid rgba(255, 255, 255, 0.35);
  background: #ffffff;
  color: #e64500;
  font-weight: 700;
  font-size: 0.82rem;
  border-radius: 999px;
  padding: 0.34rem 0.95rem;
  cursor: pointer;
  text-decoration: none;
  flex-shrink: 0;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.08);
  transition: transform 0.12s ease, background 0.15s ease;
}
.brand-bar:not(.vibrant) .nav-link.logout {
  border-color: #ffd8c2;
  background: #fff6f0;
}
.nav-link.logout:hover {
  transform: translateY(-1px);
}
.shell {
  max-width: 52rem;
  margin: 0 auto;
  padding: 1rem 1rem calc(4.9rem);
  min-height: calc(100vh - 6rem);
}
.shell.storefront {
  max-width: 76rem;
}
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
  box-shadow: 0 -4px 20px rgba(15, 23, 42, 0.06);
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
  gap: 2px;
  padding: 0.48rem 0 0.52rem;
  color: var(--text-secondary);
  text-decoration: none;
  font-size: 0.72rem;
  font-weight: 500;
  transition: color 0.15s ease;
}
.tab .ico {
  font-size: 1.22rem;
  line-height: 1;
}
.tab.router-link-exact-active {
  color: var(--brand-primary);
  font-weight: 700;
}
.tab.router-link-exact-active::after {
  content: '';
  position: absolute;
  top: 0;
  width: 1.6rem;
  height: 3px;
  border-radius: 0 0 4px 4px;
  background: var(--brand-gradient);
}
.dot-badge {
  position: absolute;
  top: 0.18rem;
  right: calc(50% - 1.35rem);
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
  .brand-sub, .quick-pill { display: none; }
  .location-wrap { max-width: 10.5rem; }
  .brand-text h1 { font-size: 0.94rem; }
  .tabbar { border-radius: 0; }
}
@media (max-width: 520px) {
  .location-wrap { display: none; }
}
</style>
