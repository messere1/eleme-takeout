// 红包卡券（V2 扩展能力，后端未实现时由 mock 承担）。
// 积分商城兑换红包后进入这里；支付时按面额抵扣，金额不会超过应付。
import { get, post } from './client'

export function listCoupons({ status, page, size } = {}) {
  return get('/coupons', { status, page, size })
}

export function useCoupon(couponId, orderId) {
  return post(`/coupons/${encodeURIComponent(couponId)}/use`, { orderId })
}

/** 从券列表里挑出当前订单可用的：未使用、未过期、满足门槛。 */
export function pickUsable(coupons, amount) {
  const total = Number(amount) || 0
  return (coupons || []).filter((c) => {
    if (c.status && c.status !== 'UNUSED') return false
    const min = Number(c.minSpend) || 0
    return total >= min
  })
}

export function discountOf(coupon, amount) {
  if (!coupon) return 0
  const total = Number(amount) || 0
  return Math.min(total, Number(coupon.amount) || 0)
}
