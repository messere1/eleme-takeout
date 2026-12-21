// 结算页业务状态 composable：订单/钱包/积分加载、报价、钱包支付、确认收货与报价倒计时。
// 视图只负责渲染与事件绑定，状态机与请求编排集中在这里。
import { computed, onMounted, ref } from 'vue'
import { getOrder } from '@/api/order'
import { describeError } from '@/api/v2/client'
import { getMyPoints } from '@/api/v2/points'
import { confirmReceipt, createQuote, payWithWallet } from '@/api/v2/settlement'
import { getMyWallet } from '@/api/v2/wallet'
import { secondsUntil, useNow } from '@/composables/useNow'
import { formatDuration } from '@/utils/format'

export function useSettlement(orderId) {
  const order = ref(null)
  const loadError = ref('')
  const wallet = ref(null)
  const points = ref(null)

  const pointsToUse = ref('')
  const quoting = ref(false)
  const quote = ref(null)
  const quoteError = ref('')
  const { now } = useNow(1000)

  const paying = ref(false)
  const payError = ref('')
  const payment = ref(null)

  const confirming = ref(false)
  const confirmError = ref('')
  const confirmed = ref(null)

  const settlementMode = computed(() => order.value?.settlementMode || 'LEGACY')
  const walletPayable = computed(() => settlementMode.value === 'WALLET')

  const quoteRemaining = computed(() => secondsUntil(quote.value?.expiresAt, now.value))
  const quoteValid = computed(
    () => Boolean(quote.value) && quoteRemaining.value !== null && quoteRemaining.value > 0,
  )
  const countdown = computed(() => (
    quoteRemaining.value === null ? '' : formatDuration(quoteRemaining.value)
  ))

  const availablePoints = computed(() => Number(points.value?.availablePoints || 0))
  const availableAmount = computed(() => (wallet.value ? Number(wallet.value.availableAmount) : null))

  const pointsHint = computed(() => {
    if (!points.value) return ''
    return `可用积分 ${availablePoints.value}`
  })

  const pointsBlockedReason = computed(() => {
    const raw = String(pointsToUse.value).trim()
    if (!raw) return ''
    if (!/^\d+$/.test(raw)) return '积分必须是非负整数'
    if (Number(raw) > availablePoints.value) return `积分不能超过可用积分 ${availablePoints.value}`
    return ''
  })

  const canQuote = computed(() => !quoting.value && !pointsBlockedReason.value)

  onMounted(async () => {
    try {
      order.value = await getOrder(orderId)
    } catch (error) {
      loadError.value = describeError(error)
    }
    // 钱包/积分拿不到不应阻塞订单展示，仅隐藏「余额不足」等辅助信息。
    wallet.value = await getMyWallet().catch(() => null)
    points.value = await getMyPoints().catch(() => null)
  })

  async function fetchQuote() {
    if (!canQuote.value || !walletPayable.value) return
    quoteError.value = ''
    payment.value = null
    payError.value = ''
    quoting.value = true
    try {
      quote.value = await createQuote(orderId, {
        pointsToUse: Number(String(pointsToUse.value).trim() || 0),
      })
    } catch (error) {
      quote.value = null
      quoteError.value = describeError(error)
    } finally {
      quoting.value = false
    }
  }

  async function pay() {
    if (paying.value || !quoteValid.value || payment.value) return
    paying.value = true
    payError.value = ''
    try {
      payment.value = await payWithWallet(orderId, { quoteId: quote.value.quoteId })
      // 支付响应只保证金额与时间；订单状态以服务端再查为准，避免覆盖成 undefined。
      try {
        order.value = await getOrder(orderId)
      } catch {
        /* 忽略：支付结果已拿到，订单号展示仍可用 */
      }
    } catch (error) {
      payError.value = describeError(error)
      // 报价失效时清掉，避免用户继续点击已失效的应付金额。
      if (error?.code === 'QUOTE_EXPIRED') {
        quote.value = null
        quoteError.value = '报价已过期，请重新报价'
      }
    } finally {
      paying.value = false
    }
  }

  async function confirm() {
    if (confirming.value) return
    confirming.value = true
    confirmError.value = ''
    try {
      confirmed.value = await confirmReceipt(orderId)
      order.value = { ...order.value, status: confirmed.value.status }
    } catch (error) {
      confirmError.value = describeError(error)
    } finally {
      confirming.value = false
    }
  }

  return {
    order,
    loadError,
    wallet,
    points,
    pointsToUse,
    quoting,
    quote,
    quoteError,
    paying,
    payError,
    payment,
    confirming,
    confirmError,
    confirmed,
    settlementMode,
    walletPayable,
    quoteRemaining,
    quoteValid,
    countdown,
    availablePoints,
    availableAmount,
    pointsHint,
    pointsBlockedReason,
    canQuote,
    fetchQuote,
    pay,
    confirm,
  }
}
