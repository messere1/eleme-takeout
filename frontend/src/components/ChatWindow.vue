<script setup>
// QQ 风格聊天窗口：气泡、时间、快捷短语、2 秒轮询增量拉取、自动滚动到底部。
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { describeError } from '@/api/v2/client'
import {
  getConversation,
  listMessages,
  markConversationRead,
  sendMessage,
} from '@/api/v2/chat'

const props = defineProps({
  conversationId: { type: String, required: true },
  role: { type: String, default: 'CUSTOMER' },
  backTo: { type: String, default: '/messages' },
})

const router = useRouter()
const conv = ref(null)
const messages = ref([])
const draft = ref('')
const error = ref('')
const sending = ref(false)
const box = ref(null)
let timer = null

const QUICK = computed(() => {
  if (props.role === 'CUSTOMER') {
    return ['我的餐做好了吗？', '麻烦放门口，谢谢', '少放辣，谢谢', '辛苦了，路上注意安全']
  }
  if (props.role === 'RIDER') {
    return ['好的，马上送到', '已放门口，请查收', '还有 5 分钟到', '抱歉路上有点堵']
  }
  return ['马上为您处理', '餐品已在制作中', '已经备注给后厨了', '实在抱歉，这就帮您催一下']
})

const peerRoleText = computed(() => (conv.value?.peerRole === 'RIDER' ? '骑手' : '商家'))
const isMine = (m) => m.senderRole === props.role

function fmtTime(value) {
  if (!value) return ''
  const d = new Date(value)
  return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
}

async function scrollToBottom() {
  await nextTick()
  const el = box.value
  if (el) el.scrollTop = el.scrollHeight
}

async function loadConversation() {
  try {
    conv.value = await getConversation(props.conversationId)
  } catch (e) {
    error.value = describeError(e)
  }
}

async function loadMessages(afterId) {
  try {
    const data = await listMessages(props.conversationId, afterId ? { afterId } : {})
    const list = data?.items || []
    if (afterId) {
      if (list.length) messages.value = [...messages.value, ...list]
    } else {
      messages.value = list
    }
    await scrollToBottom()
  } catch (e) {
    error.value = describeError(e)
  }
}

async function send(text) {
  const content = String(text ?? draft.value).trim()
  if (!content || sending.value) return
  sending.value = true
  error.value = ''
  try {
    const msg = await sendMessage(props.conversationId, content, props.role)
    messages.value = [...messages.value, msg]
    draft.value = ''
    await scrollToBottom()
  } catch (e) {
    error.value = describeError(e)
  } finally {
    sending.value = false
  }
}

async function poll() {
  const last = messages.value[messages.value.length - 1]
  await loadMessages(last?.id)
  if (document.visibilityState === 'visible') {
    markConversationRead(props.conversationId).catch(() => {})
  }
}

onMounted(async () => {
  await Promise.all([loadConversation(), loadMessages()])
  markConversationRead(props.conversationId).catch(() => {})
  timer = setInterval(poll, 2000)
})

onBeforeUnmount(() => {
  if (timer) clearInterval(timer)
})

watch(
  () => props.conversationId,
  async () => {
    messages.value = []
    error.value = ''
    await Promise.all([loadConversation(), loadMessages()])
    markConversationRead(props.conversationId).catch(() => {})
    await scrollToBottom()
  },
)
</script>

<template>
  <section class="chat-page">
    <header class="chat-head">
      <button class="back" data-testid="chat-back" @click="router.push(backTo)">←</button>
      <div class="who">
        <p class="name" data-testid="chat-peer">{{ conv?.peerName || '会话' }}</p>
        <p class="sub">
          <span class="dot" :class="{ on: conv?.online }" />
          {{ conv?.online ? '在线' : '离线' }} · {{ peerRoleText }}（同一{{ conv?.peerRole === 'RIDER' ? '骑手' : '商家' }}共用一个会话）
          <RouterLink
            v-if="conv?.orderId"
            :to="`/orders/${conv.orderId}`"
            class="order-link"
            data-testid="chat-order-link"
          >最近订单 {{ conv.orderNo || conv.orderId }}</RouterLink>
        </p>
      </div>
    </header>

    <div ref="box" class="chat-body" data-testid="chat-body">
      <p v-if="!messages.length" class="empty">还没有消息，打个招呼吧 👋</p>
      <div
        v-for="m in messages"
        :key="m.id"
        class="row"
        :class="{ mine: isMine(m) }"
        :data-testid="`chat-msg-${m.id}`"
      >
        <span class="avatar">{{ isMine(m) ? '🙋' : (conv?.peerRole === 'RIDER' ? '🛵' : '🏪') }}</span>
        <div class="bubble-wrap">
          <p v-if="!isMine(m)" class="sender">{{ m.senderName }}</p>
          <div class="bubble">{{ m.content }}</div>
          <p class="time">{{ fmtTime(m.createdAt) }}</p>
        </div>
      </div>
    </div>

    <p v-if="error" class="error" data-testid="chat-error">{{ error }}</p>

    <div class="quick">
      <button
        v-for="q in QUICK"
        :key="q"
        class="chip"
        :disabled="sending"
        @click="send(q)"
      >{{ q }}</button>
    </div>

    <form class="composer" @submit.prevent="send()">
      <input
        v-model="draft"
        data-testid="chat-input"
        placeholder="输入消息，回车发送…"
        maxlength="500"
        autocomplete="off"
      />
      <button
        type="submit"
        class="send"
        :disabled="!draft.trim() || sending"
        data-testid="chat-send"
      >{{ sending ? '发送中…' : '发送' }}</button>
    </form>
  </section>
