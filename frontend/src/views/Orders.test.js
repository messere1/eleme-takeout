// @vitest-environment jsdom
// 订单列表页：顶部四个分类页签（全部 / 待收货·使用 / 待评价 / 退款·取消），
// 全量拉取 + 前端分类分页；评价状态来自 V2 review-status。
import { flushPromises } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/api/order', () => ({
  listOrders: vi.fn(),
  getOrder: vi.fn(),
  createOrder: vi.fn(),
  cancelOrder: vi.fn(),
  confirmOrder: vi.fn(),
}))

vi.mock('@/api/v2/reviews', () => ({
  listReviewStatus: vi.fn(),
  getOrderReview: vi.fn(),
  getReviewTags: vi.fn(),
  submitReview: vi.fn(),
}))

import { cancelOrder, confirmOrder, listOrders } from '@/api/order'
import { listReviewStatus } from '@/api/v2/reviews'
import { mountView } from '@/test/mountView'
import Orders from './Orders.vue'

const DAY = 86400000

function daysAgo(n) {
  return new Date(Date.now() - n * DAY).toISOString()
}

function makeOrder(id, status, extra = {}) {
  return {
    id,
    orderNo: `T2026${String(id).padStart(6, '0')}`,
    shopId: 7,
    totalAmount: 10 + id,
    status,
    paymentStatus: status === 'CREATED' ? 'UNPAID' : 'PAID',
    createdAt: daysAgo(id),
    ...extra,
  }
}

const ORDERS = [
  makeOrder(1, 'CREATED', { paymentDeadline: '2099-01-01T00:00:00' }), // 待处理/待收货
  makeOrder(2, 'ACCEPTED'), // 待收货
  makeOrder(3, 'DELIVERING'), // 待收货
  makeOrder(4, 'DELIVERED'), // 待收货
  makeOrder(5, 'COMPLETED', { paidAt: daysAgo(3) }), // 待评价（未评价）
  makeOrder(6, 'COMPLETED', { paidAt: daysAgo(20) }), // 已完成但超时 → 评价关闭
  makeOrder(7, 'CANCELLED'), // 退款/取消
  makeOrder(8, 'REFUNDED'), // 退款/取消
]

const REVIEW_STATUS = {
  5: { reviewed: false, reviewId: null, completedAt: daysAgo(1) },
  6: { reviewed: false, reviewId: null, completedAt: daysAgo(20) },
}

async function mountOrders(items = ORDERS, reviewStatus = REVIEW_STATUS) {
  listOrders.mockResolvedValue({ items: structuredClone(items), page: 1, size: 100, total: items.length, totalPages: 1 })
  listReviewStatus.mockResolvedValue(structuredClone(reviewStatus))
  const ctx = await mountView(Orders, { path: '/orders' })
  await flushPromises()
  return ctx
}

