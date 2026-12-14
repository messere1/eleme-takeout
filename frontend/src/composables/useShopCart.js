// 店铺页购物车 composable：本店条目过滤、合计、数量映射与加购。
import { computed, ref } from 'vue'
import { addToCart, getCart } from '@/api/cart'

export function useShopCart(shopId, isCustomer) {
  const cartItems = ref([])
  const pendingAddId = ref(null)

  const shopCartItems = computed(() =>
    cartItems.value.filter((item) => item.shopId === shopId),
  )

  // 合计口径与后端 CartService.get 一致：只累计可购买的行。
  const shopCartTotal = computed(() =>
    shopCartItems.value
      .filter((item) => item.available)
      .reduce((sum, item) => sum + (Number(item.subtotal) || 0), 0),
  )

  const cartQtyByProduct = computed(() => {
    const map = new Map()
    for (const item of shopCartItems.value) {
      map.set(item.productId, (map.get(item.productId) || 0) + (item.quantity || 0))
    }
    return map
  })

  const cartCount = computed(() =>
    shopCartItems.value.reduce((sum, item) => sum + (item.quantity || 0), 0),
  )

  async function loadCart() {
    if (!isCustomer) return
    try {
      const data = await getCart()
      cartItems.value = data?.items ?? []
    } catch {
      /* 未登录或接口不可用 */
    }
  }

  async function addProduct(product) {
    pendingAddId.value = product.id
    try {
      await addToCart({ productId: product.id, quantity: 1 })
      loadCart()
    } finally {
      pendingAddId.value = null
    }
  }

  return {
    cartItems,
    shopCartItems,
    shopCartTotal,
    cartQtyByProduct,
    cartCount,
    pendingAddId,
    loadCart,
    addProduct,
  }
}
