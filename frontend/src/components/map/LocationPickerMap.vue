<script setup>
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { DEFAULT_CENTER, loadAMap, requestBrowserGcj02Location } from '@/utils/amap'

const props = defineProps({
  title: { type: String, default: '地图选点定位' },
  initialLng: { type: [Number, String], default: null },
  initialLat: { type: [Number, String], default: null },
  initialAddress: { type: String, default: '' },
  loadFn: { type: Function, default: null },
  saveFn: { type: Function, required: true },
})

const emit = defineEmits(['saved'])

const expanded = ref(false)
const mapEl = ref(null)
const lng = ref(props.initialLng != null ? Number(props.initialLng) : DEFAULT_CENTER[0])
const lat = ref(props.initialLat != null ? Number(props.initialLat) : DEFAULT_CENTER[1])
const exact = ref(false)
const pickedAddress = ref(props.initialAddress || '')
const statusText = ref('')
const saving = ref(false)
const locating = ref(false)
const mapError = ref('')

let mapInstance = null
let marker = null
let geocoder = null

function updatePin(newLng, newLat, reverseGeocode = true) {
  lng.value = Number(Number(newLng).toFixed(6))
  lat.value = Number(Number(newLat).toFixed(6))
  if (marker) {
    marker.setPosition([lng.value, lat.value])
  }
  if (mapInstance) {
    mapInstance.panTo([lng.value, lat.value])
  }
  if (reverseGeocode && geocoder) {
    geocoder.getAddress([lng.value, lat.value], (status, result) => {
      if (status === 'complete' && result?.regeocode?.formattedAddress) {
        pickedAddress.value = result.regeocode.formattedAddress
      }
    })
  }
}

async function initPickerMap() {
  if (!mapEl.value || mapInstance) return
  mapError.value = ''
  try {
    const AMap = await loadAMap(['AMap.Geocoder', 'AMap.Scale'])
    if (!mapEl.value) return
    mapInstance = new AMap.Map(mapEl.value, {
      zoom: 16,
      center: [lng.value, lat.value],
      viewMode: '2D',
      resizeEnable: true,
    })
    if (AMap.Scale) mapInstance.addControl(new AMap.Scale())
    if (AMap.Geocoder) geocoder = new AMap.Geocoder({ radius: 300 })

    marker = new AMap.Marker({
      position: [lng.value, lat.value],
      draggable: true,
    })
    mapInstance.add(marker)

    mapInstance.on('click', (e) => {
      updatePin(e.lnglat.getLng(), e.lnglat.getLat(), true)
    })
    marker.on('dragend', (e) => {
      updatePin(e.lnglat.getLng(), e.lnglat.getLat(), true)
    })
  } catch (err) {
    mapError.value = err?.message || '高德地图暂不可用，可直接手动填写经纬度保存'
  }
}

async function toggleExpand() {
  expanded.value = !expanded.value
  if (expanded.value) {
    setTimeout(() => initPickerMap(), 50)
  }
}

async function locateMe() {
  locating.value = true
  statusText.value = ''
  try {
    const pos = await requestBrowserGcj02Location()
    updatePin(pos.lng, pos.lat, true)
    statusText.value = '已定位到当前位置，点击“保存定位”即可生效'
  } catch (err) {
    statusText.value = err?.message || '无法获取浏览器定位，请在地图上手动点击选点'
  } finally {
    locating.value = false
  }
}

async function saveLocation() {
  saving.value = true
  statusText.value = ''
  try {
    const payload = {
      lng: Number(lng.value),
      lat: Number(lat.value),
      address: pickedAddress.value.trim() || undefined,
    }
    const saved = await props.saveFn(payload)
    exact.value = true
    if (saved?.address) pickedAddress.value = saved.address
    statusText.value = '定位坐标已保存'
    emit('saved', saved || payload)
  } catch (err) {
    statusText.value = err?.message || '保存定位失败'
  } finally {
    saving.value = false
  }
}

watch(() => props.initialAddress, (val) => {
  if (val && !pickedAddress.value) pickedAddress.value = val
})

onMounted(async () => {
  if (props.loadFn) {
    try {
      const data = await props.loadFn()
      if (data?.lng != null && data?.lat != null) {
        lng.value = Number(data.lng)
        lat.value = Number(data.lat)
        exact.value = !!data.exact
      }
      if (data?.address) pickedAddress.value = data.address
    } catch {
      // 未配置定位时静默使用默认校园中心
    }
  }
})

