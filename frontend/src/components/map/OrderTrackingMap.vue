<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { getOrderTracking, subscribeOrderTracking } from '@/api/v2/map'
import { DEFAULT_CENTER, formatDistance, loadAMap } from '@/utils/amap'

const props = defineProps({
  orderId: { type: Number, required: true },
  orderStatus: { type: String, default: '' },
  compact: { type: Boolean, default: false },
  externalTracking: { type: Object, default: null },
})

const emit = defineEmits(['loaded'])

const mapContainer = ref(null)
const tracking = ref(null)
const loading = ref(true)
const errorText = ref('')
const mapReady = ref(false)
const mapFallbackReason = ref('')
const streamMode = ref('')

let mapInstance = null
let AMapRef = null
let shopMarker = null
let deliveryMarker = null
let riderMarker = null
let trackPolyline = null
let routePolyline = null
let ridingService = null
let ridingKey = ''
let unsubscribe = null
let animFrame = null
let lastRiderPos = null

const isDelivering = computed(() => tracking.value?.trackingActive === true)

const statusBadgeText = computed(() => {
  const st = tracking.value?.status || props.orderStatus
  if (st === 'DELIVERING') {
    return tracking.value?.riderLocation ? '骑手配送中 · 实时定位' : '骑手已接单 · 等待定位上报'
  }
  if (st === 'ACCEPTED') return '商家已接单 · 等待骑手取餐'
  if (st === 'DELIVERED') return '骑手已送达 · 实时定位已关闭'
  if (st === 'COMPLETED') return '订单已完成 · 历史配送轨迹'
  if (st === 'CANCELLED') return '订单已取消'
  return '配送位置预览'
})

const modeLabel = computed(() => {
  if (!isDelivering.value) return '静态快照'
  if (streamMode.value === 'sse') return 'SSE 实时推送'
  if (streamMode.value === 'poll') return '定时同步'
  return '同步中'
})

