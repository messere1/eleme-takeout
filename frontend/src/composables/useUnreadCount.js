import { chatEnabled } from '@/domain/chat'
// 未读消息数 composable：登录态变化/定时轮询时刷新，App 导航徽标使用。
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { getUnreadCount } from '@/api/v2/chat'
import { session } from '@/utils/session'

export function useUnreadCount({ intervalMs = 15000 } = {}) {
  const logged = ref(false)
  const role = ref('')
  const unread = ref(0)
  let timer = null

  function refreshSession() {
    const auth = session.load()
    logged.value = Boolean(auth)
    role.value = auth?.role || ''
    return auth
  }

  async function refreshUnread() {
    if (!chatEnabled || !logged.value) {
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

  function onAuthChange() {
    refreshSession()
    refreshUnread()
  }

  onMounted(() => {
    refreshSession()
    refreshUnread()
    if (chatEnabled) timer = setInterval(refreshUnread, intervalMs)
    window.addEventListener('auth-change', onAuthChange)
  })

  onBeforeUnmount(() => {
    if (timer) clearInterval(timer)
    timer = null
    window.removeEventListener('auth-change', onAuthChange)
  })

  return { logged, role, unread, refreshSession, refreshUnread }
}
