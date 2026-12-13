<script setup>
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { session } from '@/utils/session'
import { getUnreadCount } from '@/api/v2/chat'

const router = useRouter()
const logged = ref(false)
const role = ref('')
const unread = ref(0)
let unreadTimer = null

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
  <header class="brand-bar">
    <div class="brand-inner">
      <RouterLink :to="role === 'MERCHANT' ? '/merchant' : role === 'ADMIN' ? '/admin' : role === 'RIDER' ? '/rider' : '/'" class="brand-title">
        <span class="brand-logo" aria-hidden="true">
          <svg width="23" height="23" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><path d="M3 12h18a9 9 0 0 1-18 0ZM9 21h6M9 8c-2-2 2-2 0-4m6 4c-2-2 2-2 0-4"/></svg>
        </span>
        <span class="brand-text">
          <h1>轻量级外卖服务平台</h1>
        </span>
      </RouterLink>
      <button v-if="logged" class="nav-link logout" @click="logout">退出</button>
      <RouterLink v-else to="/login" class="nav-link logout">登录</RouterLink>
    </div>
  </header>

  <main class="shell" :class="{ storefront: !role || role === 'CUSTOMER' }">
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
    <RouterLink to="/" class="tab"><span class="ico">🏠</span><span>首页</span></RouterLink>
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
  background: #fffaf5;
  border-bottom: 1px solid #ebded4;
  color: #38271f;
}
.brand-inner {
  max-width: 72rem;
  margin: 0 auto;
  padding: 0.7rem 1rem;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 1rem;
}
.brand-title {
  display: flex;
  align-items: center;
  gap: 0.6rem;
  text-decoration: none;
  color: inherit;
}
.brand-logo {
  display: grid;
  place-items: center;
  flex-shrink: 0;
  width: 2.55rem;
  height: 2.55rem;
  color: #fff;
  background: #a73b20;
  border-radius: 12px;
}
.brand-text {
  display: flex;
  flex-direction: column;
}
.brand-text h1 {
  margin: 0;
  font-size: 1.15rem;
  line-height: 1.2;
}
.nav-link.logout {
  border: 1px solid #ecd4c7;
  background: rgba(255, 255, 255, 0.92);
  color: #b34700;
  font-weight: 600;
  font-size: 0.9rem;
  border-radius: 999px;
  padding: 0.35rem 1rem;
  cursor: pointer;
  text-decoration: none;
  flex-shrink: 0;
}
.shell {
  max-width: 48rem;
  margin: 0 auto;
  padding: 1rem 1rem calc(4.6rem);
  min-height: calc(100vh - 7rem);
}
.shell.storefront { max-width: 72rem; }
.tabbar {
  position: fixed;
  left: 50%;
  transform: translateX(-50%);
  bottom: 0;
  width: 100%;
  max-width: 44rem;
  background: #fff;
  border-top: 1px solid #f0f0f0;
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  z-index: 20;
  padding-bottom: env(safe-area-inset-bottom);
}
.tabbar.merchant { grid-template-columns: repeat(6, 1fr); }
.tabbar.single { grid-template-columns: 1fr; }
.tabbar.duo { grid-template-columns: repeat(2, 1fr); }
.tab { position: relative; }
.dot-badge {
  position: absolute;
  top: 0.15rem;
  right: calc(50% - 1.35rem);
  min-width: 1.05rem;
  height: 1.05rem;
  padding: 0 0.25rem;
  border-radius: 999px;
  background: #ff3b30;
  color: #fff;
  font-size: 0.6rem;
  font-style: normal;
  display: grid;
  place-items: center;
}
.tab {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
  padding: 0.5rem 0 0.55rem;
  color: #665b54;
  text-decoration: none;
  font-size: 0.7rem;
}
.tab .ico {
  font-size: 1.2rem;
  line-height: 1;
}
.tab.router-link-exact-active {
  color: #a83e21;
  font-weight: 600;
}
</style>
