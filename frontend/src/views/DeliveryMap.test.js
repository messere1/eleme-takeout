// @vitest-environment jsdom
import { flushPromises } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/api/order', () => ({ getOrder: vi.fn(), deliverOrder: vi.fn(), listRiderOrders: vi.fn() }))
vi.mock('@/api/shop', () => ({ getShop: vi.fn() }))
vi.mock('@/api/v2/map', () => ({ getOrderMap: vi.fn(() => Promise.resolve(null)) }))

import { deliverOrder, getOrder, listRiderOrders } from '@/api/order'
import { getOrderMap } from '@/api/v2/map'
import { getShop } from '@/api/shop'
import { mountView } from '@/test/mountView'
import DeliveryMap from './DeliveryMap.vue'

const ORDER = {
  id: 11,
  orderNo: 'T20261222001',
  shopId: 7,
  totalAmount: 20,
  status: 'DELIVERING',
  paymentStatus: 'PAID',
  createdAt: '2026-12-22T10:00:00',
  paidAt: '2026-12-22T10:01:00',
  deliveryAddress: '天津大学北洋园校区 诚园6斋',
  userAddress: '天津****6斋',
  items: [],
}
const SHOP = { id: 7, shopName: '北洋餐厅', shopAddress: '天津大学北洋园校区' }

async function mountMap(order = ORDER, shop = SHOP) {
  getOrder.mockResolvedValue(order)
  getShop.mockResolvedValue(shop)
  const ctx = await mountView(DeliveryMap, { path: '/orders/11/map' })
  await flushPromises()
  return ctx
}

describe('配送地图页', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('加载订单与店铺后展示门店、收货点和地图标记', async () => {
    const { wrapper } = await mountMap()
    expect(getOrder).toHaveBeenCalledWith(11)
    expect(getShop).toHaveBeenCalledWith(7)
    expect(wrapper.get('[data-testid="map-shop-name"]').text()).toBe('北洋餐厅')
    expect(wrapper.get('[data-testid="map-address"]').text()).toContain('诚园6斋')
    expect(wrapper.find('[data-testid="map-store"]').exists()).toBe(true)
    expect(wrapper.find('[data-testid="map-dest"]').exists()).toBe(true)
    expect(wrapper.find('[data-testid="map-svg"]').exists()).toBe(true)
  })

  it('配送中展示骑手标记、阶段文案与预计送达时间', async () => {
    const { wrapper } = await mountMap()
    expect(wrapper.find('[data-testid="map-rider"]').exists()).toBe(true)
    expect(wrapper.get('[data-testid="map-headline"]').text()).toBe('骑手配送中')
    expect(wrapper.find('[data-testid="map-eta"]').exists()).toBe(true)
    expect(wrapper.get('[data-testid="map-detail"]').text()).toContain('分钟')
  })

  it('商家备餐阶段不显示骑手，等待商家接单时提示正确', async () => {
    const { wrapper } = await mountMap({ ...ORDER, status: 'ACCEPTED' })
    expect(wrapper.find('[data-testid="map-rider"]').exists()).toBe(false)
    expect(wrapper.get('[data-testid="map-headline"]').text()).toBe('商家备餐中')

    const second = await mountMap({ ...ORDER, status: 'CREATED', paymentStatus: 'PAID', paidAt: null })
    expect(second.wrapper.get('[data-testid="map-headline"]').text()).toBe('等待商家接单')
  })

  it('已送达订单展示送达状态', async () => {
    const { wrapper } = await mountMap({ ...ORDER, status: 'COMPLETED' })
    expect(wrapper.get('[data-testid="map-headline"]').text()).toBe('订单已送达')
    expect(wrapper.find('[data-testid="map-rider"]').exists()).toBe(false)
  })

  it('订单加载失败时展示错误状态', async () => {
    getOrder.mockRejectedValue(new Error('订单不存在'))
    getShop.mockResolvedValue(null)
    const { wrapper } = await mountView(DeliveryMap, { path: '/orders/11/map' })
    await flushPromises()
    expect(wrapper.get('[data-testid="map-error"]').text()).toContain('订单不存在')
  })

  it('缩放按钮改变地图视口，定位按钮复位', async () => {
    const { wrapper } = await mountMap()
    const svg = () => wrapper.get('[data-testid="map-svg"]')
    const initial = svg().attributes('viewBox') || svg().attributes('viewbox')
    await wrapper.get('[data-testid="map-zoom-in"]').trigger('click')
    const zoomed = svg().attributes('viewBox') || svg().attributes('viewbox')
    expect(zoomed).not.toBe(initial)
    await wrapper.get('[data-testid="map-zoom-reset"]').trigger('click')
    expect(svg().attributes('viewBox') || svg().attributes('viewbox')).toBe(initial)
  })

  it('商家视角：返回订单管理，隐藏顾客专属入口与骑手操作', async () => {
    getOrder.mockResolvedValue(ORDER)
    getShop.mockResolvedValue(SHOP)
    const { wrapper } = await mountView(DeliveryMap, { path: '/merchant/orders/11/map' })
    await flushPromises()

    expect(wrapper.get('[data-testid="map-back"]').text()).toContain('返回订单管理')
    expect(wrapper.find('[data-testid="map-merchant-orders-link"]').exists()).toBe(true)
    expect(wrapper.find('[data-testid="map-order-link"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="map-deliver"]').exists()).toBe(false)
  })

  it('骑手视角：使用配送列表中的完整地址并可确认送达', async () => {
    getOrder.mockResolvedValue(ORDER)
    getShop.mockResolvedValue(SHOP)
    listRiderOrders.mockResolvedValue([{
      id: 11,
      deliveryAddress: '天津大学北洋园校区 诚园8斋 305',
      recipientName: '小王',
      recipientPhone: '13800001111',
    }])
    deliverOrder.mockResolvedValue({ id: 11, status: 'DELIVERED' })
    const { wrapper } = await mountView(DeliveryMap, { path: '/rider/orders/11/map' })
    await flushPromises()

    expect(wrapper.get('[data-testid="map-back"]').text()).toContain('返回配送台')
    expect(wrapper.get('[data-testid="map-address"]').text()).toContain('诚园8斋 305')
    expect(wrapper.get('[data-testid="map-recipient"]').text()).toContain('小王')
    expect(wrapper.find('[data-testid="map-order-link"]').exists()).toBe(false)

    await wrapper.get('[data-testid="map-deliver"]').trigger('click')
    await flushPromises()
    expect(deliverOrder).toHaveBeenCalledWith(11)
  })

  it('优先后端地图数据：使用服务端坐标、路线、骑手位置与预计时间', async () => {
    getOrderMap.mockResolvedValueOnce({
      store: { shopId: 7, x: 70, y: 70 },
      destination: { x: 590, y: 490 },
      route: [{ x: 70, y: 70 }, { x: 70, y: 490 }, { x: 590, y: 490 }],
      rider: { x: 330, y: 490, progress: 0.5 },
      etaMinutes: 5,
    })
    const { wrapper } = await mountMap()

    expect(getOrderMap).toHaveBeenCalledWith(11)
    expect(wrapper.get('[data-testid="map-store"]').attributes('transform')).toBe('translate(70 70)')
    expect(wrapper.get('[data-testid="map-dest"]').attributes('transform')).toBe('translate(590 490)')
    expect(wrapper.get('[data-testid="map-rider"]').attributes('transform')).toBe('translate(330 490)')
    expect(wrapper.get('[data-testid="map-eta"]').text()).toContain('5')
  })
})
