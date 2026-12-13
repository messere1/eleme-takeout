<script setup>
import { computed, onMounted, ref } from 'vue'
import { describeError } from '@/api/v2/client'
import { getShopReviews } from '@/api/v2/reviews'
import { useRoute, useRouter } from 'vue-router'
import { demoShopPhoto, demoDishPhoto } from '@/utils/foodPhotos'
import { formatSales, getDishMeta, getShopMeta } from '@/utils/shopMeta'
import { getShop, listCategories, listProducts } from '@/api/shop'
import { addToCart, getCart, saveDeliveryInfo } from '@/api/cart'
import { createOrder } from '@/api/order'
import { getProfile } from '@/api/user'
import { session } from '@/utils/session'
import { isValidRecipientPhone, normalizeRecipientPhone } from '@/utils/recipientPhone'

const route = useRoute()
const router = useRouter()
const shopId = Number(route.params.id)

const shop = ref(null)
const activeTab = ref('menu') // menu | info
const reviewSummary = ref(null)
const reviewPreview = ref([])
const reviewError = ref('')

const shopMeta = computed(() => getShopMeta(shop.value || { id: shopId }))

async function loadReviews() {
  try {
    const data = await getShopReviews(shopId, { page: 1, size: 3 })
    reviewSummary.value = data?.summary || null
    reviewPreview.value = data?.items || []
  } catch (error) {
    reviewError.value = describeError(error)
  }
}

const categories = ref([])
const products = ref([])
const activeCategoryId = ref(null)
const message = ref('')
const loadError = ref('')
const pendingAddId = ref(null)

const STATUS_TEXT = {
  OPEN: '营业中',
  CLOSED: '休息中',
  TEMP_CLOSED: '临时打烊',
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

function fmt(value) {
  return (Number(value) || 0).toFixed(2)
}

function fmtClock(value) {
  return value ? String(value).slice(0, 5) : ''
}

const FOOD_EMOJI = ['🍜', '🍔', '🧋', '🍕', '🍣', '🥟', '🍗', '🍤', '🍰', '🥡']
const FOOD_BG = ['#fff1e8', '#fff0f0', '#f4f1ff', '#eef8ff', '#fff7ed', '#fdeef7']

function foodKey(name) {
  let h = 0
  const text = String(name || '')
  for (let i = 0; i < text.length; i += 1) h = (h * 31 + text.charCodeAt(i)) >>> 0
  return h
}

function foodEmoji(name) {
  return FOOD_EMOJI[foodKey(name) % FOOD_EMOJI.length]
}

function foodBg(name) {
  return FOOD_BG[foodKey(name) % FOOD_BG.length]
}

const productPage = ref(1)
const productTotalPages = ref(1)

const isCustomer = session.load()?.role === 'CUSTOMER'
const cartItems = ref([])
const sheetOpen = ref(false)
const recipient = ref('')
const contact = ref('')
const deliveryAddress = ref('')
const ordering = ref(false)

const shopCartItems = computed(() =>
  cartItems.value.filter((item) => item.shopId === shopId),
)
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

const activeCategoryName = computed(
  () => categories.value.find((c) => c.id === activeCategoryId.value)?.name || '全部菜品',
)

function cartCount() {
  return shopCartItems.value.reduce((sum, item) => sum + (item.quantity || 0), 0)
}

async function loadCart() {
  if (!isCustomer) return
  try {
    const data = await getCart()
    cartItems.value = data?.items ?? []
  } catch {
    /* 未登录或接口不可用 */
  }
}

async function seedAddress() {
  if (!isCustomer) return
  try {
    const me = await getProfile()
    if (me?.address) deliveryAddress.value = me.address
    if (me?.username) recipient.value = me.username
    if (me?.phone) contact.value = me.phone
  } catch {
    /* 忽略 */
  }
}

async function openSheet() {
  sheetOpen.value = true
  await seedAddress()
  await loadCart()
}

const checkoutBlockedReason = computed(() => {
  if (!isCustomer) return '请先登录顾客账号再下单'
  if (!shopCartItems.value.length) return '本店购物车还是空的，先加购商品'
  if (shopCartItems.value.some((item) => !item.available)) return '购物车里有已下架或缺货的商品，请到购物车页移除'
  if (!recipient.value.trim()) return '请填写收货人'
  if (!isValidRecipientPhone(contact.value)) return '联系电话需为 7~15 位数字（可含 +、空格、连字符）'
  if (deliveryAddress.value.trim().length < 5) return '收货地址至少 5 个字符'
  return ''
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
    const delivery = {
      shopId,
      recipientName: recipient.value.trim(),
      recipientPhone: normalizeRecipientPhone(contact.value),
      deliveryAddress: deliveryAddress.value.trim(),
      saveToProfile: false,
    }
    await saveDeliveryInfo(delivery)
    const order = await createOrder(delivery)
    sheetOpen.value = false
    router.push(`/orders/${order.id}`)
  } catch (error) {
    message.value = error?.message || '下单失败，请稍后重试'
  } finally {
    ordering.value = false
  }
}

const prodLoading = ref(false)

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
  loadReviews()
}

