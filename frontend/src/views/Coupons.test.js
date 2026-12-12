// 红包卡券列表：三个页签、可用券去使用、空态引导去积分商城。
import { flushPromises } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/api/v2/coupons', () => ({ listCoupons: vi.fn() }))

import { listCoupons } from '@/api/v2/coupons'
import { mountView } from '@/test/mountView'
import Coupons from './Coupons.vue'

const UNUSED = {
  couponId: 'cp_1',
  title: '3 元满 20 红包',
  amount: 3,
  minSpend: 20,
  status: 'UNUSED',
  expiresAt: '2099-01-01T00:00:00',
}
const USED = { couponId: 'cp_2', title: '2 元红包', amount: 2, minSpend: 15, status: 'USED', usedOrderId: 19 }

async function mountCoupons(items = [UNUSED, USED]) {
  listCoupons.mockResolvedValue({ items })
  const ctx = await mountView(Coupons, { path: '/coupons' })
  await flushPromises()
  return ctx
}

describe('红包卡券', () => {
  beforeEach(() => vi.clearAllMocks())

  it('默认展示可用券，切页签后展示已使用', async () => {
    const { wrapper } = await mountCoupons()

    expect(wrapper.get('[data-testid="coupon-cp_1"]').text()).toContain('满 20 可用')
    expect(wrapper.find('[data-testid="coupon-cp_2"]').exists()).toBe(false)

    await wrapper.get('[data-testid="coupons-tab-USED"]').trigger('click')

    expect(wrapper.get('[data-testid="coupon-cp_2"]').text()).toContain('已用于订单 #19')
  })

  it('「去使用」带着券信息回到待收货订单页', async () => {
    const { wrapper, router } = await mountCoupons()

    await wrapper.get('[data-testid="coupon-use-cp_1"]').trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.path).toBe('/orders')
    expect(router.currentRoute.value.query).toMatchObject({ tab: 'TO_RECEIVE', coupon: 'cp_1' })
  })

  it('没有可用券时引导去积分商城', async () => {
    const { wrapper } = await mountCoupons([])

    expect(wrapper.get('[data-testid="coupons-empty"]').text()).toContain('去积分商城')
  })
})
