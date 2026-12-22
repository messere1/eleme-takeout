// @vitest-environment jsdom
// 收银台。倒计时必须以服务器 paymentDeadline 为准（§9.1 / FR-019），
// 且 paymentDeadline 缺失的历史订单不能被本地误判成"已超时"。
import { flushPromises } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/api/order', () => ({ getOrder: vi.fn(), payOrder: vi.fn() }))
vi.mock('@/api/wallet', () => ({ readWallet: vi.fn(), writeWallet: vi.fn() }))
vi.mock('@/api/v2/points', () => ({ getMyPoints: vi.fn(() => Promise.resolve({ availablePoints: 100000 })) }))
import { readWallet, writeWallet } from '@/api/wallet'
import { getMyPoints } from '@/api/v2/points'
vi.mock('@/api/v2/coupons', () => ({
  listCoupons: vi.fn(() => Promise.resolve({ items: [] })),
  useCoupon: vi.fn(() => Promise.resolve({})),
  pickUsable: (list) => list || [],
  discountOf: () => 0,
}))

import { getOrder, payOrder } from '@/api/order'
import { mountView } from '@/test/mountView'
import Pay from './Pay.vue'

const ORDER = {
  id: 11,
  orderNo: 'T20260901001',
  totalAmount: 17.0,
  status: 'CREATED',
  paymentStatus: 'UNPAID',
  paymentDeadline: '2099-01-01T00:00:00',
}

async function mountPay(overrides = {}) {
  getOrder.mockResolvedValue({ ...ORDER, ...overrides })
  const ctx = await mountView(Pay, { path: '/orders/11/pay' })
  await flushPromises()
  return ctx
}

describe('收银台', () => {
  beforeEach(() => vi.clearAllMocks())

  it('按服务器截止时间倒计时并允许支付', async () => {
    const { wrapper } = await mountPay()

    expect(wrapper.text()).toContain('内完成支付')
    expect(wrapper.get('[data-testid="pay-submit"]').element.disabled).toBe(false)
  })

  it('超过服务器截止时间后禁用支付', async () => {
    const { wrapper } = await mountPay({ paymentDeadline: '2000-01-01T00:00:00' })

    expect(wrapper.get('[data-testid="pay-submit"]').element.disabled).toBe(true)
  })

  // 历史订单的 paymentDeadline 可能为 null。以前用 new Date(0) 顶替，倒计时恒为 00:00、
  // 按钮永久禁用，还会被本地定时器标成 CANCELLED，订单再也付不了。
  it('paymentDeadline 为空时不本地判定超时，仍允许提交给后端裁定', async () => {
    const { wrapper } = await mountPay({ paymentDeadline: null })

    expect(wrapper.text()).not.toContain('00:00')
    expect(wrapper.get('[data-testid="pay-submit"]').element.disabled).toBe(false)
  })

  it('支付成功后跳转订单详情', async () => {
    payOrder.mockResolvedValue({ ...ORDER, paymentStatus: 'PAID' })
    const { wrapper, router } = await mountPay()

    await wrapper.get('[data-testid="pay-submit"]').trigger('click')
    await flushPromises()

    expect(payOrder).toHaveBeenCalledWith(11)
    expect(router.currentRoute.value.path).toBe('/orders/11')
  })

  // EX-012：支付期间防重复。
  it('支付请求未完成时禁用按钮且只发一次', async () => {
    payOrder.mockReturnValue(new Promise(() => {}))
    const { wrapper } = await mountPay()

    await wrapper.get('[data-testid="pay-submit"]').trigger('click')
    await wrapper.vm.$nextTick()

    expect(wrapper.get('[data-testid="pay-submit"]').element.disabled).toBe(true)
    expect(payOrder).toHaveBeenCalledTimes(1)
  })

  it('订单加载失败时展示错误而不是永久加载', async () => {
    getOrder.mockRejectedValue(new Error('订单不存在'))
    const { wrapper } = await mountView(Pay, { path: '/orders/11/pay' })
    await flushPromises()

    expect(wrapper.text()).toContain('无法加载订单')
  })
})

