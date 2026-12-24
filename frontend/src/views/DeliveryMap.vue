<script setup>
// 配送地图：展示门店、收货点与骑手位置（示意地图）。
// 数据来自订单详情与公开店铺接口；后端暂无实时定位/轨迹接口，地图与骑手位置由
// domain/deliveryMap 按订单地址与时间确定性推演，并随订单状态轮询刷新。
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getOrder, deliverOrder, listRiderOrders } from '@/api/order'
import { getOrderMap } from '@/api/v2/map'
import { getShop } from '@/api/shop'
import { useNow } from '@/composables/useNow'
import {
  MAP_BLOCKS,
  MAP_VIEW,
  ROAD_NAMES_X,
  ROAD_NAMES_Y,
  ROAD_X,
  ROAD_Y,
  buildRoute,
  etaMinutes,
  mapEndpoints,
  mapPhase,
  phaseDetail,
  phaseText,
  pointAt,
  riderProgress,
  routeUntil,
} from '@/domain/deliveryMap'
import { errorMessage } from '@/utils/errors'
import { formatDateTime } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const orderId = Number(route.params.id)

// 顾客 / 商家 / 骑手共用同一张地图，由路由前缀决定视角：
// 顾客订单 /orders/:id/map，商家 /merchant/orders/:id/map，骑手 /rider/orders/:id/map。
const viewer = computed(() => {
  if (route.path.startsWith('/merchant/')) return 'MERCHANT'
  if (route.path.startsWith('/rider/')) return 'RIDER'
  return 'CUSTOMER'
})
const isCustomer = computed(() => viewer.value === 'CUSTOMER')
const backTarget = computed(() => (
  viewer.value === 'RIDER' ? '/rider'
    : viewer.value === 'MERCHANT' ? '/merchant/orders'
      : `/orders/${orderId}`
))
const backLabel = computed(() => (
  viewer.value === 'RIDER' ? '← 返回配送台'
    : viewer.value === 'MERCHANT' ? '← 返回订单管理'
      : '← 返回订单'
))

const order = ref(null)
const shop = ref(null)
const mapData = ref(null)
const riderOrders = ref([])
const loadError = ref('')
const delivering = ref(false)
const deliverError = ref('')
const { now } = useNow(1000)

let pollTimer = null

const phase = computed(() => mapPhase(order.value))
// 地图坐标与路线优先取后端（同一地址稳定推演）；接口不可用时回退到前端本地推演。
const endpoints = computed(() => {
  const map = mapData.value
  if (map?.store && map?.destination) {
    return {
      store: { x: map.store.x, y: map.store.y },
      dest: { x: map.destination.x, y: map.destination.y },
    }
  }
  return order.value ? mapEndpoints(order.value, shop.value) : null
})
const routePoints = computed(() => {
  if (Array.isArray(mapData.value?.route) && mapData.value.route.length >= 2) return mapData.value.route
  return endpoints.value ? buildRoute(endpoints.value.store, endpoints.value.dest) : []
})
const progress = computed(() => {
  const server = mapData.value?.rider?.progress
  if (typeof server === 'number' && Number.isFinite(server)) return Math.min(1, Math.max(0, server))
  return riderProgress(order.value, now.value)
})
const eta = computed(() => {
  const server = mapData.value?.etaMinutes
  if (typeof server === 'number' && Number.isFinite(server)) return server
  return etaMinutes(order.value, now.value)
})
const riderPoint = computed(() => {
  const rider = mapData.value?.rider
  if (rider && Number.isFinite(rider.x) && Number.isFinite(rider.y)) return { x: rider.x, y: rider.y }
  return routePoints.value.length ? pointAt(routePoints.value, progress.value) : null
})
const passedPoints = computed(() => (routePoints.value.length ? routeUntil(routePoints.value, progress.value) : []))
const riderVisible = computed(() => phase.value === 'delivering')

function toPath(points) {
  return points.map((p, index) => `${index === 0 ? 'M' : 'L'}${p.x} ${p.y}`).join(' ')
}

const fullPath = computed(() => toPath(routePoints.value))
const passedPath = computed(() => toPath(passedPoints.value))

