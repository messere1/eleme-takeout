<script setup>
import { computed, onMounted, ref } from 'vue'
import { getShopReviews } from '@/api/v2/reviews'
import { useRoute, useRouter } from 'vue-router'
import { saveDeliveryInfo } from '@/api/cart'
import { createOrder } from '@/api/order'
import { session } from '@/utils/session'
import { errorMessage, isAuthError } from '@/utils/errors'
import { getShopMeta } from '@/utils/shopMeta'
import { useDeliveryForm } from '@/composables/useDeliveryForm'
import { useShopCart } from '@/composables/useShopCart'
import { useShopCatalog } from '@/composables/useShopCatalog'
import ShopCartBar from '@/components/shop/ShopCartBar.vue'
import ShopInfoPanel from '@/components/shop/ShopInfoPanel.vue'
import ShopMenuPanel from '@/components/shop/ShopMenuPanel.vue'
import ShopOrderSheet from '@/components/shop/ShopOrderSheet.vue'
import ShopProfileHero from '@/components/shop/ShopProfileHero.vue'
import ShopReviewPreview from '@/components/shop/ShopReviewPreview.vue'
import ShopStoreTabs from '@/components/shop/ShopStoreTabs.vue'

const route = useRoute()
const router = useRouter()
const shopId = Number(route.params.id)

const activeTab = ref('menu') // menu | info
const reviewSummary = ref(null)
const reviewPreview = ref([])
const message = ref('')
const loadError = ref('')
const sheetOpen = ref(false)
const ordering = ref(false)

const isCustomer = session.load()?.role === 'CUSTOMER'

const {
  shop,
  categories,
  products,
  activeCategoryId,
  activeCategoryName,
  prodLoading,
  load,
  selectCategory,
  onProductsScroll,
} = useShopCatalog(shopId)

const shopMeta = computed(() => getShopMeta(shop.value || { id: shopId }))

const {
  shopCartItems,
  shopCartTotal,
  cartQtyByProduct,
  cartCount,
  pendingAddId,
  loadCart,
  addProduct,
} = useShopCart(shopId, isCustomer)

// 收货表单：资料回填 + 统一校验 + 下单载荷复用 Cart 的同一套领域规则。
const {
  recipient,
  contact,
  address: deliveryAddress,
  seedFromProfile,
  validate: validateDeliveryForm,
  payload: buildDelivery,
} = useDeliveryForm()

async function loadReviews() {
  try {
    const data = await getShopReviews(shopId, { page: 1, size: 3 })
    reviewSummary.value = data?.summary || null
    reviewPreview.value = data?.items || []
  } catch {
    /* 评价是扩展能力，接口不可用时不影响点单主流程 */
  }
}

function goBack() {
  if (window.history.state?.back) {
    router.back()
    return
  }
  const { from, q } = route.query
  if (from === 'search') router.push({ path: '/search', query: q ? { q: String(q) } : {} })
  else router.push('/')
}

async function openSheet() {
  sheetOpen.value = true
  await seedFromProfile()
  await loadCart()
}

// 按钮不可提交时要说清是哪一项不满足：登录/购物车/商品可售/收货信息。
const checkoutBlockedReason = computed(() => {
  if (!isCustomer) return '请先登录顾客账号再下单'
  if (!shopCartItems.value.length) return '本店购物车还是空的，先加购商品'
  if (shopCartItems.value.some((item) => !item.available)) return '购物车里有已下架或缺货的商品，请到购物车页移除'
  return validateDeliveryForm()
})
const canCheckout = computed(() => !checkoutBlockedReason.value && !ordering.value)

async function submitFromSheet() {
  if (ordering.value) return
  if (checkoutBlockedReason.value) {
    message.value = checkoutBlockedReason.value
    return
  }
  ordering.value = true
  message.value = ''
  try {
    const delivery = buildDelivery({ shopId, saveToProfile: false })
    await saveDeliveryInfo(delivery)
    const order = await createOrder(delivery)
    sheetOpen.value = false
    router.push(`/orders/${order.id}`)
  } catch (error) {
    message.value = errorMessage(error, '下单失败，请稍后重试')
  } finally {
    ordering.value = false
  }
}

async function onAddProduct(product) {
  message.value = ''
  if (shop.value?.status !== 'OPEN') {
    message.value = '店铺未营业，暂不能加购'
    return
  }
  try {
    await addProduct(product)
    message.value = '已加入购物车'
  } catch (error) {
    if (isAuthError(error)) {
      router.push('/login')
      return
    }
    message.value = errorMessage(error, '加购失败，请稍后重试')
  }
}

