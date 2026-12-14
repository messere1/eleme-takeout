// 店铺点单页菜单目录 composable：店铺/分类/菜品分页加载与触底加载更多。
import { computed, ref } from 'vue'
import { getShop, listCategories, listProducts } from '@/api/shop'

export function useShopCatalog(shopId) {
  const shop = ref(null)
  const categories = ref([])
  const products = ref([])
  const activeCategoryId = ref(null)
  const productPage = ref(1)
  const productTotalPages = ref(1)
  const prodLoading = ref(false)

  const activeCategoryName = computed(
    () => categories.value.find((c) => c.id === activeCategoryId.value)?.name || '全部菜品',
  )

  async function selectCategory(categoryId, page = 1, append = false) {
    if (prodLoading.value) return
    prodLoading.value = true
    activeCategoryId.value = categoryId
    try {
      const data = await listProducts(categoryId, { page, size: 20 })
      const items = data?.items ?? []
      products.value = append ? products.value.concat(items) : items
      productPage.value = data?.page ?? page
      productTotalPages.value = data?.totalPages ?? 1
    } finally {
      prodLoading.value = false
    }
  }

  function onProductsScroll(event) {
    const el = event.target
    const nearBottom = el.scrollHeight - el.scrollTop - el.clientHeight < 60
    if (nearBottom && productPage.value < productTotalPages.value) {
      selectCategory(activeCategoryId.value, productPage.value + 1, true)
    }
  }

  async function load() {
    shop.value = await getShop(shopId)
    categories.value = await listCategories(shopId)
    if (categories.value.length) {
      await selectCategory(categories.value[0].id)
    }
  }

  return {
    shop,
    categories,
    products,
    activeCategoryId,
    activeCategoryName,
    productPage,
    productTotalPages,
    prodLoading,
    load,
    selectCategory,
    onProductsScroll,
  }
}