describe('订单列表页', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('一次性拉取订单（page=1,size=100），不再按状态/时间请求后端', async () => {
    await mountOrders()
    expect(listOrders).toHaveBeenCalledTimes(1)
    expect(listOrders).toHaveBeenCalledWith({ page: 1, size: 100 })
  })

  it('顶部展示四个分类页签', async () => {
    const { wrapper } = await mountOrders()
    const tabs = wrapper.findAll('[data-testid^="orders-tab-"]').map((t) => t.text())
    expect(tabs[0]).toContain('全部订单')
    expect(tabs[1]).toContain('待收货/使用')
    expect(tabs[2]).toContain('待评价')
    expect(tabs[3]).toContain('退款/取消')
    expect(wrapper.find('[data-testid="orders-status"]').exists()).toBe(false)
  })

  it('全部订单按创建时间倒序，且每个订单只出现一次', async () => {
    const { wrapper } = await mountOrders()
    const ids = wrapper.findAll('[data-testid^="order-row-"]').map((row) => row.attributes('data-testid'))
    expect(ids).toEqual([
      'order-row-1', 'order-row-2', 'order-row-3', 'order-row-4',
      'order-row-5', 'order-row-6', 'order-row-7', 'order-row-8',
    ])
    expect(new Set(ids).size).toBe(ids.length)
  })

  it('「待收货/使用」只保留进行中的订单', async () => {
    const { wrapper } = await mountOrders()
    await wrapper.get('[data-testid="orders-tab-TO_RECEIVE"]').trigger('click')
    await flushPromises()
    const ids = wrapper.findAll('[data-testid^="order-row-"]').map((row) => row.attributes('data-testid'))
    expect(ids).toEqual(['order-row-1', 'order-row-2', 'order-row-3', 'order-row-4'])
  })

  it('「待评价」只保留 7 天内可评价的已完成订单，并给出评价按钮', async () => {
    const { wrapper } = await mountOrders()
    await wrapper.get('[data-testid="orders-tab-TO_REVIEW"]').trigger('click')
    await flushPromises()
    const ids = wrapper.findAll('[data-testid^="order-row-"]').map((row) => row.attributes('data-testid'))
    expect(ids).toEqual(['order-row-5'])
    expect(wrapper.get('[data-testid="orders-review-5"]').exists()).toBe(true)
    expect(wrapper.get('[data-testid="review-window-hint"]').text()).toContain('7 天')
  })

  it('超过评价窗口的已完成订单在「全部」里显示评价已关闭', async () => {
    const { wrapper } = await mountOrders()
    expect(wrapper.get('[data-testid="orders-review-closed-6"]').text()).toContain('评价已关闭')
    expect(wrapper.find('[data-testid="orders-review-6"]').exists()).toBe(false)
  })

  it('已评价订单显示「已评价」并可跳到评价详情', async () => {
    const { wrapper, router } = await mountOrders(
      [makeOrder(9, 'COMPLETED', { paidAt: daysAgo(2) })],
      { 9: { reviewed: true, reviewId: 'rv_9', completedAt: daysAgo(2) } },
    )
    await wrapper.get('[data-testid="orders-review-done-9"]').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.path).toBe('/orders/9/review')
  })

  it('「退款/取消」只保留已取消与退款订单', async () => {
    const { wrapper } = await mountOrders()
    await wrapper.get('[data-testid="orders-tab-AFTER_SALE"]').trigger('click')
    await flushPromises()
    const ids = wrapper.findAll('[data-testid^="order-row-"]').map((row) => row.attributes('data-testid'))
    expect(ids).toEqual(['order-row-7', 'order-row-8'])
    expect(wrapper.get('[data-testid="order-row-8"]').text()).toContain('已退款')
  })

  it('分类内分页在前端完成，翻页不再请求后端', async () => {
    const many = Array.from({ length: 12 }, (_, i) => makeOrder(100 + i, 'ACCEPTED'))
    const { wrapper } = await mountOrders(many, {})
    expect(wrapper.get('[data-testid="orders-prev"]').element.disabled).toBe(true)
    expect(wrapper.findAll('[data-testid^="order-row-"]')).toHaveLength(10)

    await wrapper.get('[data-testid="orders-next"]').trigger('click')
    await flushPromises()
    expect(wrapper.findAll('[data-testid^="order-row-"]')).toHaveLength(2)
    expect(listOrders).toHaveBeenCalledTimes(1)
  })

  it('点击订单行跳转详情', async () => {
    const { wrapper, router } = await mountOrders()
    await wrapper.get('[data-testid="order-row-1"]').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.path).toBe('/orders/1')
  })

  it('待处理未支付订单仍可取消，取消后就地更新状态', async () => {
    cancelOrder.mockResolvedValue({ ...ORDERS[0], status: 'CANCELLED' })
    const { wrapper } = await mountOrders()
    await wrapper.get('[data-testid="order-cancel-1"]').trigger('click')
    await flushPromises()
    expect(cancelOrder).toHaveBeenCalledWith(1)
    expect(wrapper.get('[data-testid="order-row-1"]').text()).toContain('已取消')
  })

  it('已支付未接单的订单不显示取消按钮，改为已支付提示', async () => {
    const { wrapper } = await mountOrders([makeOrder(11, 'CREATED', { paymentStatus: 'PAID' })], {})
    expect(wrapper.find('[data-testid="order-cancel-11"]').exists()).toBe(false)
    expect(wrapper.get('[data-testid="order-paid-hint-11"]').text()).toContain('已支付')
  })

  it('已送达订单允许确认收货并更新为已完成', async () => {
    confirmOrder.mockResolvedValue({ ...ORDERS[3], status: 'COMPLETED' })
    const { wrapper } = await mountOrders([makeOrder(12, 'DELIVERED')], {})
    await wrapper.get('[data-testid="order-confirm-12"]').trigger('click')
    await flushPromises()
    expect(confirmOrder).toHaveBeenCalledWith(12)
    expect(wrapper.get('[data-testid="order-row-12"]').text()).toContain('已完成')
  })

  it('已接单但未送达时确认按钮禁用且不发请求', async () => {
    const { wrapper } = await mountOrders([makeOrder(13, 'ACCEPTED')], {})
    const button = wrapper.get('[data-testid="order-confirm-13"]')
    expect(button.element.disabled).toBe(true)
    await button.trigger('click')
    await flushPromises()
    expect(confirmOrder).not.toHaveBeenCalled()
  })

  it('无订单时展示空状态', async () => {
    const { wrapper } = await mountOrders([], {})
    expect(wrapper.get('[data-testid="orders-empty"]').text()).toContain('暂无订单')
  })

  it('加载失败时给出可理解的错误并保持空状态', async () => {
    listOrders.mockRejectedValue(new Error('网络错误'))
    listReviewStatus.mockResolvedValue({})
    const { wrapper } = await mountView(Orders, { path: '/orders' })
    await flushPromises()
    expect(wrapper.text()).toContain('无法加载订单')
    expect(wrapper.get('[data-testid="orders-empty"]').exists()).toBe(true)
  })
})