</template>

<style scoped>
.chat-page {
  max-width: 46rem;
  margin: 1rem auto 1.5rem;
  background: #f7f7f7;
  border-radius: 18px;
  box-shadow: 0 8px 30px rgba(0, 0, 0, 0.07);
  display: flex;
  flex-direction: column;
  height: calc(100vh - 9.5rem);
  min-height: 26rem;
  overflow: hidden;
}
.chat-head {
  display: flex;
  align-items: center;
  gap: 0.7rem;
  padding: 0.8rem 1rem;
  background: #fff;
  border-bottom: 1px solid #f0f0f0;
}
.back {
  border: 0;
  background: #f5f5f5;
  width: 2rem;
  height: 2rem;
  border-radius: 50%;
  cursor: pointer;
  font-size: 1rem;
  color: #555;
}
.who {
  display: flex;
  flex-direction: column;
  gap: 0.15rem;
  min-width: 0;
}
.name {
  margin: 0;
  font-weight: 700;
  font-size: 1rem;
  color: #222;
}
.sub {
  margin: 0;
  font-size: 0.74rem;
  color: #9a9a9a;
  display: flex;
  align-items: center;
  gap: 0.4rem;
  flex-wrap: wrap;
}
.dot {
  width: 0.45rem;
  height: 0.45rem;
  border-radius: 50%;
  background: #c9c9c9;
  display: inline-block;
}
.dot.on {
  background: #3bb273;
}
.order-link {
  color: #ff6a00;
  text-decoration: none;
}
.chat-body {
  flex: 1;
  overflow-y: auto;
  padding: 1rem;
  display: flex;
  flex-direction: column;
  gap: 0.7rem;
}
.row {
  display: flex;
  gap: 0.5rem;
  align-items: flex-start;
  max-width: 82%;
}
.row.mine {
  align-self: flex-end;
  flex-direction: row-reverse;
}
.avatar {
  width: 2.1rem;
  height: 2.1rem;
  border-radius: 50%;
  background: #fff;
  display: grid;
  place-items: center;
  font-size: 1.05rem;
  flex-shrink: 0;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.06);
}
.bubble-wrap {
  display: flex;
  flex-direction: column;
  gap: 0.2rem;
  min-width: 0;
}
.sender {
  margin: 0;
  font-size: 0.7rem;
  color: #a5a5a5;
}
.bubble {
  padding: 0.55rem 0.8rem;
  border-radius: 14px 14px 14px 4px;
  background: #fff;
  color: #333;
  font-size: 0.9rem;
  line-height: 1.45;
  word-break: break-word;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.04);
}
.row.mine .bubble {
  background: linear-gradient(135deg, #ff7a2f, #ff4d1f);
  color: #fff;
  border-radius: 14px 14px 4px 14px;
}
.time {
  margin: 0;
  font-size: 0.66rem;
  color: #b5b5b5;
  align-self: flex-end;
}
.empty {
  margin: auto;
  color: #9a9a9a;
  font-size: 0.86rem;
}
.error {
  margin: 0;
  padding: 0 1rem 0.4rem;
  color: #c0392b;
  font-size: 0.8rem;
}
.quick {
  display: flex;
  gap: 0.45rem;
  padding: 0.5rem 0.8rem;
  overflow-x: auto;
  background: #fff;
  border-top: 1px solid #f2f2f2;
}
.chip {
  flex-shrink: 0;
  border: 1px solid #ffe0d0;
  background: #fff7f2;
  color: #ff5a1f;
  border-radius: 999px;
  padding: 0.28rem 0.7rem;
  font-size: 0.76rem;
  cursor: pointer;
  white-space: nowrap;
}
.chip:hover {
  background: #ffefe6;
}
.composer {
  display: flex;
  gap: 0.6rem;
  padding: 0.7rem 0.8rem 0.9rem;
  background: #fff;
}
.composer input {
  flex: 1;
  border: 1px solid #eee;
  background: #f7f7f7;
  border-radius: 999px;
  padding: 0.6rem 1rem;
  font-size: 0.9rem;
  outline: none;
}
.composer input:focus {
  border-color: #ffb08a;
  background: #fff;
}
.send {
  border: 0;
  border-radius: 999px;
  padding: 0.55rem 1.3rem;
  color: #fff;
  font-weight: 600;
  background: var(--brand-gradient);
  cursor: pointer;
}
.send:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
@media (max-width: 640px) {
  .chat-page {
    margin: 0;
    border-radius: 0;
    height: calc(100vh - 8rem);
  }
}
</style>