it('钱包单修改抵扣积分后须重新报价，支付使用最新报价', async () => {
  readWallet.mockResolvedValue({ availableAmount: '30.00' })
  const quote = { quoteId: 'a', payableAmount: '17.00', pointsDiscount: '0.00', expiresAt: '2099-01-01T00:00:00Z' }
  writeWallet.mockResolvedValueOnce(quote).mockResolvedValueOnce({ ...quote, quoteId: 'b', payableAmount: '16.00' })
  const { wrapper } = await mountPay({ settlementMode: 'WALLET' })
  const button = wrapper.get('[data-testid="pay-submit"]')
  await wrapper.get('input').setValue('100')
  expect(button.element.disabled).toBe(true)
  await wrapper.get('.pay-box button').trigger('click')
  await flushPromises()
  expect(writeWallet).toHaveBeenCalledWith('/orders/11/checkout-quotes', { pointsToUse: 100 })
  expect(wrapper.text()).toContain('¥16.00')
  await button.trigger('click')
  expect(writeWallet).toHaveBeenCalledWith('/orders/11/payments', { method: 'WALLET', quoteId: 'b' })
})

it('赠金余额超过上限时按报价预览，缺少本金时提示补足', async () => {
  readWallet.mockResolvedValue({ availableAmount: '150.00', bonusBalance: '100.00', withdrawableAmount: '50.00' })
  writeWallet.mockResolvedValueOnce({ payableAmount: '100.00', bonusLimit: '45.00', pointsDiscount: '1.00',
    expiresAt: '2099-01-01T00:00:00Z' })
  const { wrapper } = await mountPay({ settlementMode: 'WALLET', totalAmount: 101 })
  expect(wrapper.text()).toContain('赠金 ¥45.00 · 本金 ¥50.00')
  expect(wrapper.text()).toContain('还差 ¥5.00')
  expect(wrapper.get('[data-testid="pay-submit"]').element.disabled).toBe(true)
})

it('赠金不足45%时整笔使用本金', async () => {
  readWallet.mockResolvedValue({ availableAmount: '144.99', bonusBalance: '44.99', withdrawableAmount: '100.00' })
  writeWallet.mockResolvedValueOnce({ payableAmount: '100.00', bonusLimit: '45.00', pointsDiscount: '0.00',
    expiresAt: '2099-01-01T00:00:00Z' })
  const { wrapper } = await mountPay({ settlementMode: 'WALLET', totalAmount: 100 })
  expect(wrapper.text()).toContain('赠金 ¥0.00 · 本金 ¥100.00')
})

it('钱包单展示可用积分，可一键全部使用并展示积分抵扣明细', async () => {
  getMyPoints.mockResolvedValueOnce({ availablePoints: 500 })
  readWallet.mockResolvedValue({ availableAmount: '30.00' })
  writeWallet
    .mockResolvedValueOnce({ quoteId: 'q0', payableAmount: '17.00', pointsDiscount: '0.00', expiresAt: '2099-01-01T00:00:00Z' })
    .mockResolvedValueOnce({ quoteId: 'q1', payableAmount: '12.00', pointsDiscount: '5.00', expiresAt: '2099-01-01T00:00:00Z' })
  const { wrapper } = await mountPay({ settlementMode: 'WALLET' })

  expect(wrapper.get('[data-testid="pay-points-balance"]').text()).toContain('可用 500 积分')
  await wrapper.get('[data-testid="pay-use-all-points"]').trigger('click')
  await flushPromises()

  expect(writeWallet).toHaveBeenLastCalledWith('/orders/11/checkout-quotes', { pointsToUse: 500 })
  expect(wrapper.get('[data-testid="pay-points-discount"]').text()).toContain('5.00')
  expect(wrapper.get('[data-testid="pay-amount"]').text()).toContain('12.00')
})

it('积分超过可用余额时提示并禁用报价', async () => {
  getMyPoints.mockResolvedValueOnce({ availablePoints: 50 })
  readWallet.mockResolvedValue({ availableAmount: '30.00' })
  writeWallet.mockResolvedValueOnce({ quoteId: 'q0', payableAmount: '17.00', pointsDiscount: '0.00', expiresAt: '2099-01-01T00:00:00Z' })
  const { wrapper } = await mountPay({ settlementMode: 'WALLET' })

  await wrapper.get('[data-testid="pay-points-input"]').setValue('100')
  expect(wrapper.get('[data-testid="pay-points-hint"]').text()).toContain('可用积分仅 50 分')
  expect(wrapper.get('[data-testid="pay-quote-btn"]').element.disabled).toBe(true)
})

it('旧版结算订单提示不支持积分抵现', async () => {
  const { wrapper } = await mountPay()
  expect(wrapper.get('[data-testid="pay-legacy-note"]').text()).toContain('旧版（LEGACY）结算')
})
