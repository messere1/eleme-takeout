// 登录态监听 composable：供 App 导航栏与底部栏同步当前角色与登录状态。
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { session } from '@/utils/session'

export function useUnreadCount() {
  const logged = ref(false)
  const role = ref('')
  const unread = ref(0)

  function refreshSession() {
    const auth = session.load()
    logged.value = Boolean(auth)
    role.value = auth?.role || ''
    return auth
  }

  async function refreshUnread() {
    unread.value = 0
  }

  function onAuthChange() {
    refreshSession()
  }

  onMounted(() => {
    refreshSession()
    window.addEventListener('auth-change', onAuthChange)
  })

  onBeforeUnmount(() => {
    window.removeEventListener('auth-change', onAuthChange)
  })

  return { logged, role, unread, refreshSession, refreshUnread }
}