async function addProduct(product) {
  message.value = ''
  if (shop.value?.status !== 'OPEN') {
    message.value = '店铺未营业，暂不能加购'
    return
  }
  pendingAddId.value = product.id
  try {
    await addToCart({ productId: product.id, quantity: 1 })
    message.value = '已加入购物车'
    loadCart()
  } catch (error) {
    if (error?.code === 'AUTH_INVALID' || error?.code === 'AUTH_EXPIRED') {
      router.push('/login')
      return
    }
    message.value = error?.message || '加购失败，请稍后重试'
  } finally {
    pendingAddId.value = null
  }
}

onMounted(async () => {
  loadCart()
  try {
    await load()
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
      <div class="shop-hero-wrap">
        <img
          v-if="shop.coverImageUrl || demoShopPhoto(shop)"
          :src="shop.coverImageUrl || demoShopPhoto(shop)"
          class="shop-cover"
          alt="店铺封面"
          data-testid="shop-cover"
        />

        <header class="shop-head" :class="{ overlap: Boolean(shop.coverImageUrl || demoShopPhoto(shop)) }">
          <img
            v-if="shop.imageUrl"
            :src="shop.imageUrl"
            class="shop-logo"
            alt="店铺照片"
            data-testid="shop-image"
          />
          <div class="shop-info">
            <div class="shop-title-row">
              <span v-if="shopMeta.badge" class="shop-brand-badge">{{ shopMeta.badge }}</span>
              <h2 data-testid="shop-name">{{ shop.shopName }}</h2>
              <span
                data-testid="shop-status"
                class="shop-status"
                :class="{ open: shop.status === 'OPEN' }"
              >{{ STATUS_TEXT[shop.status] || shop.status }}</span>
            </div>

            <div class="shop-metrics-row">
              <span class="m-score">★ {{ reviewSummary ? reviewSummary.avgScore.toFixed(1) : shopMeta.rating.toFixed(1) }}</span>
              <span>月售 {{ formatSales(shopMeta.monthlySales) }}</span>
              <span>约 {{ shopMeta.deliveryMins }} 分钟送达</span>
              <span>起送 ¥{{ shopMeta.minOrder }}</span>
              <span :class="{ free: shopMeta.deliveryFee === 0 }">
                {{ shopMeta.deliveryFee === 0 ? '免配送费' : `配送 ¥${shopMeta.deliveryFee}` }}
              </span>
            </div>

            <p data-testid="shop-notice" class="shop-notice">公告：{{ shop.notice || '欢迎光临，现点现做' }}</p>

            <div class="shop-sub-meta">
              <p
                v-if="shop.openingTime && shop.closingTime"
                data-testid="shop-hours"
                class="shop-hours"
              >营业时间 {{ fmtClock(shop.openingTime) }}–{{ fmtClock(shop.closingTime) }}</p>
              <span v-if="shop.shopAddress" class="shop-addr-pill">{{ shop.shopAddress }}</span>
            </div>

            <div class="shop-coupon-strip">
              <span v-for="p in shopMeta.promos" :key="p" class="coupon-pill">{{ p }}</span>
              <RouterLink to="/coupons" class="coupon-more">领券 ›</RouterLink>
            </div>
          </div>
        </header>
      </div>

      <!-- 店内视图切换 Tab -->
      <nav class="store-tabs" role="tablist">
        <button type="button" class="store-tab" :class="{ active: activeTab === 'menu' }" @click="activeTab = 'menu'">
          点菜
        </button>
        <RouterLink :to="`/shops/${shopId}/reviews`" class="store-tab link-tab">
          评价 {{ reviewSummary ? `(${reviewSummary.total})` : '' }}
        </RouterLink>
        <button type="button" class="store-tab" :class="{ active: activeTab === 'info' }" @click="activeTab = 'info'">
          商家信息
        </button>
      </nav>

      <!-- 点菜区（默认展示，保持左侧分类+右侧菜品流） -->
      <div v-if="activeTab === 'menu'" class="shop-body">
        <aside class="cat-rail">
          <button
            v-for="category in categories"
            :key="category.id"
            :data-testid="`category-${category.id}`"
            class="cat-tab rail-tab"
            :class="{ active: activeCategoryId === category.id }"
            @click="selectCategory(category.id)"
          >
            {{ category.name }}
          </button>
        </aside>

        <div class="prod-scroll" @scroll="onProductsScroll">
          <div class="cat-section-head">
            <h3>{{ activeCategoryName }}</h3>
            <span>共 {{ products.length }} 道菜品</span>
          </div>

          <ul v-if="products.length" class="product-list">
            <li
              v-for="(product, idx) in products"
              :key="product.id"
              :data-testid="`product-card-${product.id}`"
              class="product-card"
              :class="{ off: product.status !== 'ON_SALE' || product.stock === 0 }"
            >
              <div class="dish-media">
                <img
                  v-if="product.imageUrl || demoDishPhoto(product, shopId)"
                  :src="product.imageUrl || demoDishPhoto(product, shopId)"
                  class="dish-thumb"
                  :alt="product.imageUrl ? product.name : '菜品示意图'"
                  loading="lazy"
                />
                <div
                  v-else
                  class="dish-thumb"
                  :style="{ background: foodBg(product.name) }"
                >{{ foodEmoji(product.name) }}</div>
                <span v-if="getDishMeta(product, idx).badge" class="dish-badge">
                  {{ getDishMeta(product, idx).badge }}
                </span>
              </div>

              <div class="product-info">
                <strong class="product-name">{{ product.name }}</strong>
                <span class="product-desc">{{ product.description || '门店招牌热卖，现点现做' }}</span>
                <div class="product-stats">
                  <span>月售 {{ getDishMeta(product, idx).monthlySales }}</span>
                  <span>好评率 {{ getDishMeta(product, idx).likeRate }}%</span>
                  <span v-if="product.stock !== undefined && product.stock <= 5" class="low-stock">
                    {{ product.stock > 0 ? `仅剩 ${product.stock} 份` : '已售罄' }}
                  </span>
                </div>
                <div class="product-foot">
                  <div class="price-box">
                    <span class="product-price"><em>¥</em>{{ fmt(product.price) }}</span>
                    <span v-if="cartQtyByProduct.get(product.id)" class="in-cart-pill">
                      已选 {{ cartQtyByProduct.get(product.id) }}
                    </span>
                  </div>
                  <button
                    :data-testid="`add-${product.id}`"
                    class="add-btn"
                    :disabled="product.status !== 'ON_SALE' || shop.status !== 'OPEN' || pendingAddId === product.id"
                    @click="addProduct(product)"
                  >
                    {{ pendingAddId === product.id ? '加入中…' : '+ 加购' }}
                  </button>
                </div>
              </div>
            </li>
          </ul>
          <p v-else class="empty-tip">该分类暂时没有商品</p>
          <p v-if="prodLoading" class="feed-loading">加载中…</p>
        </div>
      </div>

      <!-- 商家档案页签 -->
      <div v-else class="shop-info-panel">
        <div class="info-row">
          <span>门店名称</span>
          <strong>{{ shop.shopName }}</strong>
        </div>
        <div class="info-row">
          <span>门店地址</span>
          <strong>{{ shop.shopAddress || '天津大学北洋园校区' }}</strong>
        </div>
        <div class="info-row">
          <span>营业时间</span>
          <strong>{{ shop.openingTime && shop.closingTime ? `${fmtClock(shop.openingTime)}–${fmtClock(shop.closingTime)}` : '全天营业' }}</strong>
        </div>
        <div class="info-row">
          <span>配送服务</span>
          <strong>{{ shopMeta.deliveryTag }} · 约 {{ shopMeta.deliveryMins }} 分钟送达</strong>
        </div>
        <div class="info-row">
          <span>门店公告</span>
          <strong>{{ shop.notice || '现点现做，感谢支持' }}</strong>
        </div>
        <div class="info-row">
          <span>服务说明</span>
          <strong>支持在线支付、红包抵扣与订单售后退款</strong>
        </div>
      </div>

      <p v-if="message" data-testid="shop-message" role="status" class="shop-message">
        {{ message }}
      </p>
    </template>
    <p v-else class="loading-tip">{{ loadError || '店铺加载中…' }}</p>

    <section v-if="reviewSummary" class="shop-reviews" data-testid="shop-reviews">
      <header class="sr-head">
        <h3>用户评价 <b>{{ reviewSummary.avgScore.toFixed(1) }}</b></h3>
        <RouterLink :to="`/shops/${shopId}/reviews`" class="sr-all" data-testid="shop-reviews-all">
          查看全部 {{ reviewSummary.total }} 条 ›
        </RouterLink>
      </header>
      <p v-if="!reviewPreview.length" class="sr-empty">还没有评价，点完餐来写第一条吧。</p>
      <article v-for="r in reviewPreview" :key="r.reviewId" class="sr-item">
        <div class="sr-row">
          <span class="sr-user">{{ r.anonymous ? '匿名用户' : r.userName }}</span>
          <span class="sr-stars">{{ '★'.repeat(r.score) }}</span>
        </div>
        <p class="sr-content">{{ r.content }}</p>
        <div v-if="r.images?.length" class="sr-images">
          <img v-for="(url, i) in r.images" :key="url" :src="url" :alt="`评价图片${i + 1}`" />
        </div>
        <p v-if="r.reply" class="sr-reply">商家回复：{{ r.reply.content }}</p>
      </article>
    </section>

    <button
      v-if="isCustomer && shopCartItems.length"
      type="button"
      data-testid="shop-cart-bar"
      class="shop-cart-bar"
      :aria-expanded="sheetOpen"
      aria-controls="shop-cart-sheet"
      @click="openSheet"
    >
      <span class="cart-left">
        <span class="cart-summary">🛒 共 {{ cartCount() }} 件</span>
        <span class="cart-fee-tip">{{ shopMeta.deliveryFee === 0 ? '免配送费' : `另需配送费 ¥${shopMeta.deliveryFee}` }}</span>
      </span>
      <strong class="cart-total-num">合计 ¥{{ fmt(shopCartTotal) }}</strong>
      <span class="cart-go">{{ sheetOpen ? '收起 ▲' : '去结算' }}</span>
    </button>

    <div v-if="sheetOpen" id="shop-cart-sheet" class="shop-sheet">
      <header class="sheet-head">
        <h3>订单信息</h3>
        <button class="sheet-close" @click="sheetOpen = false">收起 ▲</button>
      </header>
      <ul class="sheet-items">
        <li v-for="item in shopCartItems" :key="item.id" :data-testid="`shop-sheet-item-${item.id}`">
          <span>{{ item.productName }} × {{ item.quantity }}</span>
          <strong>¥{{ fmt(item.subtotal) }}</strong>
        </li>
      </ul>
      <div class="field">
        <label>收货人</label>
        <el-input v-model="recipient" placeholder="收货人" maxlength="30" />
      </div>
      <div class="field">
        <label>联系电话</label>
        <el-input v-model="contact" placeholder="联系电话" maxlength="20" />
      </div>
      <div class="field">
        <label>收货地址</label>
        <el-input v-model="deliveryAddress" placeholder="收货地址" maxlength="255" />
      </div>
      <div class="sheet-total">合计 <strong>¥{{ fmt(shopCartTotal) }}</strong></div>
      <p
        v-if="checkoutBlockedReason"
        data-testid="shop-checkout-hint"
        class="shop-checkout-hint"
      >{{ checkoutBlockedReason }}</p>
      <button data-testid="shop-checkout" class="checkout-btn" :disabled="!canCheckout" @click="submitFromSheet">
        {{ ordering ? '提交中…' : '提交订单' }}
      </button>
    </div>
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
.shop-hero-wrap {
  display: flex;
  flex-direction: column;
}
.shop-cover {
  display: block;
  width: 100%;
  aspect-ratio: 4 / 1;
  max-height: 14.5rem;
  object-fit: cover;
  object-position: center;
  border-radius: 16px;
  background: #fff4ec;
}
.shop-head {
  display: flex;
  align-items: flex-start;
  gap: 1rem;
  padding: 1rem 1.1rem;
  background: #ffffff;
  border-radius: 16px;
  border: 1px solid #f0f1f5;
  box-shadow: 0 4px 16px rgba(15, 23, 42, 0.05);
}
.shop-head.overlap {
  margin: -2.2rem 0.85rem 0;
  position: relative;
  z-index: 2;
}
.shop-logo {
  flex: 0 0 auto;
  width: 4.5rem;
  height: 4.5rem;
  border-radius: 14px;
  object-fit: cover;
  border: 2px solid #ffffff;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.12);
  background: #fff4ec;
}
.shop-info {
  flex: 1 1 auto;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 0.38rem;
}
.shop-title-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 0.5rem;
}
.shop-brand-badge {
  font-size: 0.68rem;
  font-weight: 800;
  background: linear-gradient(135deg, #ffd100, #ffb000);
  color: #2b1700;
  padding: 0.12rem 0.45rem;
  border-radius: 6px;
}
.shop-head h2 {
  margin: 0;
  font-size: clamp(1.25rem, 2.6vw, 1.65rem);
  font-weight: 800;
  letter-spacing: -0.02em;
}
.shop-status {
  margin-left: auto;
  font-size: 0.74rem;
  font-weight: 700;
  padding: 0.18rem 0.6rem;
  border-radius: 999px;
  background: #f2f3f5;
  color: #666;
}
.shop-status.open {
  background: #e9f9ef;
  color: #169c53;
}
.shop-metrics-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 0.6rem;
  font-size: 0.82rem;
  color: var(--text-secondary);
}
.m-score {
  color: #ff5500;
  font-weight: 800;
}
.shop-metrics-row .free {
  color: #169c53;
  font-weight: 700;
}
.shop-notice {
  margin: 0;
  color: var(--text-muted);
  font-size: 0.82rem;
}
.shop-sub-meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.65rem;
}
.shop-hours {
  margin: 0;
  color: #e64500;
  font-size: 0.8rem;
  font-weight: 600;
}
.shop-addr-pill {
  font-size: 0.78rem;
  color: var(--text-secondary);
}
.shop-coupon-strip {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 0.35rem;
  margin-top: 0.15rem;
}
.coupon-pill {
  font-size: 0.72rem;
  font-weight: 700;
  color: #e63e00;
  background: #fff3ed;
  border: 1px solid #ffd0b8;
  border-radius: 6px;
  padding: 0.12rem 0.48rem;
}
.coupon-more {
  margin-left: auto;
  font-size: 0.76rem;
  font-weight: 700;
  color: #ff4500;
  text-decoration: none;
}

/* 店内 Tab */
.store-tabs {
  display: flex;
  align-items: center;
  gap: 1.4rem;
  border-bottom: 1px solid #f0f1f5;
  padding: 0 0.25rem;
}
.store-tab {
  position: relative;
  border: none;
  background: transparent;
  padding: 0.55rem 0.2rem;
  font-size: 0.95rem;
  font-weight: 600;
  color: var(--text-secondary);
  text-decoration: none;
  cursor: pointer;
}
.store-tab.active {
  color: var(--text-primary);
  font-weight: 800;
}
.store-tab.active::after {
  content: '';
  position: absolute;
  left: 0;
  right: 0;
  bottom: -1px;
  height: 3px;
  border-radius: 999px;
  background: var(--brand-gradient);
}

/* 左侧分类栏 + 右侧商品区 */
.shop-body {
  display: flex;
  gap: 0.9rem;
  align-items: stretch;
}
.cat-rail {
  width: 7.5rem;
  flex-shrink: 0;
  height: 62vh;
  position: sticky;
  top: 0.75rem;
  overflow-y: auto;
  overscroll-behavior: contain;
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
  background: #f7f8fa;
  border-radius: 14px;
  padding: 0.4rem;
}
.cat-tab {
  border: none;
  border-left: 3px solid transparent;
  background: transparent;
  padding: 0.62rem 0.5rem;
  border-radius: 10px;
  cursor: pointer;
  color: var(--text-secondary);
  font-size: 0.84rem;
  font-weight: 500;
  line-height: 1.35;
  transition: all 0.14s ease;
}
.cat-tab:hover {
  background: rgba(255, 255, 255, 0.7);
}
.cat-tab.active {
  background: #ffffff;
  border-left-color: #ff5500;
  color: #e64500;
  font-weight: 600;
  box-shadow: 0 2px 8px rgba(15, 23, 42, 0.05);
}
.rail-tab {
  width: 100%;
  text-align: center;
  word-break: break-word;
}
.prod-scroll {
  flex: 1;
  min-width: 0;
  height: 62vh;
  overflow-y: auto;
  overscroll-behavior: contain;
  display: flex;
  flex-direction: column;
  gap: 0.7rem;
  padding-right: 0.2rem;
}
.cat-section-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  padding: 0.1rem 0.2rem;
}
.cat-section-head h3 {
  margin: 0;
  font-size: 0.96rem;
  font-weight: 800;
}
.cat-section-head span {
  font-size: 0.75rem;
  color: var(--text-muted);
}
.product-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.75rem;
}
.product-card {
  display: flex;
  align-items: stretch;
  gap: 0.8rem;
  padding: 0.75rem;
  background: #ffffff;
  border: 1px solid #eff0f4;
  border-radius: 14px;
  transition: box-shadow 0.14s ease, border-color 0.14s ease;
}
.product-card:hover {
  border-color: #ffc399;
  box-shadow: 0 6px 18px rgba(255, 85, 0, 0.08);
}
.product-card.off {
  opacity: 0.65;
}
.dish-media {
  position: relative;
  flex-shrink: 0;
  width: 6.2rem;
  height: 6.2rem;
}
.dish-thumb {
  width: 100%;
  height: 100%;
  border-radius: 12px;
  object-fit: cover;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 2.6rem;
}
.dish-badge {
  position: absolute;
  top: 0;
  left: 0;
  font-size: 0.62rem;
  font-weight: 800;
  background: linear-gradient(135deg, #ffd100, #ffb000);
  color: #2b1700;
  padding: 0.1rem 0.36rem;
  border-radius: 12px 0 8px 0;
}
.product-info {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 0.24rem;
}
.product-name {
  font-size: 0.98rem;
  font-weight: 800;
  color: var(--text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.product-desc {
  color: var(--text-muted);
  font-size: 0.78rem;
  line-height: 1.35;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.product-stats {
  display: flex;
  align-items: center;
  gap: 0.45rem;
  font-size: 0.72rem;
  color: var(--text-muted);
}
.low-stock {
  color: #e63e00;
  font-weight: 600;
}
.product-foot {
  margin-top: auto;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.4rem;
  padding-top: 0.25rem;
}
.price-box {
  display: flex;
  align-items: center;
  gap: 0.35rem;
}
.product-price {
  color: #ff3b00;
  font-family: var(--font-num);
  font-variant-numeric: tabular-nums;
  font-weight: 700;
  font-size: 1.12rem;
}
.shop-head h2, .shop-brand-badge, .m-score, .store-tab.active, .cat-section-head h3, .product-name, .dish-badge {
  font-weight: 600;
}
.m-score, .shop-metrics-row, .product-stats, .cart-total-num {
  font-family: var(--font-num);
  font-variant-numeric: tabular-nums;
}
.product-price em {
  font-style: normal;
  font-size: 0.78rem;
  margin-right: 1px;
}
.in-cart-pill {
  font-size: 0.68rem;
  font-weight: 700;
  color: #ff4500;
  background: #fff1e6;
  padding: 0.08rem 0.4rem;
  border-radius: 999px;
}
.add-btn {
  flex-shrink: 0;
  border: none;
  background: var(--brand-gradient);
  color: #ffffff;
  font-weight: 700;
  font-size: 0.8rem;
  padding: 0.38rem 0.9rem;
  border-radius: 999px;
  cursor: pointer;
  box-shadow: 0 3px 10px rgba(255, 69, 0, 0.25);
  transition: transform 0.12s ease;
}
.add-btn:hover:not(:disabled) {
  transform: scale(1.03);
}
.add-btn:disabled {
  background: #eceef2;
  color: #9ca3af;
  box-shadow: none;
  cursor: not-allowed;
}

/* 商家信息面板 */
.shop-info-panel {
  display: flex;
  flex-direction: column;
  gap: 0.65rem;
  padding: 0.75rem 0.25rem;
}
.info-row {
  display: flex;
  justify-content: space-between;
  gap: 1rem;
  padding: 0.7rem 0.9rem;
  background: #f8f9fb;
  border-radius: 12px;
  font-size: 0.88rem;
}
.info-row span {
  color: var(--text-muted);
  flex-shrink: 0;
}
.info-row strong {
  color: var(--text-primary);
  text-align: right;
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
.empty-tip, .loading-tip, .feed-loading {
  color: var(--text-muted);
  text-align: center;
  padding: 1.5rem 0;
}

/* 评价模块 */
.shop-reviews {
  margin-top: 0.5rem;
  background: #f9fafc;
  border-radius: 14px;
  padding: 1rem 1.1rem;
  border: 1px solid #eff0f4;
}
.sr-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: 0.5rem;
}
.sr-head h3 { margin: 0; font-size: 1rem; }
.sr-head b { color: #ff5500; margin-left: 0.3rem; }
.sr-all { color: #ff5500; font-size: 0.8rem; text-decoration: none; font-weight: 600; }
.sr-item { padding: 0.6rem 0; border-top: 1px dashed #e7e9ee; }
.sr-row { display: flex; justify-content: space-between; font-size: 0.82rem; }
.sr-user { color: var(--text-primary); font-weight: 600; }
.sr-stars { color: #ffb400; letter-spacing: 0.05rem; }
.sr-images { display: flex; gap: 6px; margin: 4px 0 0; }
.sr-images img { width: 48px; height: 48px; object-fit: cover; border-radius: 6px; }
.sr-content { margin: 0.3rem 0 0; color: var(--text-secondary); font-size: 0.85rem; line-height: 1.55; }
.sr-reply { margin: 0.35rem 0 0; background: #ffffff; border-radius: 8px; padding: 0.45rem 0.65rem; color: var(--text-muted); font-size: 0.78rem; }
.sr-empty { margin: 0; color: var(--text-muted); font-size: 0.82rem; }

/* 美团/饿了么底部深色胶囊购物车条 */
.shop-cart-bar {
  position: fixed;
  left: 50%;
  transform: translateX(-50%);
  bottom: calc(var(--tabbar-height) + 0.5rem);
  box-sizing: border-box;
  width: min(94%, 46rem);
  border: none;
  font: inherit;
  background: linear-gradient(135deg, #24262c 0%, #15171c 100%);
  color: #ffffff;
  border-radius: 999px;
  padding: 0.5rem 0.55rem 0.5rem 1.25rem;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  box-shadow: 0 10px 28px rgba(15, 23, 42, 0.34);
  cursor: pointer;
  z-index: 25;
}
.cart-left {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  line-height: 1.2;
}
.cart-summary {
  font-weight: 700;
  font-size: 0.88rem;
  color: #ffd100;
}
.cart-fee-tip {
  font-size: 0.7rem;
  color: rgba(255, 255, 255, 0.68);
}
.cart-total-num {
  margin-left: auto;
  font-size: 1.05rem;
  color: #ffffff;
}
.cart-go {
  background: var(--brand-gradient);
  color: #ffffff;
  border-radius: 999px;
  padding: 0.48rem 1.25rem;
  font-size: 0.88rem;
  font-weight: 700;
}

.shop-sheet {
  position: fixed;
  left: 50%;
  transform: translateX(-50%);
  bottom: var(--tabbar-height);
  box-sizing: border-box;
  width: min(100%, 48rem);
  max-height: min(68vh, 34rem);
  max-height: min(68dvh, 34rem);
  overflow-y: auto;
  -webkit-overflow-scrolling: touch;
  background: #ffffff;
  border-radius: 20px 20px 0 0;
  padding: 1.1rem 1.25rem calc(1.2rem + env(safe-area-inset-bottom, 0px));
  box-shadow: 0 -10px 30px rgba(15, 23, 42, 0.16);
  z-index: 26;
  display: flex;
  flex-direction: column;
  gap: 0.72rem;
}
.shop-sheet .sheet-head { display: flex; justify-content: space-between; align-items: center; }
.shop-sheet .sheet-head h3 { margin: 0; font-size: 1.02rem; }
.shop-sheet .sheet-close { border: none; background: transparent; color: #ff5500; font-weight: 600; cursor: pointer; }
.shop-sheet .sheet-items { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 0.4rem; }
.shop-sheet .sheet-items li { display: flex; justify-content: space-between; font-size: 0.92rem; }
.shop-sheet .sheet-items li strong { color: #ff3b00; }
.shop-sheet .field { display: flex; flex-direction: column; gap: 0.35rem; }
.shop-sheet .field label { font-size: 0.84rem; color: var(--text-secondary); }
.shop-sheet .sheet-total { display: flex; justify-content: space-between; border-top: 1px dashed #eceef2; padding-top: 0.65rem; font-weight: 600; }
.shop-sheet .sheet-total strong { color: #ff3b00; font-size: 1.1rem; }
.shop-checkout-hint { margin: 0; color: #e64500; font-size: 0.84rem; }
.shop-sheet .checkout-btn {
  border: none;
  background: var(--brand-gradient);
  color: #ffffff;
  font-weight: 700;
  font-size: 0.95rem;
  border-radius: 999px;
  padding: 0.72rem 0;
  cursor: pointer;
}
.shop-sheet .checkout-btn:disabled {
  background: #e5e7eb;
  color: #9ca3af;
  cursor: not-allowed;
}

@media (max-width: 960px) {
  .product-list { grid-template-columns: minmax(0, 1fr); }
}
@media (max-width: 560px) {
  .shop-cover { aspect-ratio: 16 / 7; }
  .shop-head.overlap { margin: -1.4rem 0 0; }
  .cat-rail { width: 4.8rem; padding: 0.25rem; }
  .dish-media { width: 5rem; height: 5rem; }
}
</style>
