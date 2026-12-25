<script setup>
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import AppHeader from '@/components/AppHeader.vue'
import AppTabbar from '@/components/AppTabbar.vue'
import { useUnreadCount } from '@/composables/useUnreadCount'
import { session } from '@/utils/session'

const router = useRouter()
// 登录态 + 未读数轮询集中在 composable，App 只负责壳层布局。
const { logged, role, unread } = useUnreadCount()
const isStorefront = computed(() => !role.value || role.value === 'CUSTOMER')

function logout() {
  session.clear()
  router.push('/')
}
</script>

<template>
  <AppHeader :role="role" :logged="logged" @logout="logout" />

  <main class="shell" :class="{ storefront: isStorefront }">
    <RouterView />
    <footer v-if="isStorefront" class="site-footer">
      <div class="footer-badges">
        <span>天大校园严选</span>
        <span>全流程订单追踪</span>
        <span>虚拟钱包 &amp; VIP 授信</span>
        <span>积分抵现与好礼兑换</span>
      </div>
      <p class="footer-copy">轻量级外卖服务平台 V2.0 · 天津大学软件工程综合实践</p>
    </footer>
  </main>

  <AppTabbar :role="role" :unread="unread" />
</template>

<style scoped>
.shell {
  max-width: 68rem;
  margin: 0 auto;
  padding: 1.1rem 1rem calc(4.9rem);
  min-height: calc(100vh - 6rem);
}
.shell.storefront { max-width: 76rem; }
.site-footer {
  margin-top: 2.2rem;
  padding: 1.15rem 1rem 0.5rem;
  border-top: 1px solid var(--border-line);
  text-align: center;
  color: var(--text-muted);
}
.footer-badges {
  display: flex;
  justify-content: center;
  flex-wrap: wrap;
  gap: 0.5rem;
  margin-bottom: 0.45rem;
}
.footer-badges span {
  font-size: 0.75rem;
  color: var(--text-secondary);
  background: #ffffff;
  border: 1px solid var(--border-soft);
  padding: 0.2rem 0.65rem;
  border-radius: 999px;
}
.footer-copy {
  margin: 0;
  font-size: 0.76rem;
}
@media (max-width: 720px) {
  .shell {
    padding: 0.65rem 0.65rem calc(4.7rem + env(safe-area-inset-bottom, 0px));
  }
}
</style>