onBeforeUnmount(() => {
  if (mapInstance) {
    mapInstance.destroy()
    mapInstance = null
  }
})
</script>

<template>
  <section class="picker-card" data-testid="location-picker">
    <div class="picker-head">
      <div>
        <strong>{{ title }}</strong>
        <p class="picker-sub num">
          {{ exact ? '已精确标点' : '默认校园坐标' }}：{{ Number(lng).toFixed(6) }}, {{ Number(lat).toFixed(6) }}
        </p>
      </div>
      <button type="button" class="toggle-btn" @click="toggleExpand">
        {{ expanded ? '收起地图' : '在地图上选点' }}
      </button>
    </div>

    <div v-if="expanded" class="picker-body">
      <div class="picker-toolbar">
        <button type="button" class="tool-btn" :disabled="locating" @click="locateMe">
          {{ locating ? '定位中…' : '定位到当前位置' }}
        </button>
        <span class="hint">点击地图或拖动蓝点选择准确位置</span>
      </div>

      <div ref="mapEl" class="picker-map" :class="{ hidden: !!mapError }"></div>
      <p v-if="mapError" class="picker-warn">{{ mapError }}</p>

      <div class="coord-inputs">
        <label>
          经度
          <input v-model.number="lng" type="number" step="0.000001" class="num" />
        </label>
        <label>
          纬度
          <input v-model.number="lat" type="number" step="0.000001" class="num" />
        </label>
      </div>
      <label class="addr-input">
        定位地址描述（可选，同步更新文本地址）
        <input v-model="pickedAddress" type="text" placeholder="点击地图后自动解析或手动输入" maxlength="255" />
      </label>

      <div class="picker-actions">
        <button type="button" class="save-loc-btn" :disabled="saving" @click="saveLocation">
          {{ saving ? '保存中…' : '保存地图定位' }}
        </button>
        <span v-if="statusText" class="picker-status">{{ statusText }}</span>
      </div>
    </div>
  </section>
</template>

<style scoped>
.picker-card {
  border: 1px solid #eceef3;
  border-radius: 14px;
  padding: 0.85rem 1rem;
  background: #fafafa;
}
.picker-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  flex-wrap: wrap;
}
.picker-sub {
  margin: 0.2rem 0 0;
  font-size: 0.8rem;
  color: #6b7280;
}
.toggle-btn {
  border: 1px solid #ff6a00;
  background: #fff5ee;
  color: #e34d1c;
  border-radius: 999px;
  padding: 0.34rem 0.85rem;
  font-size: 0.82rem;
  font-weight: 600;
  cursor: pointer;
}
.picker-body {
  margin-top: 0.8rem;
  display: flex;
  flex-direction: column;
  gap: 0.65rem;
}
.picker-toolbar {
  display: flex;
  align-items: center;
  gap: 0.65rem;
  flex-wrap: wrap;
}
.tool-btn {
  border: 1px solid #d1d5db;
  background: #ffffff;
  color: #1f2937;
  border-radius: 999px;
  padding: 0.3rem 0.8rem;
  font-size: 0.8rem;
  cursor: pointer;
}
.hint {
  font-size: 0.78rem;
  color: #6b7280;
}
.picker-map {
  width: 100%;
  height: 240px;
  border-radius: 10px;
  overflow: hidden;
  border: 1px solid #e5e7eb;
}
.picker-map.hidden {
  display: none;
}
.picker-warn {
  margin: 0;
  font-size: 0.8rem;
  color: #b45309;
}
.coord-inputs {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.6rem;
}
.coord-inputs label,
.addr-input {
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
  font-size: 0.78rem;
  color: #6b7280;
}
.coord-inputs input,
.addr-input input {
  border: 1px solid #dcdfe6;
  border-radius: 8px;
  padding: 0.38rem 0.55rem;
  font: inherit;
  color: #111827;
  background: #ffffff;
}
.picker-actions {
  display: flex;
  align-items: center;
  gap: 0.75rem;
  flex-wrap: wrap;
}
.save-loc-btn {
  border: 0;
  border-radius: 999px;
  padding: 0.42rem 1.1rem;
  background: var(--brand-gradient, linear-gradient(135deg, #ff7a00, #ff4d00));
  color: #ffffff;
  font-size: 0.84rem;
  font-weight: 600;
  cursor: pointer;
}
.picker-status {
  font-size: 0.8rem;
  color: #047857;
}
</style>