const shopName = computed(
  () => shop.value?.shopName || order.value?.shopName || `店铺 #${order.value?.shopId ?? ''}`,
)
const shopAddress = computed(() => shop.value?.shopAddress || '')
// 订单详情对地址做了脱敏；骑手端另从“我的配送”列表拿完整地址用于配送。
const riderOrder = computed(
  () => riderOrders.value.find((o) => Number(o.id) === orderId) || null,
)
const deliveryAddress = computed(() => (
  (viewer.value === 'RIDER' ? riderOrder.value?.deliveryAddress : '')
  || order.value?.deliveryAddress || order.value?.userAddress || '收货地址'
))
const recipientText = computed(() => {
  if (viewer.value !== 'RIDER' || !riderOrder.value) return ''
  const name = riderOrder.value.recipientName || ''
  const phone = riderOrder.value.recipientPhone || ''
  return [name, phone].filter(Boolean).join(' · ')
})

function clip(text, max = 9) {
  const value = String(text || '')
  return value.length > max ? `${value.slice(0, max)}…` : value
}

const storeLabel = computed(() => clip(shopName.value))
const destLabel = computed(() => '收货地址')

// —— 地图缩放 ——
const zoom = ref(1)
const MIN_ZOOM = 1
const MAX_ZOOM = 2.4
const mapCenter = computed(() => {
  if (!endpoints.value) return { x: MAP_VIEW.width / 2, y: MAP_VIEW.height / 2 }
  return {
    x: (endpoints.value.store.x + endpoints.value.dest.x) / 2,
    y: (endpoints.value.store.y + endpoints.value.dest.y) / 2,
  }
})
const viewBox = computed(() => {
  const w = MAP_VIEW.width / zoom.value
  const h = MAP_VIEW.height / zoom.value
  const x = Math.min(Math.max(mapCenter.value.x - w / 2, 0), MAP_VIEW.width - w)
  const y = Math.min(Math.max(mapCenter.value.y - h / 2, 0), MAP_VIEW.height - h)
  return `${x.toFixed(1)} ${y.toFixed(1)} ${w.toFixed(1)} ${h.toFixed(1)}`
})
function zoomBy(delta) {
  zoom.value = Math.min(MAX_ZOOM, Math.max(MIN_ZOOM, Number((zoom.value + delta).toFixed(2))))
}
function resetView() {
  zoom.value = 1
}

// —— 订单进度 ——
const steps = computed(() => {
  const o = order.value
  if (!o) return []
  const reached = o.status === 'COMPLETED' ? 5
    : o.status === 'DELIVERED' ? 4
      : o.status === 'DELIVERING' ? 3
        : o.status === 'ACCEPTED' ? 2
          : o.paymentStatus === 'PAID' ? 1 : 0
  return [
    { key: 'CREATED', label: '已下单', time: o.createdAt ? formatDateTime(o.createdAt, '—') : '', done: reached >= 0 },
    { key: 'PAID', label: '已支付', time: o.paidAt ? formatDateTime(o.paidAt, '—') : '', done: reached >= 1 },
    { key: 'ACCEPTED', label: '商家接单', time: '', done: reached >= 2 },
    { key: 'DELIVERING', label: '骑手配送', time: '', done: reached >= 3 },
    { key: 'DELIVERED', label: '已送达', time: '', done: reached >= 4 },
  ]
})

async function refreshOrder() {
  try {
    order.value = await getOrder(orderId)
  } catch {
    /* 轮询失败保留上一次数据，不打断地图展示 */
  }
}

async function loadRiderOrders() {
  try {
    riderOrders.value = (await listRiderOrders()) || []
  } catch {
    riderOrders.value = []
  }
}

async function loadMapData() {
  try {
    mapData.value = await getOrderMap(orderId)
  } catch {
    mapData.value = null
  }
}

async function markDelivered() {
  if (delivering.value) return
  delivering.value = true
  deliverError.value = ''
  try {
    await deliverOrder(orderId)
    await refreshOrder()
  } catch (error) {
    deliverError.value = errorMessage(error, '确认送达失败，请稍后重试')
  } finally {
    delivering.value = false
  }
}

onMounted(async () => {
  try {
    order.value = await getOrder(orderId)
    if (order.value?.shopId) {
      try {
        shop.value = await getShop(order.value.shopId)
      } catch {
        shop.value = null
      }
    }
  } catch (error) {
    loadError.value = errorMessage(error, '无法加载订单，请确认已登录且订单存在')
  }
  await loadMapData()
  if (viewer.value === 'RIDER') await loadRiderOrders()
  if (import.meta.env.MODE !== 'test') {
    pollTimer = setInterval(() => {
      refreshOrder()
      loadMapData()
      if (viewer.value === 'RIDER') loadRiderOrders()
    }, 8000)
  }
})

