// 退款结算（契约：docs/api/api-v2.0.md §4）。
// 三端列表共用同一对象 RefundSettlement，仅路径与可见范围不同；审批为 PATCH。
import { get, patch, post } from './client'

export function applyRefund(orderId, { amount, reason, evidenceUrls } = {}) {
  return post(`/orders/${orderId}/refunds`, { amount, reason, evidenceUrls })
}

export function listRefunds({ orderId, status, page, size } = {}) {
  return get('/refunds', { orderId, status, page, size })
}

export function listMerchantRefunds({ orderId, status, page, size } = {}) {
  return get('/merchant/refunds', { orderId, status, page, size })
}

export function listAdminRefunds({ orderId, status, page, size } = {}) {
  return get('/admin/refunds', { orderId, status, page, size })
}

export function getRefund(refundId) {
  return get(`/refunds/${refundId}`)
}

export function decideMerchantRefund(refundId, status) {
  return patch(`/merchant/refunds/${refundId}`, { status })
}

export function decideAdminRefund(refundId, status) {
  return patch(`/admin/refunds/${refundId}`, { status })
}
