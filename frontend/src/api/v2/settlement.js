// 订单钱包结算（契约：docs/api/api-v2.0.md §4）。订单详情仍走 V1 接口。
import { http as httpV1 } from '../http'
import { get, post } from './client'

export function getOrder(orderId) {
  return httpV1.get(`/orders/${orderId}`)
}

// 报价：只生成报价，不锁积分、不扣款；有效期 ≤5 分钟且早于订单支付截止。
export function createQuote(orderId, { pointsToUse } = {}) {
  return post(`/orders/${orderId}/checkout-quotes`, { pointsToUse })
}

export function payWithWallet(orderId, { quoteId }) {
  return post(`/orders/${orderId}/payments`, { quoteId, method: 'WALLET' })
}

// 确认收货：订单须为 DELIVERED，服务端解冻并发放积分（空体）。
export function confirmReceipt(orderId) {
  return post(`/orders/${orderId}/confirm`, {})
}

// 兼容旧钱包流水查询（接口文档未列，服务端若提供可用；页面降级为提示）。
export function listWalletTransactions(params) {
  return get('/wallets/me/transactions', params)
}
