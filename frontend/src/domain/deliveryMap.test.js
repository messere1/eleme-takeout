import { describe, expect, it } from 'vitest'
import {
  DELIVERY_WINDOW_MS,
  ROAD_X,
  ROAD_Y,
  buildRoute,
  etaMinutes,
  mapEndpoints,
  mapPhase,
  mapPointForAddress,
  pointAt,
  riderProgress,
  routeLength,
  routeUntil,
} from './deliveryMap'

describe('配送地图领域逻辑', () => {
  it('同一地址与盐值得到相同道路交点，不同地址可区分', () => {
    const a = mapPointForAddress('天津大学北洋园校区 诚园6斋', 'dest')
    const b = mapPointForAddress('天津大学北洋园校区 诚园6斋', 'dest')
    const c = mapPointForAddress('天津大学北洋园校区 诚园8斋', 'dest')
    expect(a).toEqual(b)
    expect(ROAD_X).toContain(a.x)
    expect(ROAD_Y).toContain(a.y)
    expect(c.x !== a.x || c.y !== a.y).toBe(true)
  })

  it('门店与收货点同址时自动错开，保证两个标记不重叠', () => {
    const order = { shopId: 7, deliveryAddress: '同一个地址', userAddress: '同一个地址' }
    const shop = { shopAddress: '同一个地址', shopName: '北洋餐厅' }
    const { store, dest } = mapEndpoints(order, shop)
    expect(store.x === dest.x && store.y === dest.y).toBe(false)
  })

  it('路线沿路网行进：相邻道路间用一次转弯，中间有路则绕中间路', () => {
    const straight = buildRoute({ x: 70, y: 70 }, { x: 190, y: 180 })
    expect(straight).toEqual([{ x: 70, y: 70 }, { x: 190, y: 70 }, { x: 190, y: 180 }])

    const detour = buildRoute({ x: 70, y: 70 }, { x: 320, y: 180 })
    expect(detour.length).toBe(4)
    expect(ROAD_X).toContain(detour[1].x)
    expect(detour[1].y).toBe(70)
    expect(detour[2].y).toBe(180)
    expect(detour[0]).toEqual({ x: 70, y: 70 })
    expect(detour[3]).toEqual({ x: 320, y: 180 })
    // 每段都是水平或垂直的
    for (let i = 1; i < detour.length; i += 1) {
      expect(detour[i].x === detour[i - 1].x || detour[i].y === detour[i - 1].y).toBe(true)
    }
  })

  it('按比例取点与截取已走路径：0 在起点、1 在终点、中间落在折线上', () => {
    const route = buildRoute({ x: 70, y: 70 }, { x: 320, y: 180 })
    expect(pointAt(route, 0)).toEqual(route[0])
    expect(pointAt(route, 1)).toEqual(route[route.length - 1])

    const mid = pointAt(route, 0.5)
    const total = routeLength(route)
    expect(total).toBeGreaterThan(0)
    expect(Number.isFinite(mid.x) && Number.isFinite(mid.y)).toBe(true)

    const half = routeUntil(route, 0.5)
    expect(half[0]).toEqual(route[0])
    expect(half[half.length - 1]).toEqual(mid)
    expect(routeUntil(route, 0)).toEqual([route[0]])
    expect(routeUntil(route, 1)).toEqual(route)
  })

  it('按订单状态给出地图阶段与骑手进度', () => {
    expect(mapPhase({ status: 'CREATED', paymentStatus: 'UNPAID' })).toBe('waiting_pay')
    expect(mapPhase({ status: 'CREATED', paymentStatus: 'PAID' })).toBe('waiting_merchant')
    expect(mapPhase({ status: 'ACCEPTED' })).toBe('preparing')
    expect(mapPhase({ status: 'DELIVERING' })).toBe('delivering')
    expect(mapPhase({ status: 'DELIVERED' })).toBe('arrived')
    expect(mapPhase({ status: 'COMPLETED' })).toBe('arrived')
    expect(mapPhase({ status: 'CANCELLED' })).toBe('cancelled')

    const paidAt = '2026-12-22T10:00:00.000Z'
    const start = Date.parse(paidAt)
    expect(riderProgress({ status: 'ACCEPTED', paidAt }, start + 999999)).toBe(0)
    expect(riderProgress({ status: 'DELIVERED' }, start)).toBe(1)

    const early = riderProgress({ status: 'DELIVERING', paidAt }, start + 1000)
    const later = riderProgress({ status: 'DELIVERING', paidAt }, start + DELIVERY_WINDOW_MS / 2)
    const finished = riderProgress({ status: 'DELIVERING', paidAt }, start + DELIVERY_WINDOW_MS * 3)
    expect(early).toBeGreaterThanOrEqual(0)
    expect(later).toBeGreaterThan(early)
    expect(finished).toBeLessThanOrEqual(0.97)
    expect(finished).toBeGreaterThan(later)
  })

  it('仅在配送中计算预计剩余分钟数', () => {
    const now = Date.parse('2026-12-22T10:05:00.000Z')
    expect(etaMinutes({ status: 'ACCEPTED', paidAt: '2026-12-22T10:00:00.000Z' }, now)).toBeNull()
    const eta = etaMinutes({ status: 'DELIVERING', paidAt: '2026-12-22T10:00:00.000Z' }, now)
    expect(eta).toBeGreaterThanOrEqual(1)
    expect(eta).toBeLessThanOrEqual(10)
    expect(etaMinutes({ status: 'DELIVERED' }, now)).toBeNull()
  })
})