onBeforeUnmount(() => {
  if (pollTimer) clearInterval(pollTimer)
  pollTimer = null
})
</script>

<template>
  <section class="map-page">
    <header class="map-top">
      <button type="button" class="back-btn" data-testid="map-back" @click="router.push(backTarget)">
        {{ backLabel }}
      </button>
      <div class="map-title">
        <h2>配送地图</h2>
        <p v-if="order" class="order-no">{{ order.orderNo }}</p>
      </div>
      <span v-if="order" class="phase-pill" :class="`ph-${phase}`">{{ phaseText(phase) }}</span>
    </header>

    <p v-if="loadError" class="error-box" data-testid="map-error">{{ loadError }}</p>

    <template v-else-if="order && endpoints">
      <div class="map-stage">
        <svg
          class="map-svg"
          :viewBox="viewBox"
          role="img"
          aria-label="配送示意地图：标注门店、收货地址与骑手位置"
          data-testid="map-svg"
        >
          <rect x="0" y="0" :width="MAP_VIEW.width" :height="MAP_VIEW.height" class="map-bg" />

          <!-- 街区 -->
          <rect
            v-for="(block, index) in MAP_BLOCKS"
            :key="`b-${index}`"
            :x="block.x"
            :y="block.y"
            :width="block.w"
            :height="block.h"
            rx="8"
            class="block"
            :class="[`block-${block.kind}`, `tint-${block.tint}`]"
          />

          <!-- 道路：先描边再铺白 -->
          <g class="roads">
            <template v-for="(x, i) in ROAD_X" :key="`vx-${x}`">
              <line :x1="x" y1="0" :x2="x" :y2="MAP_VIEW.height" class="road-edge" />
              <line :x1="x" y1="0" :x2="x" :y2="MAP_VIEW.height" class="road" />
              <text :x="x + 7" y="18" class="road-label">{{ ROAD_NAMES_X[i] }}</text>
            </template>
            <template v-for="(y, i) in ROAD_Y" :key="`hy-${y}`">
              <line x1="0" :y1="y" :x2="MAP_VIEW.width" :y2="y" class="road-edge" />
              <line x1="0" :y1="y" :x2="MAP_VIEW.width" :y2="y" class="road" />
              <text x="8" :y="y - 5" class="road-label">{{ ROAD_NAMES_Y[i] }}</text>
            </template>
          </g>

          <!-- 路线 -->
          <g class="route">
            <path :d="fullPath" class="route-casing" />
            <path :d="fullPath" class="route-remain" />
            <path v-if="progress > 0" :d="passedPath" class="route-passed" data-testid="map-route-passed" />
          </g>

          <!-- 门店 -->
          <g :transform="`translate(${endpoints.store.x} ${endpoints.store.y})`" data-testid="map-store">
            <circle r="20" class="marker-halo store-halo" />
            <circle r="13" class="marker-dot store-dot" />
            <text text-anchor="middle" dy="4.5" class="marker-icon">🏪</text>
            <text text-anchor="middle" y="33" class="marker-label">{{ storeLabel }}</text>
          </g>

          <!-- 收货地址 -->
          <g :transform="`translate(${endpoints.dest.x} ${endpoints.dest.y})`" data-testid="map-dest">
            <circle r="20" class="marker-halo home-halo" />
            <circle r="13" class="marker-dot home-dot" />
            <text text-anchor="middle" dy="4.5" class="marker-icon">🏠</text>
            <text text-anchor="middle" y="33" class="marker-label">{{ destLabel }}</text>
          </g>

          <!-- 骑手 -->
          <g
            v-if="riderVisible && riderPoint"
            :transform="`translate(${riderPoint.x} ${riderPoint.y})`"
            data-testid="map-rider"
            class="rider"
          >
            <circle r="17" class="rider-pulse" />
            <circle r="13" class="rider-dot" />
            <text text-anchor="middle" dy="4.5" class="marker-icon">🛵</text>
          </g>
        </svg>

        <div class="map-controls" role="group" aria-label="地图缩放">
          <button type="button" data-testid="map-zoom-in" :disabled="zoom >= MAX_ZOOM" @click="zoomBy(0.35)">＋</button>
          <button type="button" data-testid="map-zoom-out" :disabled="zoom <= MIN_ZOOM" @click="zoomBy(-0.35)">－</button>
          <button type="button" data-testid="map-zoom-reset" @click="resetView">定位</button>
        </div>

        <div class="map-legend">
          <span><i class="dot store" />门店</span>
          <span><i class="dot home" />收货点</span>
          <span><i class="dot rider" />骑手</span>
        </div>
        <span class="map-note">示意地图 · 位置按订单状态与地址推演</span>
      </div>

      <section class="sheet">
        <div class="sheet-head">
          <div>
            <h3 data-testid="map-headline">{{ phaseText(phase) }}</h3>
            <p class="sheet-sub" data-testid="map-detail">{{ phaseDetail(phase, eta) }}</p>
          </div>
          <span v-if="phase === 'delivering' && eta" class="eta-badge" data-testid="map-eta">
            约 {{ eta }} 分钟
          </span>
        </div>

        <ol v-if="phase !== 'cancelled'" class="timeline" aria-label="订单进度">
          <li v-for="(step, index) in steps" :key="step.key" class="tl-node" :class="{ done: step.done }">
            <span class="tl-dot" />
            <span class="tl-label">{{ step.label }}</span>
            <span class="tl-time">{{ step.time }}</span>
          </li>
        </ol>

        <div class="places">
          <div class="place">
            <span class="place-badge store">店</span>
            <div class="place-body">
              <strong data-testid="map-shop-name">{{ shopName }}</strong>
              <small>{{ shopAddress || '门店位置以店铺页为准' }}</small>
            </div>
            <RouterLink v-if="isCustomer && order.shopId" :to="`/shops/${order.shopId}`" class="place-link">进店 ›</RouterLink>
          </div>
          <div class="place">
            <span class="place-badge home">收</span>
            <div class="place-body">
              <strong>收货地址</strong>
              <small data-testid="map-address">{{ deliveryAddress }}</small>
              <small v-if="recipientText" class="recipient-line" data-testid="map-recipient">{{ recipientText }}</small>
            </div>
          </div>
        </div>

        <div class="sheet-actions">
          <template v-if="isCustomer">
            <RouterLink :to="`/orders/${order.id}`" class="ghost-btn" data-testid="map-order-link">查看订单详情</RouterLink>
            <RouterLink
              v-if="phase === 'waiting_pay'"
              :to="`/orders/${order.id}/pay`"
              class="primary-btn"
            >去支付</RouterLink>
          </template>
          <template v-else-if="viewer === 'MERCHANT'">
            <RouterLink to="/merchant/orders" class="ghost-btn" data-testid="map-merchant-orders-link">返回订单管理</RouterLink>
          </template>
          <template v-else>
            <RouterLink to="/rider" class="ghost-btn" data-testid="map-rider-home-link">返回配送台</RouterLink>
            <button
              v-if="phase === 'delivering'"
              type="button"
              class="primary-btn deliver-action"
              data-testid="map-deliver"
              :disabled="delivering"
              @click="markDelivered"
            >{{ delivering ? '提交中…' : '确认送达' }}</button>
          </template>
        </div>
        <p v-if="deliverError" class="error-box" data-testid="map-deliver-error">{{ deliverError }}</p>
      </section>
    </template>

    <p v-else class="loading-tip">地图加载中…</p>
  </section>
