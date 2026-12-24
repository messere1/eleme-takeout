// 配送地图领域逻辑（纯函数，便于单测）。
// 后端未提供实时定位 / 轨迹接口：门店、收货点、路线与骑手位置由订单地址与时间确定性推演，
// 同一订单重复打开得到相同的坐标与路径，避免“地图乱跳”。页面明确标注为示意地图。

export const MAP_VIEW = { width: 800, height: 560 }

// 模拟路网（校园周边街区）：所有兴趣点都落在道路交点上，路线沿路网行进。
export const ROAD_X = [70, 190, 320, 450, 590, 730]
export const ROAD_Y = [70, 180, 290, 400, 490]

export const ROAD_NAMES_X = ['敬业路', '北洋大道', '青年路', '规划路', '学苑路', '东门路']
export const ROAD_NAMES_Y = ['集贤道', '津沽路', '书山路', '海棠街', '南大路']

// 街区图块：落在相邻道路之间，按确定性规则分为楼块 / 绿地 / 水面。
export const MAP_BLOCKS = (() => {
  const blocks = []
  for (let i = 0; i < ROAD_X.length - 1; i += 1) {
    for (let j = 0; j < ROAD_Y.length - 1; j += 1) {
      const x = ROAD_X[i] + 16
      const y = ROAD_Y[j] + 16
      const w = ROAD_X[i + 1] - ROAD_X[i] - 32
      const h = ROAD_Y[j + 1] - ROAD_Y[j] - 32
      const kindSeed = (i * 7 + j * 5) % 11
      const kind = kindSeed === 0 ? 'park' : kindSeed === 5 ? 'water' : 'building'
      blocks.push({ x, y, w, h, kind, tint: (i + j) % 3 })
    }
  }
  return blocks
})()

// 骑手配送阶段的模拟时长：订单支付后按这个窗口把进度从起点推到终点。
export const DELIVERY_WINDOW_MS = 10 * 60 * 1000

export function hashText(text) {
  let hash = 2166136261
  const source = String(text ?? '')
  for (let i = 0; i < source.length; i += 1) {
    hash ^= source.charCodeAt(i)
    hash = Math.imul(hash, 16777619)
  }
  return hash >>> 0
}

function rand01(seed) {
  let t = (seed + 0x6d2b79f5) >>> 0
  t = Math.imul(t ^ (t >>> 15), t | 1)
  t ^= t + Math.imul(t ^ (t >>> 7), t | 61)
  return ((t ^ (t >>> 14)) >>> 0) / 4294967296
}

function pick(seed, length) {
  return Math.min(length - 1, Math.floor(rand01(seed) * length))
}

/** 地址 → 道路交点坐标（确定性）。 */
export function mapPointForAddress(address, salt = '') {
  const seed = hashText(`${salt}|${address || ''}`)
  return {
    x: ROAD_X[pick(seed, ROAD_X.length)],
    y: ROAD_Y[pick((seed ^ 0x9e3779b9) >>> 0, ROAD_Y.length)],
  }
}

/** 门店与收货点的地图坐标：同址时把收货点挪到相邻路口，保证两点可区分。 */
export function mapEndpoints(order, shop) {
  const storeLabel = shop?.shopAddress || shop?.shopName || `店铺 ${order?.shopId ?? ''}`
  const destLabel = order?.deliveryAddress || order?.userAddress || '收货地址'
  const store = mapPointForAddress(storeLabel, 'store')
  let dest = mapPointForAddress(destLabel, 'dest')
  if (dest.x === store.x && dest.y === store.y) {
    dest = {
      x: ROAD_X[(ROAD_X.indexOf(dest.x) + 2) % ROAD_X.length],
      y: ROAD_Y[(ROAD_Y.indexOf(dest.y) + 1) % ROAD_Y.length],
    }
  }
  return { store, dest }
}

function dedupe(points) {
  const out = []
  for (const p of points) {
    const last = out[out.length - 1]
    if (!last || last.x !== p.x || last.y !== p.y) out.push(p)
  }
  return out
}

/**
 * 生成沿路网行进的折线路径：起点 → 中间纵向道路 → 终点。
 * 相邻两条道路之间没有中间道路时退化为一次 L 形转弯。
 */
export function buildRoute(start, end) {
  const points = [start]
  if (start.x === end.x || start.y === end.y) {
    points.push(end)
    return dedupe(points)
  }
  const low = Math.min(start.x, end.x)
  const high = Math.max(start.x, end.x)
  const mids = ROAD_X.filter((x) => x > low && x < high)
  if (mids.length) {
    const mid = mids[hashText(`${start.x},${start.y},${end.x},${end.y}`) % mids.length]
    points.push({ x: mid, y: start.y }, { x: mid, y: end.y }, end)
  } else {
    points.push({ x: end.x, y: start.y }, end)
  }
  return dedupe(points)
}

