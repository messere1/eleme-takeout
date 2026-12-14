// 秒级时钟 composable：倒计时类页面共用，自动清理定时器。
// 测试环境不启动轮询，避免测试受定时器影响。
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { formatDuration } from '@/utils/format'

export function useNow(intervalMs = 1000) {
  const now = ref(Date.now())
  let timer = null

  function tick() {
    now.value = Date.now()
  }

  onMounted(() => {
    if (import.meta.env.MODE === 'test') return
    timer = setInterval(tick, intervalMs)
  })

  onBeforeUnmount(() => {
    if (timer) clearInterval(timer)
    timer = null
  })

  return { now, tick }
}

/** 距截止时间剩余的整秒数；无截止时间返回 null，非法时间返回 null。 */
export function secondsUntil(deadline, now = Date.now()) {
  if (!deadline) return null
  const target = new Date(deadline).getTime()
  if (Number.isNaN(target)) return null
  return Math.max(0, Math.floor((target - now) / 1000))
}

/** 支付倒计时展示文案（mm:ss）；无截止时间或非法时间返回空串。 */
export function countdownText(deadline, now = Date.now()) {
  const remain = secondsUntil(deadline, now)
  return remain === null ? '' : formatDuration(remain)
}
