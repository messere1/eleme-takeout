<script setup>
// 顶部品牌栏：品牌链接、配送地址选择、快捷入口与登录/退出。
import { computed } from 'vue'
import { useLocation } from '@/composables/useLocation'

const props = defineProps({
  role: { type: String, default: '' },
  logged: { type: Boolean, default: false },
})

const emit = defineEmits(['logout'])

const {
  locations,
  currentLocation,
  locationPickerOpen,
  chooseLocation,
  togglePicker,
  closePicker,
} = useLocation()

const isStorefront = computed(() => !props.role || props.role === 'CUSTOMER')
const homePath = computed(() => ({
  MERCHANT: '/merchant',
  ADMIN: '/admin',
  RIDER: '/rider',
}[props.role] || '/'))
</script>

<template>
  <header class="brand-bar" :class="{ vibrant: isStorefront }">
    <div class="brand-inner">
      <div class="brand-left">
        <RouterLink :to="homePath" class="brand-title">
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
            @click="togglePicker"
          >
            <svg class="loc-svg" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" aria-hidden="true"><path d="M20 10c0 6-8 12-8 12s-8-6-8-12a8 8 0 0 1 16 0Z"/><circle cx="12" cy="10" r="3"/></svg>
            <span class="loc-text">{{ currentLocation }}</span>
            <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" aria-hidden="true"><path d="m6 9 6 6 6-6"/></svg>
          </button>
          <div v-if="locationPickerOpen" class="location-menu">
            <div class="location-menu-head">
              <span>选择配送地址</span>
              <button type="button" class="loc-close" aria-label="关闭" @click="closePicker">✕</button>
            </div>
            <button
              v-for="addr in locations"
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
        <RouterLink v-if="isStorefront && logged" to="/points" class="quick-pill">积分商城</RouterLink>
        <RouterLink v-if="isStorefront && logged" to="/coupons" class="quick-pill">红包卡券</RouterLink>
        <RouterLink v-if="isStorefront && logged" to="/wallet" class="quick-pill">钱包</RouterLink>
        <RouterLink v-if="role === 'MERCHANT'" to="/merchant/wallet" class="quick-pill">钱包</RouterLink>
        <RouterLink v-if="role === 'ADMIN'" to="/admin/wallet" class="quick-pill">钱包</RouterLink>
        <button v-if="logged" class="nav-link logout" @click="emit('logout')">退出登录</button>
        <RouterLink v-else to="/login" class="nav-link logout">登录 / 注册</RouterLink>
      </div>
    </div>
  </header>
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
.brand-bar:not(.vibrant) .quick-pill {
  color: #e04600;
  background: #fff5ee;
  border-color: #ffd8c2;
  font-weight: 600;
}
.brand-bar:not(.vibrant) .quick-pill:hover {
  background: #ffece0;
}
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
@media (max-width: 720px) {
  .quick-pill { display: none; }
  .brand-inner {
    flex-wrap: wrap;
    padding: 0.52rem 0.75rem;
    gap: 0.45rem 0.6rem;
  }
  .brand-left {
    display: contents;
  }
  .brand-title {
    order: 1;
  }
  .brand-actions {
    order: 2;
    margin-left: auto;
  }
  .location-wrap {
    order: 3;
    flex: 1 0 100%;
    max-width: 100%;
  }
  .location-pill {
    width: 100%;
    justify-content: flex-start;
    padding: 0.26rem 0.65rem;
    font-size: 0.78rem;
  }
  .loc-text {
    flex: 1;
    text-align: left;
  }
  .brand-logo {
    width: 1.95rem;
    height: 1.95rem;
    border-radius: 8px;
  }
  .brand-text h1 { font-size: 0.95rem; }
  .nav-link.logout {
    font-size: 0.78rem;
    padding: 0.26rem 0.78rem;
  }
}
</style>
