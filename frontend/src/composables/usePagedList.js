// 分页列表 composable：统一 items/page/totalPages/loading/error 的加载流程。
// fetcher 接收 { page, size, filter } 并返回统一分页结构；错误文案由调用方注入。
import { ref } from 'vue'

export function usePagedList(fetcher, { pageSize = 10, errorText, getFilter, keepItemsOnError = false } = {}) {
  const items = ref([])
  const page = ref(1)
  const totalPages = ref(1)
  const total = ref(0)
  const loading = ref(false)
  const error = ref('')

  async function load(nextPage = page.value) {
    loading.value = true
    error.value = ''
    try {
      const data = await fetcher({
        page: nextPage,
        size: pageSize,
        filter: getFilter ? getFilter() : undefined,
      })
      items.value = data?.items || []
      page.value = data?.page || nextPage
      totalPages.value = Math.max(1, data?.totalPages || 1)
      total.value = data?.total ?? items.value.length
    } catch (e) {
      if (!keepItemsOnError) items.value = []
      error.value = errorText ? errorText(e) : (e?.message || '加载失败，请稍后重试')
    } finally {
      loading.value = false
    }
  }

  function reset() {
    page.value = 1
  }

  return { items, page, totalPages, total, loading, error, load, reset }
}