function escapeHtml(text) {
  return String(text || '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
}

function pinHtml(kind, label) {
  const safe = escapeHtml(label)
  if (kind === 'shop') {
    return `<div class="tk-pin tk-pin-shop"><span class="tk-pin-ico">店</span><span class="tk-pin-txt">${safe}</span></div>`
  }
  if (kind === 'delivery') {
    return `<div class="tk-pin tk-pin-home"><span class="tk-pin-ico">收</span><span class="tk-pin-txt">${safe}</span></div>`
  }
  return `<div class="tk-pin tk-pin-rider"><span class="tk-rider-pulse"></span><span class="tk-pin-ico">骑</span><span class="tk-pin-txt">${safe}</span></div>`
}

function animateRiderTo(targetLngLat) {
  if (!riderMarker) return
  if (animFrame) {
    cancelAnimationFrame(animFrame)
    animFrame = null
  }
  if (!lastRiderPos) {
    lastRiderPos = targetLngLat
    riderMarker.setPosition(targetLngLat)
    return
  }
  const start = [...lastRiderPos]
  const end = [...targetLngLat]
  const duration = 900
  const startTime = performance.now()
  const step = (now) => {
    const t = Math.min(1, (now - startTime) / duration)
    const eased = 1 - Math.pow(1 - t, 3)
    const lng = start[0] + (end[0] - start[0]) * eased
    const lat = start[1] + (end[1] - start[1]) * eased
    riderMarker?.setPosition([lng, lat])
    lastRiderPos = [lng, lat]
    if (t < 1) {
      animFrame = requestAnimationFrame(step)
    } else {
      animFrame = null
    }
  }
  animFrame = requestAnimationFrame(step)
}

function drawOverlays(data, fitView = false) {
  if (!mapInstance || !AMapRef || !data) return
  const AMap = AMapRef
  const shopPos = data.shop ? [Number(data.shop.lng), Number(data.shop.lat)] : null
  const deliveryPos = data.delivery ? [Number(data.delivery.lng), Number(data.delivery.lat)] : null
  const riderPos = data.trackingActive && data.riderLocation
    ? [Number(data.riderLocation.lng), Number(data.riderLocation.lat)]
    : null

  const fitTargets = []

  if (shopPos) {
    if (!shopMarker) {
      shopMarker = new AMap.Marker({
        position: shopPos,
        content: pinHtml('shop', data.shop.label || '取餐店铺'),
        offset: new AMap.Pixel(-16, -34),
        zIndex: 110,
      })
      mapInstance.add(shopMarker)
    } else {
      shopMarker.setPosition(shopPos)
    }
    fitTargets.push(shopMarker)
  }

  if (deliveryPos) {
    if (!deliveryMarker) {
      deliveryMarker = new AMap.Marker({
        position: deliveryPos,
        content: pinHtml('delivery', '收货地'),
        offset: new AMap.Pixel(-16, -34),
        zIndex: 115,
      })
      mapInstance.add(deliveryMarker)
    } else {
      deliveryMarker.setPosition(deliveryPos)
    }
    fitTargets.push(deliveryMarker)
  }

  if (riderPos) {
    const label = data.rider?.name ? `${data.rider.name}` : '配送骑手'
    if (!riderMarker) {
      riderMarker = new AMap.Marker({
        position: riderPos,
        content: pinHtml('rider', label),
        offset: new AMap.Pixel(-18, -36),
        zIndex: 130,
      })
      lastRiderPos = riderPos
      mapInstance.add(riderMarker)
    } else {
      animateRiderTo(riderPos)
    }
    fitTargets.push(riderMarker)
  } else if (riderMarker) {
    mapInstance.remove(riderMarker)
    riderMarker = null
    lastRiderPos = null
  }

  // 已走轨迹（实线）
  const trackPts = (data.track || []).map((p) => [Number(p.lng), Number(p.lat)])
  if (trackPts.length >= 2) {
    if (!trackPolyline) {
      trackPolyline = new AMap.Polyline({
        path: trackPts,
        strokeColor: '#ff5a1f',
        strokeWeight: 5,
        strokeOpacity: 0.9,
        lineJoin: 'round',
        lineCap: 'round',
      })
      mapInstance.add(trackPolyline)
    } else {
      trackPolyline.setPath(trackPts)
    }
  } else if (trackPolyline) {
    mapInstance.remove(trackPolyline)
    trackPolyline = null
  }

  // 预计路线（高德骑行规划，失败时退化为虚线）
  const routeFrom = riderPos || shopPos
  if (routeFrom && deliveryPos) {
    const key = `${routeFrom[0].toFixed(4)},${routeFrom[1].toFixed(4)}->${deliveryPos[0].toFixed(4)},${deliveryPos[1].toFixed(4)}`
    if (key !== ridingKey) {
      ridingKey = key
      const drawFallbackLine = () => {
        const path = [routeFrom, deliveryPos]
        if (!routePolyline) {
          routePolyline = new AMap.Polyline({
            path,
            strokeColor: '#2563eb',
            strokeWeight: 4,
            strokeStyle: 'dashed',
            strokeOpacity: 0.72,
          })
          mapInstance.add(routePolyline)
        } else {
          routePolyline.setPath(path)
        }
      }

      if (AMap.Riding) {
        try {
          if (!ridingService) {
            ridingService = new AMap.Riding({ hideMarkers: true })
          }
          ridingService.search(routeFrom, deliveryPos, (status, result) => {
            if (status === 'complete' && result?.routes?.[0]?.rides?.length) {
              const pts = []
              for (const ride of result.routes[0].rides) {
                if (Array.isArray(ride.path)) {
                  for (const pt of ride.path) {
                    pts.push([pt.lng, pt.lat])
                  }
                }
              }
              if (pts.length >= 2) {
                if (!routePolyline) {
                  routePolyline = new AMap.Polyline({
                    path: pts,
                    strokeColor: '#2563eb',
                    strokeWeight: 4,
                    strokeStyle: 'dashed',
                    strokeOpacity: 0.78,
                    lineJoin: 'round',
                  })
                  mapInstance.add(routePolyline)
                } else {
                  routePolyline.setPath(pts)
                }
                return
              }
            }
            drawFallbackLine()
          })
        } catch {
          drawFallbackLine()
        }
      } else {
        drawFallbackLine()
      }
    }
  }

  if (fitView && fitTargets.length) {
    mapInstance.setFitView(fitTargets, false, [48, 48, 48, 48], 16)
  }
}

async function initMap() {
  if (!mapContainer.value || mapInstance) return
  try {
    const AMap = await loadAMap(['AMap.Riding', 'AMap.Scale'])
    if (!mapContainer.value) return
    AMapRef = AMap
    const center = tracking.value?.riderLocation
      ? [Number(tracking.value.riderLocation.lng), Number(tracking.value.riderLocation.lat)]
      : tracking.value?.shop
        ? [Number(tracking.value.shop.lng), Number(tracking.value.shop.lat)]
        : DEFAULT_CENTER
    mapInstance = new AMap.Map(mapContainer.value, {
      zoom: 15,
      center,
      viewMode: '2D',
      resizeEnable: true,
    })
    if (AMap.Scale) {
      mapInstance.addControl(new AMap.Scale())
    }
    mapReady.value = true
    mapFallbackReason.value = ''
    if (tracking.value) {
      drawOverlays(tracking.value, true)
    }
  } catch (err) {
    mapFallbackReason.value = err?.message || '地图底图暂未加载，已切换为坐标摘要视图'
  }
}

function stopSubscription() {
  if (unsubscribe) {
    unsubscribe()
    unsubscribe = null
  }
}

function ensureSubscription() {
  stopSubscription()
  if (!isDelivering.value) return
  unsubscribe = subscribeOrderTracking(props.orderId, {
    onModeChange: (m) => { streamMode.value = m },
    onUpdate: (next) => {
      const wasActive = tracking.value?.trackingActive
      tracking.value = next
      emit('loaded', next)
      drawOverlays(next, !wasActive && !!next.riderLocation)
      if (!next.trackingActive) {
        stopSubscription()
      }
    },
  })
}

async function refresh(fitView = false) {
  if (!props.orderId) return
  errorText.value = ''
  try {
    const data = await getOrderTracking(props.orderId)
    tracking.value = data
    emit('loaded', data)
    drawOverlays(data, fitView)
    ensureSubscription()
  } catch (err) {
    errorText.value = err?.message || '暂无法获取配送位置信息'
  } finally {
    loading.value = false
  }
}

watch(
  () => props.externalTracking,
  (next) => {
    if (next && next.orderId === props.orderId) {
      tracking.value = next
      drawOverlays(next, false)
      ensureSubscription()
    }
  },
)

watch(
  () => props.orderId,
  () => {
    stopSubscription()
    ridingKey = ''
    lastRiderPos = null
    refresh(true)
  },
)

onMounted(async () => {
  await refresh(true)
  await initMap()
})

onBeforeUnmount(() => {
  stopSubscription()
  if (animFrame) cancelAnimationFrame(animFrame)
  if (mapInstance) {
    mapInstance.destroy()
    mapInstance = null
  }
})
</script>

<template>
  <section class="tracking-card" :class="{ compact }" data-testid="order-tracking-map">
    <header class="tracking-head">
      <div class="tracking-title-wrap">
        <span class="live-dot" :class="{ active: isDelivering }"></span>
        <div>
          <strong class="tracking-title">{{ statusBadgeText }}</strong>
          <div v-if="tracking" class="tracking-metrics">
            <span v-if="tracking.distanceToDestinationMeters != null" class="metric-chip num">
              距收货点 {{ formatDistance(tracking.distanceToDestinationMeters) }}
            </span>
            <span v-if="tracking.estimatedMinutes > 0" class="metric-chip accent num">
              预计 {{ tracking.estimatedMinutes }} 分钟送达
            </span>
            <span v-if="tracking.rider?.name" class="metric-chip">
              骑手 {{ tracking.rider.name }}
              <template v-if="tracking.rider.phoneMasked">（{{ tracking.rider.phoneMasked }}）</template>
            </span>
          </div>
        </div>
      </div>
      <div class="tracking-tools">
        <span class="mode-tag">{{ modeLabel }}</span>
        <button type="button" class="mini-btn" @click="refresh(true)">刷新定位</button>
      </div>
    </header>

    <p v-if="errorText" class="tracking-error">{{ errorText }}</p>

    <div class="map-stage">
      <div ref="mapContainer" class="amap-canvas" :class="{ hidden: !!mapFallbackReason }"></div>
      <div v-if="mapFallbackReason && tracking" class="fallback-box">
        <p class="fallback-note">{{ mapFallbackReason }}</p>
        <dl class="coord-grid">
          <div>
            <dt>取餐店铺</dt>
            <dd>{{ tracking.shop?.label }}（{{ tracking.shop?.lng }}, {{ tracking.shop?.lat }}）</dd>
          </div>
          <div>
            <dt>收货位置</dt>
            <dd>{{ tracking.delivery?.address || '订单收货点' }}（{{ tracking.delivery?.lng }}, {{ tracking.delivery?.lat }}）</dd>
          </div>
          <div v-if="tracking.riderLocation">
            <dt>骑手实时坐标</dt>
            <dd class="num">{{ tracking.riderLocation.lng }}, {{ tracking.riderLocation.lat }}</dd>
          </div>
        </dl>
      </div>
    </div>

    <footer v-if="tracking" class="tracking-foot">
      <div class="point-row">
        <span class="badge shop">取</span>
        <span class="point-text">{{ tracking.shop?.label }} · {{ tracking.shop?.address || '商家店铺' }}</span>
      </div>
      <div class="point-row">
        <span class="badge home">收</span>
        <span class="point-text">{{ tracking.delivery?.address || '收货地址' }}</span>
      </div>
    </footer>
  </section>
</template>

<style scoped>
.tracking-card {
  background: #ffffff;
  border: 1px solid var(--border-soft, #eceef3);
  border-radius: 16px;
  overflow: hidden;
  box-shadow: var(--shadow-card, 0 6px 20px rgba(15, 23, 42, 0.05));
}
.tracking-head {
  padding: 0.85rem 1rem;
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 0.75rem;
  flex-wrap: wrap;
  border-bottom: 1px solid #f2f3f6;
}
.tracking-title-wrap {
  display: flex;
  align-items: flex-start;
  gap: 0.55rem;
}
.live-dot {
  width: 10px;
  height: 10px;
  border-radius: 999px;
  background: #9ca3af;
  margin-top: 0.32rem;
  flex: 0 0 auto;
}
.live-dot.active {
  background: #ff5a1f;
  box-shadow: 0 0 0 4px rgba(255, 90, 31, 0.18);
}
.tracking-title {
  display: block;
  font-size: 0.94rem;
  color: var(--text-primary, #1f2937);
}
.tracking-metrics {
  display: flex;
  flex-wrap: wrap;
  gap: 0.4rem;
  margin-top: 0.35rem;
}
.metric-chip {
  font-size: 0.78rem;
  padding: 0.14rem 0.52rem;
  border-radius: 999px;
  background: #f5f6f9;
  color: #4b5563;
}
.metric-chip.accent {
  background: #fff3eb;
  color: #e34d1c;
  font-weight: 600;
}
.tracking-tools {
  display: flex;
  align-items: center;
  gap: 0.45rem;
}
.mode-tag {
  font-size: 0.74rem;
  color: #6b7280;
  background: #f7f8fa;
  padding: 0.2rem 0.5rem;
  border-radius: 6px;
}
.mini-btn {
  border: 1px solid #e5e7eb;
  background: #ffffff;
  color: #374151;
  border-radius: 999px;
  padding: 0.24rem 0.7rem;
  font-size: 0.78rem;
  cursor: pointer;
}
.mini-btn:hover {
  border-color: #ff6a00;
  color: #ff5a1f;
}
.tracking-error {
  margin: 0;
  padding: 0.55rem 1rem;
  background: #fff7ed;
  color: #c2410c;
  font-size: 0.82rem;
}
.map-stage {
  position: relative;
  background: #f8fafc;
}
.amap-canvas {
  width: 100%;
  height: 290px;
}
.tracking-card.compact .amap-canvas {
  height: 230px;
}
.amap-canvas.hidden {
  display: none;
}
.fallback-box {
  padding: 0.9rem 1rem;
  font-size: 0.84rem;
}
.fallback-note {
  margin: 0 0 0.65rem;
  color: #6b7280;
}
.coord-grid {
  margin: 0;
  display: grid;
  gap: 0.4rem;
}
.coord-grid div {
  display: flex;
  gap: 0.5rem;
  flex-wrap: wrap;
}
.coord-grid dt {
  color: #6b7280;
  min-width: 5.5rem;
}
.coord-grid dd {
  margin: 0;
  color: #111827;
}
.tracking-foot {
  padding: 0.7rem 1rem;
  border-top: 1px solid #f2f3f6;
  display: flex;
  flex-direction: column;
  gap: 0.4rem;
  background: #fcfcfd;
}
.point-row {
  display: flex;
  align-items: center;
  gap: 0.45rem;
  font-size: 0.82rem;
  color: #4b5563;
}
.badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 1.25rem;
  height: 1.25rem;
  border-radius: 6px;
  font-size: 0.72rem;
  font-weight: 700;
  color: #fff;
  flex: 0 0 auto;
}
.badge.shop { background: #ff6a00; }
.badge.home { background: #2563eb; }
.point-text {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>

<style>
.tk-pin {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 3px 8px 3px 4px;
  border-radius: 999px;
  background: #ffffff;
  border: 2px solid #ff6a00;
  box-shadow: 0 4px 12px rgba(15, 23, 42, 0.2);
  white-space: nowrap;
  font-size: 12px;
  font-weight: 600;
  color: #111827;
  position: relative;
}
.tk-pin-home {
  border-color: #2563eb;
}
.tk-pin-rider {
  border-color: #f59e0b;
  background: #fffbeb;
}
.tk-pin-ico {
  width: 20px;
  height: 20px;
  border-radius: 999px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: #ffffff;
  font-size: 11px;
  font-weight: 700;
  background: #ff6a00;
}
.tk-pin-home .tk-pin-ico {
  background: #2563eb;
}
.tk-pin-rider .tk-pin-ico {
  background: #ea580c;
}
.tk-pin-txt {
  max-width: 110px;
  overflow: hidden;
  text-overflow: ellipsis;
}
.tk-rider-pulse {
  position: absolute;
  inset: -5px;
  border-radius: 999px;
  border: 2px solid rgba(255, 106, 0, 0.5);
  animation: tkPulse 1.6s infinite;
  pointer-events: none;
}
@keyframes tkPulse {
  0% { transform: scale(0.95); opacity: 0.9; }
  100% { transform: scale(1.22); opacity: 0; }
}
</style>
