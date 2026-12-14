// 门店首页顶栏的配送地址选择（localStorage 持久化）。
import { onMounted, ref } from 'vue'

export const LOCATIONS = [
  '天津大学北洋园校区 · 诚园6斋',
  '天津大学北洋园校区 · 郑东图书馆',
  '天津大学北洋园校区 · 55教学楼',
  '天津大学卫津路校区 · 第26教学楼',
  '海河教育园 · 雅观路商业街',
]

const STORAGE_LOC_KEY = 'takeout_active_location'

export function useLocation() {
  const currentLocation = ref(LOCATIONS[0])
  const locationPickerOpen = ref(false)

  function loadLocation() {
    try {
      const saved = localStorage.getItem(STORAGE_LOC_KEY)
      if (saved) currentLocation.value = saved
    } catch {
      /* 忽略存储受限场景 */
    }
  }

  function chooseLocation(address) {
    currentLocation.value = address
    locationPickerOpen.value = false
    try {
      localStorage.setItem(STORAGE_LOC_KEY, address)
    } catch {
      /* 忽略 */
    }
  }

  function togglePicker() {
    locationPickerOpen.value = !locationPickerOpen.value
  }

  function closePicker() {
    locationPickerOpen.value = false
  }

  onMounted(loadLocation)

  return {
    locations: LOCATIONS,
    currentLocation,
    locationPickerOpen,
    chooseLocation,
    togglePicker,
    closePicker,
  }
}