onMounted(async () => {
  // 进店就按本店已有商品显示底部购物车，不必等用户再点一次加购。
  loadCart()
  try {
    await load()
    loadReviews()
  } catch {
    loadError.value = '未连接后端，无法加载店铺（仅静态预览）'
  }
})
</script>

<template>
  <section class="shop-page">
    <div class="shop-topbar">
      <button class="back-home" data-testid="shop-back" @click="goBack">← 返回店铺列表</button>
      <div v-if="shop" class="topbar-actions">
        <RouterLink to="/coupons" class="topbar-link">红包卡券</RouterLink>
        <RouterLink :to="`/shops/${shopId}/reviews`" class="topbar-link">查看评价</RouterLink>
      </div>
    </div>

    <template v-if="shop">
      <ShopProfileHero :shop="shop" :shop-meta="shopMeta" :review-summary="reviewSummary" />
      <ShopStoreTabs v-model:active-tab="activeTab" :shop-id="shopId" :review-summary="reviewSummary" />

      <ShopMenuPanel
        v-if="activeTab === 'menu'"
        :shop-id="shopId"
        :shop-open="shop.status === 'OPEN'"
        :categories="categories"
        :active-category-id="activeCategoryId"
        :active-category-name="activeCategoryName"
        :products="products"
        :prod-loading="prodLoading"
        :pending-add-id="pendingAddId"
        :cart-qty-by-product="cartQtyByProduct"
        @select-category="selectCategory"
        @scroll-products="onProductsScroll"
        @add="onAddProduct"
      />
      <ShopInfoPanel v-else :shop="shop" :shop-meta="shopMeta" />

      <p v-if="message" data-testid="shop-message" role="status" class="shop-message">
        {{ message }}
      </p>
    </template>
    <p v-else class="loading-tip">{{ loadError || '店铺加载中…' }}</p>

    <ShopReviewPreview
      v-if="reviewSummary"
      :shop-id="shopId"
      :summary="reviewSummary"
      :preview="reviewPreview"
    />

    <ShopCartBar
      v-if="isCustomer && shopCartItems.length"
      :count="cartCount"
      :total="shopCartTotal"
      :delivery-fee="shopMeta.deliveryFee"
      :sheet-open="sheetOpen"
      @open="openSheet"
    />

    <ShopOrderSheet
      v-if="sheetOpen"
      v-model:recipient="recipient"
      v-model:contact="contact"
      v-model:address="deliveryAddress"
      :items="shopCartItems"
      :total="shopCartTotal"
      :blocked-reason="checkoutBlockedReason"
      :can-checkout="canCheckout"
      :ordering="ordering"
      @close="sheetOpen = false"
      @submit="submitFromSheet"
    />
  </section>
</template>

<style scoped>
.shop-page {
  display: flex;
  flex-direction: column;
  gap: 0.9rem;
  background: #ffffff;
  border-radius: 18px;
  padding: clamp(0.85rem, 2vw, 1.4rem);
  border: 1px solid var(--border-soft);
  box-shadow: var(--shadow-card);
}
.shop-topbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
}
.back-home {
  border: none;
  background: #f5f6f8;
  color: var(--text-primary);
  border-radius: 999px;
  padding: 0.36rem 0.9rem;
  cursor: pointer;
  font-size: 0.84rem;
  font-weight: 600;
}
.back-home:hover {
  background: #fff1e6;
  color: #ff4500;
}
.topbar-actions {
  display: flex;
  gap: 0.45rem;
}
.topbar-link {
  text-decoration: none;
  font-size: 0.8rem;
  font-weight: 600;
  color: var(--text-secondary);
  background: #f5f6f8;
  border-radius: 999px;
  padding: 0.32rem 0.75rem;
}
.topbar-link:hover {
  background: #fff1e6;
  color: #ff4500;
}
.shop-message {
  margin: 0;
  padding: 0.55rem 0.9rem;
  border-radius: 10px;
  background: #fff4ec;
  color: #e64500;
  font-size: 0.86rem;
  font-weight: 600;
}
.loading-tip {
  color: var(--text-muted);
  text-align: center;
  padding: 1.5rem 0;
}
@media (max-width: 640px) {
  .shop-page {
    padding: 0.65rem 0.6rem 0.9rem;
    gap: 0.65rem;
    border-radius: 14px;
    min-width: 0;
    max-width: 100%;
  }
  .shop-topbar { gap: 0.4rem; }
  .back-home, .topbar-link { font-size: 0.78rem; padding: 0.28rem 0.68rem; }
}
</style>