</template>

<style scoped>
.map-page {
  max-width: 46rem;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 0.8rem;
}
.map-top {
  display: flex;
  align-items: center;
  gap: 0.75rem;
  flex-wrap: wrap;
}
.back-btn {
  border: none;
  background: transparent;
  color: #666;
  cursor: pointer;
  padding: 0;
  font-size: 0.86rem;
}
.back-btn:hover {
  color: var(--brand-primary);
}
.map-title {
  flex: 1;
  min-width: 0;
}
.map-title h2 {
  margin: 0;
  font-size: 1.12rem;
}
.order-no {
  margin: 0;
  color: var(--text-muted);
  font-size: 0.78rem;
  word-break: break-all;
}
.phase-pill {
  border-radius: 999px;
  padding: 0.2rem 0.75rem;
  font-size: 0.8rem;
  background: #fff3ea;
  color: #d9480f;
  white-space: nowrap;
}
.phase-pill.ph-delivering {
  background: #eaf4ff;
  color: #1a6fd6;
}
.phase-pill.ph-arrived {
  background: #edf9f0;
  color: #1f7a3e;
}
.phase-pill.ph-cancelled {
  background: #f2f4f7;
  color: #6b7280;
}

.map-stage {
  position: relative;
  border-radius: 18px;
  overflow: hidden;
  background: #e9eef5;
  box-shadow: var(--shadow-card);
  border: 1px solid var(--border-soft);
}
.map-svg {
  display: block;
  width: 100%;
  height: 24rem;
}
.map-bg { fill: #eef2f7; }
.block { stroke: rgba(148, 163, 184, 0.16); stroke-width: 1; }
.block-building { fill: #e2e8f1; }
.block-building.tint-1 { fill: #e6ebf3; }
.block-building.tint-2 { fill: #dfe6ef; }
.block-park { fill: #d5ead9; }
.block-water { fill: #cfe1f2; }

.road-edge { stroke: #d7dee8; stroke-width: 18; }
.road { stroke: #ffffff; stroke-width: 14; }
.road-label {
  font-size: 9px;
  fill: #8996a8;
  letter-spacing: 0.06em;
  user-select: none;
}

.route-casing { fill: none; stroke: #ffffff; stroke-width: 8; stroke-linejoin: round; stroke-linecap: round; }
.route-remain { fill: none; stroke: #ffb37a; stroke-width: 4.5; stroke-dasharray: 9 8; stroke-linejoin: round; stroke-linecap: round; }
.route-passed { fill: none; stroke: #ff5500; stroke-width: 4.5; stroke-linejoin: round; stroke-linecap: round; }

.marker-halo { fill: transparent; }
.store-halo { fill: rgba(255, 85, 0, 0.16); }
.home-halo { fill: rgba(47, 111, 235, 0.16); }
.marker-dot { stroke: #ffffff; stroke-width: 3; }
.store-dot { fill: #ff5500; }
.home-dot { fill: #2f6feb; }
.marker-icon { font-size: 14px; pointer-events: none; }
.marker-label {
  font-size: 11px;
  font-weight: 600;
  fill: #1f2937;
  paint-order: stroke;
  stroke: #ffffff;
  stroke-width: 3px;
  stroke-linejoin: round;
}

.rider-dot { fill: #1a6fd6; stroke: #ffffff; stroke-width: 3; }
.rider-pulse {
  fill: rgba(26, 111, 214, 0.18);
  stroke: rgba(26, 111, 214, 0.35);
  stroke-width: 1;
  transform-origin: center;
  animation: rider-pulse 1.8s ease-out infinite;
}
@keyframes rider-pulse {
  0% { transform: scale(0.75); opacity: 0.9; }
  100% { transform: scale(1.35); opacity: 0; }
}

.map-controls {
  position: absolute;
  right: 0.6rem;
  top: 0.6rem;
  display: flex;
  flex-direction: column;
  gap: 0.35rem;
  background: rgba(255, 255, 255, 0.92);
  border-radius: 12px;
  padding: 0.3rem;
  box-shadow: 0 4px 14px rgba(15, 23, 42, 0.12);
}
.map-controls button {
  min-width: 2rem;
  height: 2rem;
  border: none;
  border-radius: 8px;
  padding: 0 0.35rem;
  background: #f5f7fa;
  color: #334155;
  font-size: 0.8rem;
  font-weight: 700;
  white-space: nowrap;
  cursor: pointer;
}
.map-controls button:disabled { opacity: 0.4; cursor: not-allowed; }
.map-controls button:hover:not(:disabled) { background: #fff1e7; color: var(--brand-primary-deep); }

.map-legend {
  position: absolute;
  left: 0.6rem;
  bottom: 0.6rem;
  display: flex;
  gap: 0.6rem;
  flex-wrap: wrap;
  background: rgba(255, 255, 255, 0.92);
  border-radius: 999px;
  padding: 0.28rem 0.7rem;
  font-size: 0.72rem;
  color: #475569;
  box-shadow: 0 4px 14px rgba(15, 23, 42, 0.1);
}
.map-legend span { display: inline-flex; align-items: center; gap: 0.3rem; }
.dot { display: inline-block; width: 0.5rem; height: 0.5rem; border-radius: 50%; }
.dot.store { background: #ff5500; }
.dot.home { background: #2f6feb; }
.dot.rider { background: #1a6fd6; }
.map-note {
  position: absolute;
  right: 0.6rem;
  bottom: 0.6rem;
  font-size: 0.68rem;
  color: #64748b;
  background: rgba(255, 255, 255, 0.82);
  padding: 0.12rem 0.5rem;
  border-radius: 6px;
}

.sheet {
  background: #ffffff;
  border-radius: 18px;
  box-shadow: var(--shadow-card);
  border: 1px solid var(--border-soft);
  padding: 1.1rem 1.2rem;
  display: flex;
  flex-direction: column;
  gap: 0.8rem;
}
.sheet-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 0.8rem;
  flex-wrap: wrap;
}
.sheet-head h3 {
  margin: 0;
  font-size: 1.1rem;
}
.sheet-sub {
  margin: 0.2rem 0 0;
  color: var(--text-muted);
  font-size: 0.84rem;
}
.eta-badge {
  background: #eaf4ff;
  color: #1a6fd6;
  border-radius: 999px;
  padding: 0.25rem 0.75rem;
  font-size: 0.82rem;
  font-weight: 700;
  white-space: nowrap;
}

.timeline {
  list-style: none;
  margin: 0;
  padding: 0.65rem 0.6rem;
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 0.3rem;
  background: var(--surface-subtle);
  border: 1px solid var(--border-line);
  border-radius: 12px;
}
.tl-node {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 0.22rem;
  text-align: center;
  min-width: 0;
}
.tl-dot {
  width: 0.58rem;
  height: 0.58rem;
  border-radius: 50%;
  background: #d5dce6;
  box-shadow: 0 0 0 1px #d5dce6;
  border: 2px solid #fff;
}
.tl-node.done .tl-dot {
  background: var(--brand-primary);
  box-shadow: 0 0 0 3px rgba(255, 85, 0, 0.16);
}
.tl-label {
  font-size: 0.72rem;
  color: var(--text-muted);
}
.tl-node.done .tl-label {
  color: var(--text-primary);
  font-weight: 600;
}
.tl-time {
  font-size: 0.62rem;
  color: #a3adbb;
  min-height: 0.9rem;
}

.places {
  display: flex;
  flex-direction: column;
  gap: 0.6rem;
}
.place {
  display: flex;
  align-items: center;
  gap: 0.65rem;
  padding: 0.55rem 0.7rem;
  border: 1px solid var(--border-line);
  border-radius: 12px;
  background: #fff;
}
.place-badge {
  width: 1.9rem;
  height: 1.9rem;
  border-radius: 50%;
  display: grid;
  place-items: center;
  font-size: 0.76rem;
  font-weight: 700;
  color: #fff;
  flex-shrink: 0;
}
.place-badge.store { background: #ff5500; }
.place-badge.home { background: #2f6feb; }
.place-body {
  display: flex;
  flex-direction: column;
  gap: 0.1rem;
  min-width: 0;
  flex: 1;
}
.place-body strong {
  font-size: 0.9rem;
  color: var(--text-primary);
  overflow-wrap: anywhere;
}
.place-body small {
  font-size: 0.78rem;
  color: var(--text-muted);
  overflow-wrap: anywhere;
}
.recipient-line {
  color: var(--text-secondary);
}
.place-link {
  font-size: 0.78rem;
  color: var(--brand-primary);
  text-decoration: none;
  font-weight: 600;
  white-space: nowrap;
}
.sheet-actions {
  display: flex;
  gap: 0.6rem;
  flex-wrap: wrap;
}
.ghost-btn,
.primary-btn {
  border-radius: 999px;
  padding: 0.5rem 1.1rem;
  font-size: 0.84rem;
  font-weight: 600;
  text-decoration: none;
}
.ghost-btn {
  border: 1px solid #e2e6ed;
  color: var(--text-secondary);
  background: #fff;
}
.primary-btn {
  background: var(--brand-gradient);
  color: #fff;
  border: none;
  cursor: pointer;
}
.primary-btn:disabled {
  opacity: 0.6;
  cursor: progress;
}
.error-box {
  background: #fff7f5;
  border: 1px solid #ffd9cc;
  border-radius: 12px;
  padding: 0.8rem 1rem;
  color: #b3261e;
  font-size: 0.86rem;
}
.loading-tip {
  color: #98a2b3;
  text-align: center;
  padding: 2rem 0;
}
@media (max-width: 600px) {
  .map-svg { height: 19rem; }
  .timeline { grid-template-columns: repeat(5, minmax(0, 1fr)); padding: 0.5rem 0.25rem; }
  .tl-label { font-size: 0.66rem; }
  .map-note { display: none; }
}
</style>
