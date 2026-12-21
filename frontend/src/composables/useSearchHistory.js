// 搜索历史（localStorage 持久化，最多 8 条）。
import { onMounted, ref } from 'vue'

const HISTORY_KEY = 'takeout_search_history'
const MAX_HISTORY = 8

export function useSearchHistory() {
  const history = ref([])

  function loadHistory() {
    try {
      const raw = localStorage.getItem(HISTORY_KEY)
      const parsed = raw ? JSON.parse(raw) : []
      history.value = Array.isArray(parsed) ? parsed.slice(0, MAX_HISTORY) : []
    } catch {
      history.value = []
    }
  }

  function saveHistory(word) {
    const next = [word, ...history.value.filter((w) => w !== word)].slice(0, MAX_HISTORY)
    history.value = next
    try {
      localStorage.setItem(HISTORY_KEY, JSON.stringify(next))
    } catch {
      /* 忽略 */
    }
  }

  function clearHistory() {
    history.value = []
    try {
      localStorage.removeItem(HISTORY_KEY)
    } catch {
      /* 忽略 */
    }
  }

  onMounted(loadHistory)

  return { history, loadHistory, saveHistory, clearHistory }
}
