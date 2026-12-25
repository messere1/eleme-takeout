<script setup>
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { listMapShops } from '@/api/v2/map'
import { DEFAULT_CENTER, formatDistance, loadAMap, requestBrowserGcj02Location } from '@/utils/amap'
import { getShopMeta } from '@/utils/shopMeta'

const router = useRouter()
const mapEl = ref(null)
const shops = ref([])
const selected = ref(null)
const center = ref([...DEFAULT_CENTER])
const loading = ref(true)
const locating = ref(false)
const mapError = ref('')
const locateTip = ref('当前参考位置：天津大学卫津路校区 · 点击地图上任意店铺标点即可进店点餐')

let mapInstance = null
let AMapRef = null
let markers = []
let markerByShopId = new Map()
let userMarker = null
let infoWindow = null

function escapeHtml(text) {
  return String(text || '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
}

function resolvePhotoUrl(imageUrl) {
  if (!imageUrl) return ''
  if (/^https?:\/\//i.test(imageUrl)) return imageUrl
  const base = import.meta.env.BASE_URL || '/'
  if (imageUrl.startsWith(base)) return imageUrl
  return `${base.replace(/\/$/, '')}${imageUrl.startsWith('/') ? '' : '/'}${imageUrl}`
}

function visitShop(shop) {
  if (!shop?.id) return
  router.push(`/shops/${shop.id}`)
}

function buildInfoWindowDom(shop) {
  const meta = getShopMeta(shop)
  const imgSrc = resolvePhotoUrl(shop.imageUrl)
  const wrap = document.createElement('div')
  wrap.className = 'tk-iw-card'
  wrap.innerHTML = `
    <div class="tk-iw-top">
      ${imgSrc ? `<img class="tk-iw-img" src="${escapeHtml(imgSrc)}" alt="${escapeHtml(shop.shopName)}" />` : '<div class="tk-iw-img tk-iw-ph">店</div>'}
      <div class="tk-iw-body">
        <strong class="tk-iw-title">${escapeHtml(shop.shopName)}</strong>
        <div class="tk-iw-meta">
          <span class="tk-iw-star">★ ${meta.rating.toFixed(1)}</span>
          <span>距您 ${escapeHtml(formatDistance(shop.distanceMeters))}</span>
          <span>约 ${shop.estimatedMinutes} 分钟</span>
        </div>
        <div class="tk-iw-addr">${escapeHtml(shop.shopAddress || '校园合作门店')}</div>
      </div>
    </div>
    <div class="tk-iw-foot">
      <span class="tk-iw-promo">${escapeHtml(meta.promos?.[0] || '现点现做')}</span>
      <button type="button" class="tk-iw-go" data-testid="map-info-enter-${shop.id}">进入店铺点餐 →</button>
    </div>
  `
  wrap.addEventListener('click', () => visitShop(shop))
  return wrap
}

function openShopPopup(shop) {
  selected.value = shop
  if (!mapInstance || !AMapRef || !shop) return
  const pos = [Number(shop.lng), Number(shop.lat)]
  mapInstance.panTo(pos)
  if (!infoWindow) {
    infoWindow = new AMapRef.InfoWindow({
      isCustom: false,
      offset: new AMapRef.Pixel(0, -34),
      closeWhenClickMap: true,
    })
  }
  infoWindow.setContent(buildInfoWindowDom(shop))
  infoWindow.open(mapInstance, pos)
}

function clearMarkers() {
  if (infoWindow) {
    try { infoWindow.close() } catch { /* ignore */ }
  }
  if (mapInstance && markers.length) {
    mapInstance.remove(markers)
  }
  markers = []
  markerByShopId = new Map()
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
      content: `<div class="tk-pin tk-pin-shop tk-clickable" title="点击查看并进入 ${escapeHtml(shop.shopName)}"><span class="tk-pin-ico">店</span><span class="tk-pin-txt">${escapeHtml(shop.shopName)}</span><span class="tk-pin-go">›</span></div>`,
      offset: new AMap.Pixel(-16, -34),
      zIndex: 115,
      clickable: true,
      cursor: 'pointer',
    })
    m.on('click', () => {
      // 首次点击弹出门店卡片（带一键进店按钮），再次点击已选中标点直接进店点餐
      if (selected.value?.id === shop.id && infoWindow?.getIsOpen?.()) {
        visitShop(shop)
        return
      }
      openShopPopup(shop)
    })
    markers.push(m)
    markerByShopId.set(shop.id, m)
  }
  if (markers.length) {
    mapInstance.add(markers)
    // 优先聚焦当前定位周边 3km 内的门店（若无则取最近的 8 家），避免跨校区门店导致地图过度缩放到全市视角
    const nearbyIds = new Set(
      shops.value
        .filter((s) => Number(s.distanceMeters) <= 3000)
        .slice(0, 12)
        .map((s) => s.id),
    )
    if (!nearbyIds.size) {
      for (const s of shops.value.slice(0, 8)) nearbyIds.add(s.id)
    }
    const focusMarkers = [userMarker]
    for (const id of nearbyIds) {
      const m = markerByShopId.get(id)
      if (m) focusMarkers.push(m)
    }
    mapInstance.setFitView(focusMarkers, false, [52, 52, 52, 52], 16)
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
    selected.value = null
    locateTip.value = `已获取实时定位（${pos.lng.toFixed(4)}, ${pos.lat.toFixed(4)}）· 点击门店标点即可进店`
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

    <div
      v-if="selected"
      class="selected-card"
      role="button"
      tabindex="0"
      data-testid="map-selected-card"
      @click="visitShop(selected)"
      @keyup.enter="visitShop(selected)"
    >
      <div class="selected-left">
        <img
          v-if="selected.imageUrl"
          :src="resolvePhotoUrl(selected.imageUrl)"
          class="selected-thumb"
          :alt="selected.shopName"
        />
        <div class="selected-info">
          <strong>{{ selected.shopName }}</strong>
          <span class="selected-meta num">
            距您 {{ formatDistance(selected.distanceMeters) }} · 预计 {{ selected.estimatedMinutes }} 分钟送达
          </span>
          <span v-if="selected.shopAddress" class="selected-addr">{{ selected.shopAddress }}</span>
        </div>
      </div>
      <button type="button" class="visit-btn" @click.stop="visitShop(selected)">进店点餐 →</button>
    </div>

    <div v-if="shops.length" class="shop-strip">
      <button
        v-for="s in shops"
        :key="s.id"
        type="button"
        class="shop-chip"
        :class="{ active: selected?.id === s.id }"
        @click="openShopPopup(s)"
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
  flex: 0 0 auto;
  flex-shrink: 0;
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
  height: 360px;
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
  cursor: pointer;
  transition: background 0.15s ease;
}
.selected-card:hover {
  background: #fff3ea;
}
.selected-left {
  display: flex;
  align-items: center;
  gap: 0.75rem;
  min-width: 0;
}
.selected-thumb {
  width: 3.3rem;
  height: 3.3rem;
  border-radius: 10px;
  object-fit: cover;
  flex-shrink: 0;
}
.selected-info {
  display: flex;
  flex-direction: column;
  gap: 0.16rem;
  min-width: 0;
}
.selected-info strong {
  font-size: 0.96rem;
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
  padding: 0.48rem 1.15rem;
  background: var(--brand-gradient, linear-gradient(135deg, #ff7a00, #ff4d00));
  color: #ffffff;
  font-size: 0.84rem;
  font-weight: 700;
  cursor: pointer;
  box-shadow: 0 4px 12px rgba(255, 85, 0, 0.24);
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

<style>
.tk-pin.tk-clickable {
  cursor: pointer;
  transition: transform 0.15s ease, box-shadow 0.15s ease;
}
.tk-pin.tk-clickable:hover {
  transform: scale(1.06);
  box-shadow: 0 6px 16px rgba(255, 85, 0, 0.28);
}
.tk-pin-go {
  color: #ff5500;
  font-weight: 800;
  margin-left: 1px;
}
.tk-iw-card {
  min-width: 245px;
  max-width: 290px;
  padding: 4px 2px 2px;
  cursor: pointer;
  font-family: var(--font-sans, sans-serif);
}
.tk-iw-top {
  display: flex;
  align-items: center;
  gap: 10px;
}
.tk-iw-img {
  width: 54px;
  height: 54px;
  border-radius: 10px;
  object-fit: cover;
  flex-shrink: 0;
  background: #fff3eb;
}
.tk-iw-ph {
  display: grid;
  place-items: center;
  color: #ff5500;
  font-weight: 700;
}
.tk-iw-body {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 3px;
}
.tk-iw-title {
  font-size: 14px;
  font-weight: 700;
  color: #171a21;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.tk-iw-meta {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: #525b6a;
}
.tk-iw-star {
  color: #ff5500;
  font-weight: 700;
}
.tk-iw-addr {
  font-size: 11px;
  color: #8892a2;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.tk-iw-foot {
  margin-top: 8px;
  padding-top: 7px;
  border-top: 1px dashed #eceff3;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.tk-iw-promo {
  font-size: 11px;
  font-weight: 600;
  color: #e63e00;
  background: #fff3ed;
  border: 1px solid #ffd0b8;
  border-radius: 5px;
  padding: 2px 6px;
}
.tk-iw-go {
  border: 0;
  border-radius: 999px;
  padding: 5px 12px;
  background: linear-gradient(135deg, #ff7417 0%, #ff4b00 100%);
  color: #ffffff;
  font-size: 12px;
  font-weight: 700;
  cursor: pointer;
}
</style>
