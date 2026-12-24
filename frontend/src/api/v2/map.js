import { get, httpV2, post } from './client'
import { session } from '@/utils/session'

// 示意配送地图（DeliveryMap.vue 使用）
export function getOrderMap(orderId) {
  return get(`/orders/${orderId}/map`)
}

export function listMapShops(params = {}) {
  return get('/map/shops', params)
}

export function getShopMapLocation(shopId) {
  return get(`/map/shops/${shopId}`)
}

export function getMerchantShopLocation() {
  return get('/map/merchant/shop')
}

export function updateMerchantShopLocation(body) {
  return httpV2.put('/map/merchant/shop', body)
}

export function getMyMapLocation() {
  return get('/map/users/me')
}

export function updateMyMapLocation(body) {
  return httpV2.put('/map/users/me', body)
}

export function reportRiderLocation(body) {
  return post('/map/rider/location', body)
}

export function simulateRiderMove(orderId, progressPercent = null) {
  const body = progressPercent == null ? {} : { progressPercent }
  return post(`/map/rider/orders/${orderId}/simulate`, body)
}

export function getOrderTracking(orderId) {
  return get(`/map/orders/${orderId}/tracking`)
}

/**
 * 订阅订单配送实时定位：优先使用携带 Authorization 请求头的 fetch SSE 流，
 * 流中断或浏览器不支持时自动回退为 4 秒短轮询，返回清理函数。
 */
export function subscribeOrderTracking(orderId, { onUpdate, onModeChange, onError, pollMs = 4000 } = {}) {
  let stopped = false
  let controller = null
  let pollTimer = null

  const startPolling = () => {
    if (stopped || pollTimer) return
    onModeChange?.('poll')
    const tick = async () => {
      if (stopped) return
      try {
        const data = await getOrderTracking(orderId)
        if (!stopped && data) onUpdate?.(data)
      } catch (err) {
        if (!stopped) onError?.(err)
      }
      if (!stopped) {
        pollTimer = setTimeout(tick, pollMs)
      }
    }
    pollTimer = setTimeout(tick, pollMs)
  }

  const startStream = async () => {
    if (stopped) return
    const token = session.token
    if (typeof fetch !== 'function' || typeof ReadableStream === 'undefined' || !token) {
      startPolling()
      return
    }
    controller = new AbortController()
    const base = `${import.meta.env.BASE_URL}api/v2`
    try {
      const res = await fetch(`${base}/map/orders/${orderId}/tracking/stream`, {
        method: 'GET',
        headers: {
          Authorization: `Bearer ${token}`,
          Accept: 'text/event-stream',
        },
        signal: controller.signal,
      })
      if (!res.ok || !res.body) {
        startPolling()
        return
      }
      onModeChange?.('sse')
      const reader = res.body.getReader()
      const decoder = new TextDecoder('utf-8')
      let buffer = ''
      while (!stopped) {
        const { done, value } = await reader.read()
        if (done) break
        buffer += decoder.decode(value, { stream: true })
        const chunks = buffer.split(/\r?\n\r?\n/)
        buffer = chunks.pop() || ''
        for (const chunk of chunks) {
          const dataLines = chunk
            .split(/\r?\n/)
            .filter((line) => line.startsWith('data:'))
            .map((line) => line.slice(5).trim())
          if (!dataLines.length) continue
          try {
            const payload = JSON.parse(dataLines.join('\n'))
            if (!stopped) onUpdate?.(payload)
          } catch {
            // 忽略非 JSON 心跳行
          }
        }
      }
      if (!stopped) startPolling()
    } catch {
      if (!stopped) startPolling()
    }
  }

  startStream()

  return () => {
    stopped = true
    if (controller) {
      try {
        controller.abort()
      } catch {
        // ignore
      }
    }
    if (pollTimer) {
      clearTimeout(pollTimer)
      pollTimer = null
    }
  }
}
