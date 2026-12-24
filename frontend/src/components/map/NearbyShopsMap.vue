<script setup>
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { listMapShops } from '@/api/v2/map'
import { DEFAULT_CENTER, formatDistance, loadAMap, requestBrowserGcj02Location } from '@/utils/amap'

const router = useRouter()
const mapEl = ref(null)
const shops = ref([])
const selected = ref(null)
const center = ref([...DEFAULT_CENTER])
const loading = ref(true)
const locating = ref(false)
const mapError = ref('')
const locateTip = ref('当前参考位置：天津大学卫津路校区')

let mapInstance = null
let AMapRef = null
let markers = []
let userMarker = null

function escapeHtml(text) {
  return String(text || '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
}

function clearMarkers() {
  if (mapInstance && markers.length) {
    mapInstance.remove(markers)
  }
  markers = []
}

function renderMarkers() {
  if (!mapInstance || !AMapRef) return
  const AMap = AMapRef
  clearMarkers()

  if (userMarker) {
    userMarker.setPosition(center.value)
  } else {
    userMarker = new AMap.Marker({
      position: center.value,
      content: '<div class="tk-pin tk-pin-home"><span class="tk-pin-ico">我</span><span class="tk-pin-txt">当前位置</span></div>',
      offset: new AMap.Pixel(-16, -30),
      zIndex: 130,
    })
    mapInstance.add(userMarker)
  }

  for (const shop of shops.value) {
    const m = new AMap.Marker({
      position: [Number(shop.lng), Number(shop.lat)],
      content: `<div class="tk-pin tk-pin-shop"><span class="tk-pin-ico">店</span><span class="tk-pin-txt">${escapeHtml(shop.shopName)}</span></div>`,
      offset: new AMap.Pixel(-16, -34),
      zIndex: 115,
    })
    m.on('click', () => {
      selected.value = shop
    })
    markers.push(m)
  }
  if (markers.length) {
    mapInstance.add(markers)
    mapInstance.setFitView([userMarker, ...markers], false, [45, 45, 45, 45], 16)
  }
}

async function fetchShops() {
  loading.value = true
  try {
    const items = await listMapShops({ lng: center.value[0], lat: center.value[1] })
    shops.value = items || []
    if (shops.value.length && !selected.value) {
      selected.value = shops.value[0]
    }
    renderMarkers()
  } catch {
    shops.value = []
  } finally {
    loading.value = false
  }
}

async function locateMe() {
  locating.value = true
  try {
    const pos = await requestBrowserGcj02Location()
    center.value = [pos.lng, pos.lat]
    locateTip.value = `已获取实时定位（${pos.lng.toFixed(4)}, ${pos.lat.toFixed(4)}）`
    await fetchShops()
  } catch (err) {
    locateTip.value = err?.message || '定位未授权，继续展示天津大学周边店铺'
  } finally {
    locating.value = false
  }
}

async function initMap() {
  if (!mapEl.value) return
  try {
    const AMap = await loadAMap(['AMap.Scale'])
    if (!mapEl.value) return
    AMapRef = AMap
    mapInstance = new AMap.Map(mapEl.value, {
      zoom: 15,
      center: center.value,
      viewMode: '2D',
      resizeEnable: true,
    })
    if (AMap.Scale) mapInstance.addControl(new AMap.Scale())
    renderMarkers()
  } catch (err) {
    mapError.value = err?.message || '高德地图暂未加载，下方已按距离列出附近门店'
  }
}

function visitShop(shop) {
  router.push(`/shops/${shop.id}`)
}

onMounted(async () => {
  await fetchShops()
  await initMap()
})

onBeforeUnmount(() => {
  if (mapInstance) {
    mapInstance.destroy()
    mapInstance = null
  }
})
</script>

<template>
  <section class="nearby-map-panel" data-testid="nearby-shops-map">
    <div class="map-bar">
      <span class="loc-tip">{{ locateTip }}</span>
      <button type="button" class="loc-btn" :disabled="locating" @click="locateMe">
        {{ locating ? '定位中…' : '重新定位' }}
      </button>
    </div>

    <div ref="mapEl" class="nearby-canvas" :class="{ hidden: !!mapError }"></div>
    <p v-if="mapError" class="map-note">{{ mapError }}</p>

    <div v-if="selected" class="selected-card">
      <div class="selected-info">
        <strong>{{ selected.shopName }}</strong>
        <span class="selected-meta num">
          距您 {{ formatDistance(selected.distanceMeters) }} · 预计 {{ selected.estimatedMinutes }} 分钟送达
        </span>
        <span v-if="selected.shopAddress" class="selected-addr">{{ selected.shopAddress }}</span>
      </div>
      <button type="button" class="visit-btn" @click="visitShop(selected)">进店点餐 →</button>
    </div>

    <div v-if="shops.length" class="shop-strip">
      <button
        v-for="s in shops.slice(0, 12)"
        :key="s.id"
        type="button"
        class="shop-chip"
        :class="{ active: selected?.id === s.id }"
        @click="selected = s"
      >
        <span class="chip-name">{{ s.shopName }}</span>
        <span class="chip-dist num">{{ formatDistance(s.distanceMeters) }}</span>
      </button>
    </div>
    <p v-else-if="!loading" class="map-note">附近暂无营业中的店铺</p>
  </section>
</template>

<style scoped>
.nearby-map-panel {
  background: #ffffff;
  border: 1px solid var(--border-soft, #eceef3);
  border-radius: 16px;
  overflow: hidden;
  box-shadow: var(--shadow-card, 0 6px 20px rgba(15, 23, 42, 0.05));
  margin-bottom: 0.75rem;
}
.map-bar {
  padding: 0.65rem 0.9rem;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.6rem;
  flex-wrap: wrap;
  border-bottom: 1px solid #f2f3f6;
}
.loc-tip {
  font-size: 0.82rem;
  color: #4b5563;
}
.loc-btn {
  border: 1px solid #ff6a00;
  background: #fff5ee;
  color: #e34d1c;
  border-radius: 999px;
  padding: 0.25rem 0.78rem;
  font-size: 0.8rem;
  font-weight: 600;
  cursor: pointer;
}
.nearby-canvas {
  width: 100%;
  height: 300px;
}
.nearby-canvas.hidden {
  display: none;
}
.map-note {
  margin: 0;
  padding: 0.7rem 0.9rem;
  font-size: 0.82rem;
  color: #6b7280;
}
.selected-card {
  padding: 0.8rem 0.95rem;
  border-top: 1px solid #f2f3f6;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  flex-wrap: wrap;
  background: #fffaf6;
}
.selected-info {
  display: flex;
  flex-direction: column;
  gap: 0.18rem;
}
.selected-info strong {
  font-size: 0.95rem;
  color: #111827;
}
.selected-meta {
  font-size: 0.8rem;
  color: #e34d1c;
  font-weight: 600;
}
.selected-addr {
  font-size: 0.78rem;
  color: #6b7280;
}
.visit-btn {
  border: 0;
  border-radius: 999px;
  padding: 0.45rem 1.05rem;
  background: var(--brand-gradient, linear-gradient(135deg, #ff7a00, #ff4d00));
  color: #ffffff;
  font-size: 0.82rem;
  font-weight: 600;
  cursor: pointer;
}
.shop-strip {
  display: flex;
  gap: 0.45rem;
  padding: 0.65rem 0.9rem;
  overflow-x: auto;
  border-top: 1px solid #f2f3f6;
}
.shop-chip {
  flex: 0 0 auto;
  display: inline-flex;
  align-items: center;
  gap: 0.38rem;
  border: 1px solid #e5e7eb;
  background: #f9fafb;
  color: #374151;
  border-radius: 999px;
  padding: 0.28rem 0.7rem;
  font-size: 0.78rem;
  cursor: pointer;
}
.shop-chip.active {
  border-color: #ff6a00;
  background: #fff3eb;
  color: #e34d1c;
  font-weight: 600;
}
.chip-dist {
  color: #6b7280;
  font-size: 0.74rem;
}
</style>
