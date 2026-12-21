import { describe, expect, it } from 'vitest'
import {
  canRedeemItem,
  clampRedeemQuantity,
  lotExpired,
  pointEntryTypeText,
} from './points'

describe('积分领域规则', () => {
  it('明细类型映射', () => {
    expect(pointEntryTypeText('SPEND')).toBe('消费')
    expect(pointEntryTypeText('OTHER')).toBe('OTHER')
  })

  it('兑换数量限制在 1..库存 之间', () => {
    const item = { stock: 5 }
    expect(clampRedeemQuantity(item, '3')).toBe(3)
    expect(clampRedeemQuantity(item, '99')).toBe(5)
    expect(clampRedeemQuantity(item, '0')).toBe(1)
    expect(clampRedeemQuantity(item, 'abc')).toBe(1)
    expect(clampRedeemQuantity({ stock: 0 }, '2')).toBe(1)
  })

  it('商品可兑换条件：启用、有库存且当前没有兑换中的请求', () => {
    expect(canRedeemItem({ enabled: true, stock: 2 }, 0)).toBe(true)
    expect(canRedeemItem({ enabled: false, stock: 2 }, 0)).toBe(false)
    expect(canRedeemItem({ enabled: true, stock: 0 }, 0)).toBe(false)
    expect(canRedeemItem({ enabled: true, stock: 2 }, 9)).toBe(false)
  })

  it('批次过期按到期时间判断', () => {
    const now = new Date('2026-09-10T00:00:00Z').getTime()
    expect(lotExpired({ expiresAt: '2026-09-09T00:00:00Z' }, now)).toBe(true)
    expect(lotExpired({ expiresAt: '2026-09-11T00:00:00Z' }, now)).toBe(false)
    expect(lotExpired({}, now)).toBe(false)
  })
})
