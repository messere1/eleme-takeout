// 订单配送地图（示意地图）：坐标、路线、骑手位置与预计送达时间由服务端推演。
// 后端不提供真实经纬度/定位，返回的是 800×560 示意地图空间内的稳定坐标。
import { get } from './client'

export function getOrderMap(orderId) {
  return get(`/orders/${orderId}/map`)
}