export function routeLength(points) {
  let total = 0
  for (let i = 1; i < points.length; i += 1) {
    total += Math.abs(points[i].x - points[i - 1].x) + Math.abs(points[i].y - points[i - 1].y)
  }
  return total
}

/** 路径上按比例取点（ratio 0→起点，1→终点）。 */
export function pointAt(points, ratio) {
  if (!points?.length) return null
  if (points.length === 1) return { ...points[0] }
  const total = routeLength(points)
  if (total === 0) return { ...points[0] }
  const target = Math.min(1, Math.max(0, Number(ratio) || 0)) * total
  let walked = 0
  for (let i = 1; i < points.length; i += 1) {
    const from = points[i - 1]
    const to = points[i]
    const seg = Math.abs(to.x - from.x) + Math.abs(to.y - from.y)
    if (walked + seg >= target) {
      const local = seg === 0 ? 0 : (target - walked) / seg
      return {
        x: Math.round(from.x + (to.x - from.x) * local),
        y: Math.round(from.y + (to.y - from.y) * local),
      }
    }
    walked += seg
  }
  return { ...points[points.length - 1] }
}

/** 路径从起点到 ratio 处的已走过折线（用于高亮已行驶部分）。 */
export function routeUntil(points, ratio) {
  if (!points?.length) return []
  if (points.length === 1) return [{ ...points[0] }]
  const total = routeLength(points)
  if (total === 0) return [{ ...points[0] }]
  const target = Math.min(1, Math.max(0, Number(ratio) || 0)) * total
  const out = [{ ...points[0] }]
  let walked = 0
  for (let i = 1; i < points.length; i += 1) {
    const from = points[i - 1]
    const to = points[i]
    const seg = Math.abs(to.x - from.x) + Math.abs(to.y - from.y)
    if (walked + seg < target) {
      out.push({ ...to })
      walked += seg
      continue
    }
    const local = seg === 0 ? 0 : (target - walked) / seg
    out.push({
      x: Math.round(from.x + (to.x - from.x) * local),
      y: Math.round(from.y + (to.y - from.y) * local),
    })
    break
  }
  return dedupe(out)
}

/** 订单在配送地图上的阶段。 */
export function mapPhase(order) {
  if (!order) return 'unknown'
  if (order.status === 'CANCELLED') return 'cancelled'
  if (order.status === 'COMPLETED' || order.status === 'DELIVERED') return 'arrived'
  if (order.status === 'DELIVERING') return 'delivering'
  if (order.status === 'ACCEPTED') return 'preparing'
  if (order.paymentStatus === 'PAID') return 'waiting_merchant'
  return 'waiting_pay'
}

/** 骑手沿路线的进度（0~1）。未开始配送时停在门店；送达后为 1。 */
export function riderProgress(order, now = Date.now()) {
  const phase = mapPhase(order)
  if (phase === 'arrived') return 1
  if (phase !== 'delivering') return 0
  const paidAt = Date.parse(order?.paidAt || order?.createdAt || '')
  if (Number.isNaN(paidAt)) return 0.08
  const elapsed = Math.max(0, Number(now) - paidAt)
  return Math.min(0.97, 0.08 + 0.89 * Math.min(1, elapsed / DELIVERY_WINDOW_MS))
}

/** 配送中预计剩余分钟数；非配送阶段返回 null。 */
export function etaMinutes(order, now = Date.now()) {
  if (mapPhase(order) !== 'delivering') return null
  const remainRatio = 1 - riderProgress(order, now)
  return Math.max(1, Math.ceil((remainRatio * DELIVERY_WINDOW_MS) / 60000))
}

export function phaseText(phase) {
  return {
    'waiting_pay': '等待支付',
    'waiting_merchant': '等待商家接单',
    preparing: '商家备餐中',
    delivering: '骑手配送中',
    arrived: '订单已送达',
    cancelled: '订单已取消',
    unknown: '订单状态未知',
  }[phase] || '订单状态未知'
}

export function phaseDetail(phase, eta = null) {
  return {
    'waiting_pay': '支付完成后商家才能接单',
    'waiting_merchant': '商家接单后会安排骑手取餐',
    preparing: '商家正在准备餐品，骑手即将取餐',
    delivering: eta ? `预计 ${eta} 分钟后送达` : '骑手正在前往收货地址',
    arrived: '餐品已送达，请及时取餐',
    cancelled: '订单已取消，不再配送',
    unknown: '',
  }[phase] || ''
}
