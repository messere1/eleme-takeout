// 高德地图 JS API 2.0 轻量按需加载器与 WGS-84 -> GCJ-02 坐标转换工具。
export const AMAP_KEY = import.meta.env.VITE_AMAP_KEY || '0808152f8bb897594b4e48cbbbb25115'
const DEV_SECURITY_CODE = import.meta.env.VITE_AMAP_SECURITY_CODE || ''

// 默认中心：天津大学卫津路校区（GCJ-02）
export const DEFAULT_CENTER = [117.1715, 39.1095]

let loadPromise = null

function configureSecurity() {
  if (typeof window === 'undefined') return
  const serviceHost = import.meta.env.VITE_AMAP_SERVICE_HOST
  if (serviceHost) {
    window._AMapSecurityConfig = { serviceHost }
    return
  }
  const host = window.location?.hostname || ''
  if (host && host !== 'localhost' && host !== '127.0.0.1') {
    window._AMapSecurityConfig = {
      serviceHost: `${window.location.origin}/_AMapService`,
    }
    return
  }
  window._AMapSecurityConfig = {
    securityJsCode: DEV_SECURITY_CODE,
  }
}

export function loadAMap(plugins = ['AMap.Riding', 'AMap.Geocoder', 'AMap.Scale']) {
  if (
    typeof window === 'undefined'
    || typeof document === 'undefined'
    || (typeof navigator !== 'undefined' && /jsdom/i.test(navigator.userAgent || ''))
  ) {
    return Promise.reject(new Error('当前环境不支持浏览器地图渲染'))
  }
  if (window.AMap) {
    return Promise.resolve(window.AMap)
  }
  if (!loadPromise) {
    configureSecurity()
    loadPromise = new Promise((resolve, reject) => {
      const cbName = '__takeoutAMapReady'
      const timer = setTimeout(() => {
        loadPromise = null
        reject(new Error('高德地图加载超时，请检查网络连接'))
      }, 12000)

      window[cbName] = () => {
        clearTimeout(timer)
        delete window[cbName]
        resolve(window.AMap)
      }

      const script = document.createElement('script')
      script.type = 'text/javascript'
      script.async = true
      const pluginParam = plugins.length ? `&plugin=${encodeURIComponent(plugins.join(','))}` : ''
      script.src = `https://webapi.amap.com/maps?v=2.0&key=${encodeURIComponent(AMAP_KEY)}${pluginParam}&callback=${cbName}`
      script.onerror = () => {
        clearTimeout(timer)
        delete window[cbName]
        loadPromise = null
        reject(new Error('高德地图脚本加载失败'))
      }
      document.head.appendChild(script)
    })
  }
  return loadPromise
}

// 浏览器定位返回的 WGS-84 坐标转国内地图使用的 GCJ-02 坐标系
function outOfChina(lng, lat) {
  return lng < 72.004 || lng > 137.8347 || lat < 0.8293 || lat > 55.8271
}

function transformLat(x, y) {
  let ret = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * Math.sqrt(Math.abs(x))
  ret += ((20.0 * Math.sin(6.0 * x * Math.PI) + 20.0 * Math.sin(2.0 * x * Math.PI)) * 2.0) / 3.0
  ret += ((20.0 * Math.sin(y * Math.PI) + 40.0 * Math.sin((y / 3.0) * Math.PI)) * 2.0) / 3.0
  ret += ((160.0 * Math.sin((y / 12.0) * Math.PI) + 320 * Math.sin((y * Math.PI) / 30.0)) * 2.0) / 3.0
  return ret
}

function transformLng(x, y) {
  let ret = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * Math.sqrt(Math.abs(x))
  ret += ((20.0 * Math.sin(6.0 * x * Math.PI) + 20.0 * Math.sin(2.0 * x * Math.PI)) * 2.0) / 3.0
  ret += ((20.0 * Math.sin(x * Math.PI) + 40.0 * Math.sin((x / 3.0) * Math.PI)) * 2.0) / 3.0
  ret += ((150.0 * Math.sin((x / 12.0) * Math.PI) + 300.0 * Math.sin((x / 30.0) * Math.PI)) * 2.0) / 3.0
  return ret
}

export function wgs84ToGcj02(lng, lat) {
  const numLng = Number(lng)
  const numLat = Number(lat)
  if (!Number.isFinite(numLng) || !Number.isFinite(numLat) || outOfChina(numLng, numLat)) {
    return [Number(numLng.toFixed(6)), Number(numLat.toFixed(6))]
  }
  const a = 6378245.0
  const ee = 0.00669342162296594323
  let dLat = transformLat(numLng - 105.0, numLat - 35.0)
  let dLng = transformLng(numLng - 105.0, numLat - 35.0)
  const radLat = (numLat / 180.0) * Math.PI
  let magic = Math.sin(radLat)
  magic = 1 - ee * magic * magic
  const sqrtMagic = Math.sqrt(magic)
  dLat = (dLat * 180.0) / (((a * (1 - ee)) / (magic * sqrtMagic)) * Math.PI)
  dLng = (dLng * 180.0) / ((a / sqrtMagic) * Math.cos(radLat) * Math.PI)
  return [Number((numLng + dLng).toFixed(6)), Number((numLat + dLat).toFixed(6))]
}

export function formatDistance(meters) {
  if (meters == null || !Number.isFinite(Number(meters))) return '--'
  const m = Math.max(0, Math.round(Number(meters)))
  if (m < 1000) return `${m}m`
  return `${(m / 1000).toFixed(2)}km`
}

export function requestBrowserGcj02Location() {
  return new Promise((resolve, reject) => {
    if (typeof navigator === 'undefined' || !navigator.geolocation) {
      reject(new Error('当前浏览器不支持定位'))
      return
    }
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        const [lng, lat] = wgs84ToGcj02(pos.coords.longitude, pos.coords.latitude)
        resolve({
          lng,
          lat,
          accuracy: pos.coords.accuracy ?? null,
          speed: pos.coords.speed ?? 0,
          heading: pos.coords.heading ?? 0,
        })
      },
      (err) => reject(new Error(err?.message || '定位授权被拒绝或超时')),
      { enableHighAccuracy: true, timeout: 8000, maximumAge: 5000 },
    )
  })
}
