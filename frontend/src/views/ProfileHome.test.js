// 「我的」首页：头像昵称置顶、个人信息只保留一条入口、退款并入我的订单、没有消息中心。
import { flushPromises } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/api/user', () => ({ getProfile: vi.fn() }))
vi.mock('@/api/order', () => ({ listOrders: vi.fn() }))
vi.mock('@/api/v2/wallet', () => ({ getMyWallet: vi.fn() }))
vi.mock('@/api/v2/points', () => ({ getMyPoints: vi.fn() }))
vi.mock('@/api/v2/coupons', () => ({ listCoupons: vi.fn() }))

import { listOrders } from '@/api/order'
import { getProfile } from '@/api/user'
import { listCoupons } from '@/api/v2/coupons'
import { getMyPoints } from '@/api/v2/points'
import { getMyWallet } from '@/api/v2/wallet'
import { mountView } from '@/test/mountView'
import ProfileHome from './ProfileHome.vue'

async function mountProfile() {
  getProfile.mockResolvedValue({ username: 'demo', nickname: 'demo', phone: '13800001111' })
  listOrders.mockResolvedValue({
    items: [
      { id: 1, status: 'COMPLETED', paymentStatus: 'PAID', completedAt: new Date().toISOString(), totalAmount: 8.5 },
      { id: 2, status: 'DELIVERING', paymentStatus: 'PAID', totalAmount: 12 },
    ],
  })
  getMyWallet.mockResolvedValue({ availableAmount: '82.50', withdrawableAmount: '70.50', currency: 'CNY' })
  getMyPoints.mockResolvedValue({ availablePoints: 660 })
  listCoupons.mockResolvedValue({ items: [{ couponId: 'a', status: 'UNUSED' }, { couponId: 'b', status: 'UNUSED' }] })
  const ctx = await mountView(ProfileHome, { path: '/profile' })
  await flushPromises()
  return ctx
}

describe('我的首页', () => {
  beforeEach(() => vi.clearAllMocks())

  it('头像昵称手机号在最上面，手机号脱敏', async () => {
    const { wrapper } = await mountProfile()

    const header = wrapper.get('[data-testid="profile-header"]')
    expect(header.text()).toContain('demo')
    expect(wrapper.get('[data-testid="profile-phone-text"]').text()).toBe('138****1111')
  })

  it('个人信息只保留「个人资料」一条入口，没有消息中心/退款记录', async () => {
    const { wrapper } = await mountProfile()

    expect(wrapper.find('[data-testid="profile-func-info"]').exists()).toBe(true)
    expect(wrapper.text()).not.toContain('消息中心')
    expect(wrapper.text()).not.toContain('退款记录')
  })

  it('订单入口按状态带参数跳转，统计数与接口一致', async () => {
    const { wrapper, router } = await mountProfile()

    expect(wrapper.get('[data-testid="profile-stat-coupons"]').text()).toContain('2')
    expect(wrapper.get('[data-testid="profile-stat-points"]').text()).toContain('660')

    await wrapper.get('[data-testid="profile-order-to-receive"]').trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.path).toBe('/orders')
    expect(router.currentRoute.value.query.tab).toBe('TO_RECEIVE')
  })

  it('「个人资料」进入编辑页', async () => {
    const { wrapper, router } = await mountProfile()

    await wrapper.get('[data-testid="profile-func-info"]').trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.path).toBe('/profile/edit')
  })
})
