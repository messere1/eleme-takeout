<script setup>
// 聊天室页面：路由 /messages/:id（顾客）、/merchant/messages/:id、/rider/messages/:id 共用。
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import ChatWindow from '@/components/ChatWindow.vue'
import { session } from '@/utils/session'

const route = useRoute()
const auth = session.load()
const role = auth?.role || 'CUSTOMER'

const conversationId = computed(() => String(route.params.id))
const backTo = computed(() => {
  if (role === 'MERCHANT') return '/merchant/messages'
  if (role === 'RIDER') return '/rider/messages'
  return '/messages'
})
</script>

<template>
  <ChatWindow
    :key="conversationId"
    :conversation-id="conversationId"
    :role="role"
    :back-to="backTo"
  />
</template>
