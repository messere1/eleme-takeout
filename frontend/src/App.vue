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
@media (max-width: 720px) {
  .shell {
    padding: 0.65rem 0.65rem calc(4.7rem + env(safe-area-inset-bottom, 0px));
  }
}
</style>
