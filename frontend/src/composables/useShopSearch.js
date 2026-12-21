// 门店搜索 composable：关键词查询、URL query 同步、失败时回退本地按店名过滤。
import { onMounted, ref } from 'vue'
import { listShops, searchShops } from '@/api/shop'
import { getShopMeta } from '@/utils/shopMeta'

export function useShopSearch({ route, router, onFound }) {
  const keyword = ref('')
  const results = ref([])
  const searched = ref(false)
  const searching = ref(false)
  const message = ref('')
  const localOnly = ref(false)
  let latestSearchId = 0

  function withMeta(items) {
    return (items || []).map((shop) => ({ ...shop, meta: getShopMeta(shop) }))
  }

  async function search(text) {
    const searchId = ++latestSearchId
    const q = (text ?? keyword.value).trim()
    keyword.value = q
    if (!q) {
      results.value = []
      searched.value = false
      searching.value = false
      localOnly.value = false
      message.value = '请输入店铺或美食名称'
      return
    }
    message.value = ''
    if (onFound) onFound(q)
    if (String(router.currentRoute.value.query.q || '') !== q) {
      router.replace({ path: '/search', query: { q } })
    }
    searching.value = true
    localOnly.value = false
    try {
      const data = await searchShops(q)
      if (searchId !== latestSearchId) return
      results.value = withMeta(data?.items)
    } catch {
      if (searchId !== latestSearchId) return
      localOnly.value = true
      try {
        const data = await listShops({ page: 1, size: 100 })
        if (searchId !== latestSearchId) return
        const items = data?.items ?? []
        results.value = withMeta(
          items.filter((shop) => String(shop.shopName || '').toLowerCase().includes(q.toLowerCase())),
        )
      } catch (error) {
        if (searchId !== latestSearchId) return
        results.value = []
        message.value = '搜索失败：' + (error?.message || '请稍后重试')
      }
    } finally {
      if (searchId === latestSearchId) {
        searched.value = true
        searching.value = false
      }
    }
  }

  function pickHot(word) {
    return search(word)
  }

  onMounted(() => {
    keyword.value = String(route?.currentRoute?.value?.query?.q || router.currentRoute.value.query.q || '')
    if (keyword.value) search(keyword.value)
  })

  return { keyword, results, searched, searching, message, localOnly, search, pickHot }
}
