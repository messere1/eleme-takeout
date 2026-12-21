import { describe, expect, it } from 'vitest'
import {
  canCancelOrder,
  canPayOrder,
  filterOrdersByTab,
  isToReview,
  normalizeOrderTab,
  orderStatusText,
  reviewState,
  sortOrdersByCreatedDesc,
  summarizeOrderCounts,
  withinReviewWindow,
} from './order'

const NOW = new Date('2026-09-10T12:00:00Z').getTime()
const DAY = 24 * 60 * 60 * 1000

function order(overrides = {}) {
  return {
    id: 1,
    status: 'COMPLETED',
    paymentStatus: 'PAID',
    createdAt: '2026-09-09T12:00:00Z',
    completedAt: '2026-09-09T12:00:00Z',
    ...overrides,
  }
}

describe('订单领域规则', () => {
  it('页签参数非法时回落到全部订单', () => {
    expect(normalizeOrderTab('to_review')).toBe('TO_REVIEW')
    expect(normalizeOrderTab('unknown')).toBe('ALL')
    expect(normalizeOrderTab(null)).toBe('ALL')
  })

  it('状态文案有映射时用中文，未知状态原样返回', () => {
    expect(orderStatusText('DELIVERING')).toBe('配送中')
    expect(orderStatusText('SOMETHING_NEW')).toBe('SOMETHING_NEW')
  })

  it('评价窗口内可评价，超时后关闭', () => {
    const recent = order({ completedAt: new Date(NOW - 3 * DAY).toISOString() })
    const old = order({ completedAt: new Date(NOW - 8 * DAY).toISOString() })
    expect(withinReviewWindow(recent, {}, NOW)).toBe(true)
    expect(withinReviewWindow(old, {}, NOW)).toBe(false)
    expect(isToReview(recent, {}, NOW)).toBe(true)
    expect(isToReview(old, {}, NOW)).toBe(false)
    expect(reviewState(recent, {}, NOW)).toBe('none')
    expect(reviewState(old, {}, NOW)).toBe('closed')
    expect(reviewState(recent, { 1: { reviewed: true } }, NOW)).toBe('reviewed')
  })

  it('优先使用 V2 评价状态里的完成时间', () => {
    const item = order({ completedAt: null, createdAt: '2026-01-01T00:00:00Z' })
    const reviewMap = { 1: { completedAt: new Date(NOW - DAY).toISOString() } }
    expect(reviewState(item, reviewMap, NOW)).toBe('none')
  })

  it('页签过滤策略：待收货与退款/取消', () => {
    const list = [
      order({ id: 1, status: 'DELIVERING' }),
      order({ id: 2, status: 'CANCELLED' }),
      order({ id: 3, status: 'REFUND_PENDING' }),
      order({ id: 4, status: 'COMPLETED' }),
    ]
    expect(filterOrdersByTab('TO_RECEIVE', list).map((o) => o.id)).toEqual([1])
    expect(filterOrdersByTab('AFTER_SALE', list).map((o) => o.id)).toEqual([2, 3])
    expect(filterOrdersByTab('TO_REVIEW', list, { now: NOW })).toHaveLength(1)
  })

  it('按创建时间倒序排序', () => {
    const sorted = sortOrdersByCreatedDesc([
      order({ id: 1, createdAt: '2026-09-01T00:00:00Z' }),
      order({ id: 2, createdAt: '2026-09-03T00:00:00Z' }),
    ])
    expect(sorted.map((o) => o.id)).toEqual([2, 1])
  })

  it('取消与支付的前置条件', () => {
    expect(canCancelOrder(order({ status: 'CREATED', paymentStatus: 'UNPAID' }))).toBe(true)
    expect(canCancelOrder(order({ status: 'CREATED', paymentStatus: 'PAID' }))).toBe(false)
    expect(canPayOrder(order({ status: 'CREATED', paymentStatus: 'UNPAID' }))).toBe(true)
    expect(canPayOrder(order({ status: 'CREATED', paymentStatus: 'PAID' }))).toBe(false)
    expect(canPayOrder(null)).toBe(false)
  })

  it('「我的」页订单计数与订单状态一致', () => {
    const counts = summarizeOrderCounts(
      [
        order({ id: 1, status: 'COMPLETED', createdAt: '2026-09-09T12:00:00Z' }),
        order({ id: 2, status: 'DELIVERING' }),
        order({ id: 3, status: 'REFUNDED' }),
      ],
      NOW,
    )
    expect(counts).toEqual({ all: 3, toReceive: 1, toReview: 1, afterSale: 1 })
  })
})
