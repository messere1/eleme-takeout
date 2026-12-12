<script setup>
// 会话列表：顾客/商家/骑手共用，按角色过滤（mock 侧按 peerRole 过滤）。
import { onMounted, ref } from 'vue'
import { describeError } from '@/api/v2/client'
import { listConversations } from '@/api/v2/chat'

const props = defineProps({
  role: { type: String, default: 'CUSTOMER' },
  basePath: { type: String, default: '/messages' },
})

const items = ref([])
const loading = ref(true)
const error = ref('')

const AVATAR = { MERCHANT: '🏪', RIDER: '🛵', CUSTOMER: '🙋' }

async function load() {
  loading.value = true
  error.value = ''
  try {
    const data = await listConversations(props.role)
    items.value = data?.items || []
  } catch (e) {
    error.value = describeError(e)
  } finally {
    loading.value = false
  }
}

onMounted(load)

function fmtTime(value) {
  if (!value) return ''
  const d = new Date(value)
  const now = new Date()
  if (d.toDateString() === now.toDateString()) {
    return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
  }
  return `${d.getMonth() + 1}/${d.getDate()}`
}

function roleText(c) {
  return c.peerRole === 'RIDER' ? '骑手' : '商家'
}
</script>

<template>
  <section class="conv-list" data-testid="conv-list">
    <p v-if="loading" class="muted">会话加载中…</p>
    <p v-else-if="error" class="error" data-testid="conv-error">{{ error }}</p>
    <p v-else-if="!items.length" class="empty" data-testid="conv-empty">
      还没有会话。到订单详情里点「联系商家」或「联系骑手」即可开始聊天。
    </p>

    <RouterLink
      v-for="c in items"
      :key="c.id"
      :to="`${basePath}/${c.id}`"
      class="conv"
      :data-testid="`conv-${c.id}`"
    >
      <span class="avatar">{{ AVATAR[c.peerRole] || '💬' }}</span>
      <span class="mid">
        <span class="top">
          <b>{{ c.peerName }}</b>
          <i>{{ fmtTime(c.lastAt) }}</i>
        </span>
        <span class="preview">
          <em class="role">{{ roleText(c) }}</em>
          {{ c.lastMessage }}
        </span>
      </span>
      <span v-if="c.unread" class="badge" :data-testid="`conv-unread-${c.id}`">{{ c.unread }}</span>
    </RouterLink>
  </section>
</template>

<style scoped>
.conv-list {
  display: flex;
  flex-direction: column;
  gap: 0.55rem;
}
.conv {
  display: flex;
  align-items: center;
  gap: 0.8rem;
  padding: 0.85rem 1rem;
  border-radius: 14px;
  background: #fff;
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.05);
  text-decoration: none;
  color: inherit;
  transition: transform 0.15s ease, box-shadow 0.15s ease;
}
.conv:hover {
  transform: translateY(-1px);
  box-shadow: 0 8px 22px rgba(255, 90, 31, 0.12);
}
.avatar {
  width: 2.7rem;
  height: 2.7rem;
  border-radius: 50%;
  display: grid;
  place-items: center;
  font-size: 1.35rem;
  background: #fff3ed;
  flex-shrink: 0;
}
.mid {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
}
.top {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  gap: 0.5rem;
}
.top b {
  font-size: 0.95rem;
  color: #222;
}
.top i {
  font-style: normal;
  font-size: 0.72rem;
  color: #b0b0b0;
  flex-shrink: 0;
}
.preview {
  font-size: 0.82rem;
  color: #8a8a8a;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.role {
  font-style: normal;
  font-size: 0.68rem;
  color: #ff6a00;
  background: #fff3ed;
  border-radius: 6px;
  padding: 0.05rem 0.35rem;
  margin-right: 0.3rem;
}
.badge {
  min-width: 1.3rem;
  height: 1.3rem;
  padding: 0 0.35rem;
  border-radius: 999px;
  background: #ff4d1f;
  color: #fff;
  font-size: 0.72rem;
  display: grid;
  place-items: center;
  flex-shrink: 0;
}
.empty,
.muted {
  color: #9a9a9a;
  font-size: 0.86rem;
  background: #fff;
  border-radius: 14px;
  padding: 1.2rem;
  text-align: center;
}
.error {
  color: #c0392b;
  font-size: 0.86rem;
}
</style>
