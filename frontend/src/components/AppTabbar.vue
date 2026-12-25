<script setup>
import { chatEnabled } from '@/domain/chat'
// 底部导航：按角色用配置表渲染（策略/配置驱动），新增角色只需登记一份布局。
import { computed } from 'vue'
import AppTabIcon from '@/components/AppTabIcon.vue'

const props = defineProps({
  role: { type: String, default: '' },
  unread: { type: Number, default: 0 },
})

const CUSTOMER_TABS = [
  { to: '/', icon: 'home', label: '首页' },
  { to: '/cart', icon: 'cart', label: '购物车' },
  { to: '/orders', icon: 'orders', label: '订单' },
  { to: '/messages', icon: 'messages', label: '消息', testid: 'tab-messages', usesUnread: true },
  { to: '/profile', icon: 'profile', label: '我的' },
]

const MERCHANT_TABS = [
  { to: '/merchant', icon: 'shop', label: '店铺' },
  { to: '/merchant/products', icon: 'products', label: '商品管理' },
  { to: '/merchant/orders', icon: 'orders', label: '订单管理' },
  { to: '/merchant/refunds', icon: 'refunds', label: '退款', testid: 'tab-merchant-refunds' },
  { to: '/merchant/messages', icon: 'messages', label: '消息', testid: 'tab-merchant-messages', usesUnread: true },
  { to: '/merchant/profile', icon: 'profile', label: '我的' },
]

const RIDER_TABS = [
  { to: '/rider', icon: 'rider', label: '配送台' },
  { to: '/rider/messages', icon: 'messages', label: '消息', testid: 'tab-rider-messages', usesUnread: true },
]

const ROLE_LAYOUTS = {
  MERCHANT: { className: 'merchant', tabs: MERCHANT_TABS },
  ADMIN: { className: 'single', tabs: [{ to: '/admin', icon: 'admin', label: '系统管理' }] },
  RIDER: { className: '', tabs: RIDER_TABS },
  CUSTOMER: { className: '', tabs: CUSTOMER_TABS },
}

const layout = computed(() => {
  const layout = ROLE_LAYOUTS[props.role] || ROLE_LAYOUTS.CUSTOMER
  return { ...layout, tabs: layout.tabs.filter(tab => chatEnabled || !tab.usesUnread) }
})
const badgeText = computed(() => (props.unread > 99 ? '99+' : String(props.unread)))
</script>

<template>
  <nav class="tabbar" :class="layout.className">
    <RouterLink
      v-for="tab in layout.tabs"
      :key="tab.to"
      :to="tab.to"
      class="tab"
      :data-testid="tab.testid"
    >
      <AppTabIcon :name="tab.icon" />
      <span>{{ tab.label }}</span>
      <i v-if="tab.usesUnread && unread" class="dot-badge">{{ badgeText }}</i>
    </RouterLink>
  </nav>
</template>

<style scoped>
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
  grid-auto-flow: column;
  grid-auto-columns: minmax(0, 1fr);
  z-index: 20;
  padding-bottom: env(safe-area-inset-bottom);
  border-radius: 16px 16px 0 0;
}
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
  .tabbar { border-radius: 0; }
}
</style>
