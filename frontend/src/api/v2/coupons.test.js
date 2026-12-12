// 红包券的纯函数：可用性筛选与抵扣金额。
import { describe, expect, it } from 'vitest'
import { discountOf, pickUsable } from './coupons'

const coupon = (over = {}) => ({
  id: 'c1',
  amount: 3,
  minSpend: 20,
  status: 'UNUSED',
  expiresAt: '2099-01-01T00:00:00',
  ...over,
})

describe('红包券', () => {
  it('只挑未使用且满足门槛的券', () => {
    const list = [coupon(), coupon({ id: 'c2', minSpend: 50 }), coupon({ id: 'c3', status: 'USED' })]

    expect(pickUsable(list, 30).map((c) => c.id)).toEqual(['c1'])
    expect(pickUsable(list, 60).map((c) => c.id)).toEqual(['c1', 'c2'])
  })

  it('抵扣不会超过应付金额', () => {
    expect(discountOf(coupon(), 60)).toBe(3)
    expect(discountOf(coupon({ amount: 50 }), 8)).toBe(8)
    expect(discountOf(null, 8)).toBe(0)
  })
})
