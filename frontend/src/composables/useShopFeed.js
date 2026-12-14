// 首页店铺流 composable：分页加载、分类导航、筛选排序、猜你喜欢与并发请求的过期结果丢弃。
import { computed, ref } from 'vue'
import { listBusinessCategories } from '@/api/merchant'
import { listRecommendedShops, listShops } from '@/api/shop'
import { decorateCategory, filterShops, hasActiveShopFilters, sortShops } from '@/domain/storefront'
import { getShopMeta } from '@/utils/shopMeta'

// 店铺无图时的占位视觉（按列表顺序轮换，保持原有展示效果）。
const FALLBACK_EMOJI = ['🥞', '🌶️', '🧋', '🍣', '🍢', '🍞', '🍔', '🥡']
const FALLBACK_BG = ['#fff1e8', '#fff0f0', '#f4f1ff', '#eef8ff', '#fff7ed', '#fdeef7']

export function decorateShop(shop, index = 0) {
  return {
    ...shop,
    emoji: shop.emoji || FALLBACK_EMOJI[index % FALLBACK_EMOJI.length],
    bg: shop.bg || FALLBACK_BG[index % FALLBACK_BG.length],
    meta: getShopMeta(shop),
  }
}

export function useShopFeed() {
  const shops = ref([])
  const feedError = ref('')
  const currentPage = ref(1)
  const totalPages = ref(1)
  const feedLoading = ref(false)
  const recommended = ref([])
  const categories = ref([])
  const activeCategoryId = ref(null)
  const sortKey = ref('default')
  const filterOpenOnly = ref(false)
  const filterFreeDelivery = ref(false)
  const filterHighRated = ref(false)
  let latestLoadId = 0

  const displayedShops = computed(() => sortShops(
    filterShops(shops.value, {
      openOnly: filterOpenOnly.value,
      freeDelivery: filterFreeDelivery.value,
      highRated: filterHighRated.value,
    }),
    sortKey.value,
  ))

  const activeCategoryName = computed(
    () => categories.value.find((item) => item.id === activeCategoryId.value)?.name || '附近推荐好店',
  )

  const hasActiveFilters = computed(() => hasActiveShopFilters({
    activeCategoryId: activeCategoryId.value,
    openOnly: filterOpenOnly.value,
    freeDelivery: filterFreeDelivery.value,
    highRated: filterHighRated.value,
    sortKey: sortKey.value,
  }))

  async function loadRecommended() {
    try {
      const items = await listRecommendedShops(10)
      recommended.value = (items || []).map(decorateShop)
    } catch {
      recommended.value = []
    }
  }

  async function loadCategories() {
    try {
      const items = await listBusinessCategories()
      categories.value = (items || []).map(decorateCategory)
    } catch {
      categories.value = []
    }
  }

  async function load(page, append = false, categoryId = activeCategoryId.value) {
    if (feedLoading.value && append) return
    const loadId = ++latestLoadId
    feedLoading.value = true
    feedError.value = ''
    try {
      const params = { page, size: 20 }
      if (categoryId) params.businessCategoryId = categoryId
      const data = await listShops(params)
      // 只接受最后一次请求的结果，避免慢请求覆盖新分类的数据。
      if (loadId !== latestLoadId) return
      const items = (data?.items || []).map(decorateShop)
      shops.value = append ? shops.value.concat(items) : items
      currentPage.value = data?.page ?? page
      totalPages.value = data?.totalPages ?? 1
      if (!append && items.length === 0) feedError.value = '暂时没有可展示的店铺'
    } catch {
      if (loadId !== latestLoadId) return
      if (!append) {
        shops.value = []
        currentPage.value = 1
        totalPages.value = 1
        feedError.value = '店铺列表加载失败，请稍后重试'
      }
    } finally {
      if (loadId === latestLoadId) feedLoading.value = false
    }
  }

  async function selectCategory(id) {
    activeCategoryId.value = activeCategoryId.value === id ? null : id
    await load(1, false, activeCategoryId.value)
  }

  function toggleFilter(key) {
    if (key === 'openOnly') filterOpenOnly.value = !filterOpenOnly.value
    else if (key === 'freeDelivery') filterFreeDelivery.value = !filterFreeDelivery.value
    else if (key === 'highRated') filterHighRated.value = !filterHighRated.value
  }

  async function resetAllFilters() {
    sortKey.value = 'default'
    filterOpenOnly.value = false
    filterFreeDelivery.value = false
    filterHighRated.value = false
    if (activeCategoryId.value !== null) {
      activeCategoryId.value = null
      await load(1, false, null)
    }
  }

  return {
    shops,
    displayedShops,
    feedError,
    currentPage,
    totalPages,
    feedLoading,
    recommended,
    categories,
    activeCategoryId,
    activeCategoryName,
    sortKey,
    filterOpenOnly,
    filterFreeDelivery,
    filterHighRated,
    hasActiveFilters,
    load,
    loadRecommended,
    loadCategories,
    selectCategory,
    toggleFilter,
    resetAllFilters,
  }
}
