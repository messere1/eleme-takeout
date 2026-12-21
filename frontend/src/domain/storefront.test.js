import { describe, expect, it } from 'vitest'
import {
  decorateCategory,
  filterShops,
  hasActiveShopFilters,
  sortShops,
} from './storefront'

const SHOPS = [
  { id: 1, status: 'OPEN', meta: { rating: 4.7, monthlySales: 900, deliveryMins: 30, minOrder: 20, deliveryFee: 0 } },
  { id: 2, status: 'CLOSED', meta: { rating: 4.9, monthlySales: 3000, deliveryMins: 20, minOrder: 12, deliveryFee: 3 } },
  { id: 3, status: 'OPEN', meta: { rating: 4.8, monthlySales: 1500, deliveryMins: 25, minOrder: 15, deliveryFee: 0 } },
]

describe('门店首页筛选与排序策略', () => {
  it('按营业状态、免配送费、高分筛选', () => {
    expect(filterShops(SHOPS, { openOnly: true }).map((s) => s.id)).toEqual([1, 3])
    expect(filterShops(SHOPS, { freeDelivery: true }).map((s) => s.id)).toEqual([1, 3])
    expect(filterShops(SHOPS, { highRated: true }).map((s) => s.id)).toEqual([2, 3])
    expect(filterShops(SHOPS, { openOnly: true, freeDelivery: true }).map((s) => s.id)).toEqual([1, 3])
  })

  it('按策略表排序且不修改原数组', () => {
    expect(sortShops(SHOPS, 'sales').map((s) => s.id)).toEqual([2, 3, 1])
    expect(sortShops(SHOPS, 'rating').map((s) => s.id)).toEqual([2, 3, 1])
    expect(sortShops(SHOPS, 'speed').map((s) => s.id)).toEqual([2, 3, 1])
    expect(sortShops(SHOPS, 'minOrder').map((s) => s.id)).toEqual([2, 3, 1])
    expect(sortShops(SHOPS, 'default')).toBe(SHOPS)
    expect(SHOPS.map((s) => s.id)).toEqual([1, 2, 3])
  })

  it('未知排序键保持原顺序', () => {
    expect(sortShops(SHOPS, 'unknown')).toBe(SHOPS)
  })

  it('判断是否存在生效筛选', () => {
    expect(hasActiveShopFilters({ sortKey: 'default' })).toBe(false)
    expect(hasActiveShopFilters({ sortKey: 'sales' })).toBe(true)
    expect(hasActiveShopFilters({ openOnly: true })).toBe(true)
    expect(hasActiveShopFilters({ activeCategoryId: 9 })).toBe(true)
  })

  it('品类展示信息有中文短标签与 emoji', () => {
    expect(decorateCategory({ id: 1, name: '奶茶饮品' })).toMatchObject({
      emoji: '🧋',
      displayName: '奶茶果茶',
    })
    expect(decorateCategory({ id: 2, name: '未知品类名' }).emoji).toBe('🍽️')
  })
})
