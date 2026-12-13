<script setup>
// 消息中心：按登录角色展示会话列表（顾客 / 商家 / 骑手共用一个页面）。
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import ConversationList from '@/components/ConversationList.vue'
import { session } from '@/utils/session'

const router = useRouter()
const auth = session.load()
const role = auth?.role || 'CUSTOMER'

const basePath = computed(() => {
  if (role === 'MERCHANT') return '/merchant/messages'
  if (role === 'RIDER') return '/rider/messages'
  return '/messages'
})
const backTo = computed(() => {
  if (role === 'MERCHANT') return '/merchant/profile'
  if (role === 'RIDER') return '/rider'
  return '/profile'
})

const title = computed(() => (role === 'CUSTOMER' ? '消息' : '消息中心'))
</script>

<template>
  <section class="messages-page">
    <button class="back" data-testid="messages-back" @click="router.push(backTo)">← 返回</button>
    <header class="head">
      <h2>{{ title }}</h2>
      <p class="hint">可在此联系商家或骑手，消息将自动同步。</p>
    </header>
    <ConversationList :role="role" :base-path="basePath" />
  </section>
</template>

<style scoped>
.messages-page {
  max-width: 44rem;
  margin: 0.5rem auto 2rem;
  background: #ffffff;
  border-radius: 16px;
  border: 1px solid var(--border-soft);
  box-shadow: var(--shadow-card);
  padding: 1.35rem 1.4rem;
  display: flex;
  flex-direction: column;
  gap: 0.85rem;
}
.back {
  align-self: flex-start;
  border: 0;
  background: transparent;
  color: #888;
  cursor: pointer;
  padding: 0;
  font-size: 0.85rem;
}
.head h2 {
  margin: 0;
}
.hint {
  margin: 0.25rem 0 0;
  color: #9a9a9a;
  font-size: 0.8rem;
}
</style>
