<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { listRecommendedShops, listShops } from '@/api/shop'
import { listBusinessCategories } from '@/api/merchant'
import { categoryPhoto, demoShopPhoto, foodPhoto } from '@/utils/foodPhotos'
import { formatSales, getShopMeta } from '@/utils/shopMeta'

const router = useRouter()

function goSearch(q) {
  if (typeof q === 'string' && q.trim()) {
    router.push({ path: '/search', query: { q: q.trim() } })
    return
  }
  router.push('/search')
}

const HOT_KEYWORDS = ['麻辣香锅', '鲜果奶茶', '安格斯牛堡', '豚骨拉面', '炭烤羊肉串', '煎饼果子', '轻食沙拉']

const PROMO_TILES = [
  { title: '红包卡券', sub: '满减红包下单立减', badge: '领券', to: '/coupons', tone: 'orange' },
  { title: '积分商城', sub: '积分兑换无门槛券', badge: '积分', to: '/points', tone: 'gold' },
  { title: '我的钱包', sub: '余额充值快捷付款', badge: '余额', to: '/wallet', tone: 'blue' },
  { title: '夜宵烧烤', sub: '炭火烤串热乎送达', badge: '夜宵', query: '烧烤', tone: 'purple' },
]

const EMOJI = ['🥞', '🌶️', '🧋', '🍣', '🍢', '🍞', '🍔', '🥡']
const BG = ['#fff1e8', '#fff0f0', '#f4f1ff', '#eef8ff', '#fff7ed', '#fdeef7']

const shops = ref([])
const feedError = ref('')

// 短标签只给不与其它品类重名的用；奶茶甜品/甜品烘焙、中式快餐/快餐便当这类
// 名字相近的品类保留全名，否则两个 chip 会显示成同一个词。
const CATEGORY_META = {
  快餐便当: ['🍜', '快餐便当'],
  奶茶饮品: ['🧋', '奶茶果茶'],
  小吃炸物: ['🍗', '小吃炸物'],
  汉堡披萨: ['🍔', '汉堡披萨'],
  日韩料理: ['🍣', '日韩料理'],
  烧烤夜宵: ['🍢', '烧烤夜宵'],
  甜品烘焙: ['🍰', '甜品烘焙'],
  健康轻食: ['🥗', '健康轻食'],
  中式快餐: ['🍚', '中式快餐'],
  西式简餐: ['🍝', '西式简餐'],
  奶茶甜品: ['🍮', '奶茶甜品'],
  地方菜系: ['🥘', '地方菜系'],
}

const categories = ref([])
const activeCategoryId = ref(null)

// 美团/饿了么风格筛选与排序
const sortKey = ref('default') // default | sales | rating | speed | minOrder
const filterOpenOnly = ref(false)
const filterFreeDelivery = ref(false)
const filterHighRated = ref(false)

const SORT_OPTIONS = [
  { key: 'default', label: '综合排序' },
  { key: 'sales', label: '销量最高' },
  { key: 'rating', label: '评分最高' },
  { key: 'speed', label: '配送最快' },
  { key: 'minOrder', label: '起送最低' },
]

function decorate(shop, index) {
  return {
    ...shop,
    emoji: shop.emoji || EMOJI[index % EMOJI.length],
    bg: shop.bg || BG[index % BG.length],
    meta: getShopMeta(shop),
  }
}

function statusText(status) {
  return { OPEN: '营业中', CLOSED: '休息中', TEMP_CLOSED: '临时打烊' }[status] || status
}

const currentPage = ref(1)
const totalPages = ref(1)
const feedLoading = ref(false)
let latestLoadId = 0

const recommended = ref([])

const displayedShops = computed(() => {
  let list = shops.value
  if (filterOpenOnly.value) list = list.filter((s) => s.status === 'OPEN')
  if (filterFreeDelivery.value) list = list.filter((s) => s.meta.deliveryFee === 0)
  if (filterHighRated.value) list = list.filter((s) => s.meta.rating >= 4.8)

  if (sortKey.value === 'default') return list
  const copy = [...list]
  if (sortKey.value === 'sales') copy.sort((a, b) => b.meta.monthlySales - a.meta.monthlySales)
  else if (sortKey.value === 'rating') copy.sort((a, b) => b.meta.rating - a.meta.rating)
  else if (sortKey.value === 'speed') copy.sort((a, b) => a.meta.deliveryMins - b.meta.deliveryMins)
  else if (sortKey.value === 'minOrder') copy.sort((a, b) => a.meta.minOrder - b.meta.minOrder)
  return copy
})

const activeCategoryName = computed(
  () => categories.value.find((item) => item.id === activeCategoryId.value)?.name || '附近推荐好店',
)

const hasActiveFilters = computed(
  () => Boolean(activeCategoryId.value || filterOpenOnly.value || filterFreeDelivery.value || filterHighRated.value || sortKey.value !== 'default'),
)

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

async function loadRecommended() {
  try {
    const items = await listRecommendedShops(10)
    recommended.value = (items || []).map(decorate)
  } catch {
    recommended.value = []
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
    if (loadId !== latestLoadId) return
    const items = (data?.items || []).map(decorate)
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

function handleTileClick(tile) {
  if (tile.query) {
    goSearch(tile.query)
    return
  }
  if (tile.to) router.push(tile.to)
}

const brandHeight = ref(56)
const browseHeight = ref(0)
const searchBox = ref(null)
const browseBlock = ref(null)

function measureShell() {
  const bar = document.querySelector('.brand-bar')
  if (bar) brandHeight.value = bar.offsetHeight
  const tabbar = document.querySelector('.tabbar')
  const searchHeight = searchBox.value ? searchBox.value.offsetHeight : 0
  const reserved =
    brandHeight.value + searchHeight + (tabbar ? tabbar.offsetHeight : 0) + 12
  browseHeight.value = Math.max(240, window.innerHeight - reserved)
}

const shellStyle = computed(() => ({
  '--brand-h': `${brandHeight.value}px`,
  ...(browseHeight.value ? { '--browse-h': `${browseHeight.value}px` } : {}),
}))

function maybeLoadMore() {
  const block = browseBlock.value
  if (!block) return
  const nearBottom = block.scrollTop + block.clientHeight >= block.scrollHeight - 60
  if (nearBottom && currentPage.value < totalPages.value) {
    load(currentPage.value + 1, true)
  }
}

function searchStuck() {
  const box = searchBox.value
  if (!box) return false
  return box.getBoundingClientRect().top <= brandHeight.value + 2
}

function relayScroll(delta) {
  const block = browseBlock.value
  if (!block || delta === 0) return false
  if (!searchStuck()) return false

  const canDown = block.scrollTop + block.clientHeight < block.scrollHeight - 1
  const canUp = block.scrollTop > 0

  if (delta > 0) {
    if (!canDown) return false
    block.scrollTop += delta
    maybeLoadMore()
  } else {
    if (!canUp) return false
    block.scrollTop += delta
  }
  return true
}

function onWindowWheel(event) {
  if (relayScroll(event.deltaY)) event.preventDefault()
}

let touchLastX = 0
let touchLastY = 0

function onWindowTouchStart(event) {
  touchLastX = event.touches[0]?.clientX ?? 0
  touchLastY = event.touches[0]?.clientY ?? 0
}

function onWindowTouchMove(event) {
  const point = event.touches[0]
  if (!point) return

  const dx = touchLastX - point.clientX
  const dy = touchLastY - point.clientY
  touchLastX = point.clientX
  touchLastY = point.clientY

  if (Math.abs(dx) > Math.abs(dy)) return

  if (relayScroll(dy)) event.preventDefault()
}

function onChannelWheel(event) {
  const el = event.currentTarget
  if (el.scrollWidth <= el.clientWidth) return
  const delta = event.deltaY
  const canRight = el.scrollLeft + el.clientWidth < el.scrollWidth - 1
  const canLeft = el.scrollLeft > 0
  if ((delta > 0 && !canRight) || (delta < 0 && !canLeft)) return
  el.scrollLeft += delta
  event.preventDefault()
  event.stopPropagation()
}

onMounted(() => {
  measureShell()
  load(1)
  loadRecommended()
  listBusinessCategories()
    .then((items) => {
      categories.value = (items || []).map((c) => {
        const meta = CATEGORY_META[c.name] || ['🍽️', c.name.slice(0, 4)]
        return { ...c, emoji: meta[0], displayName: meta[1] }
      })
    })
    .catch(() => {
      categories.value = []
    })
  window.addEventListener('wheel', onWindowWheel, { passive: false })
  window.addEventListener('touchstart', onWindowTouchStart, { passive: true })
  window.addEventListener('touchmove', onWindowTouchMove, { passive: false })
  window.addEventListener('resize', measureShell)
})
onUnmounted(() => {
  window.removeEventListener('wheel', onWindowWheel)
  window.removeEventListener('touchstart', onWindowTouchStart)
  window.removeEventListener('touchmove', onWindowTouchMove)
  window.removeEventListener('resize', measureShell)
})
</script>

<template>
  <div class="flash-home" :style="shellStyle">
    <!-- 吸顶搜索栏 -->
    <div
      ref="searchBox"
      class="search-box"
      data-testid="home-search-entry"
      role="button"
      tabindex="0"
      @click="goSearch()"
      @keyup.enter="goSearch()"
    >
      <svg class="search-icon" width="19" height="19" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" aria-hidden="true"><circle cx="10.5" cy="10.5" r="6.5"/><path d="m15.5 15.5 4 4"/></svg>
      <span class="search-placeholder">搜索店铺、美食，如：麻辣香锅 · 鲜果奶茶 · 煎饼果子</span>
      <span class="search-action" aria-hidden="true">搜索</span>
    </div>

    <div ref="browseBlock" class="browse-block" @scroll.passive="maybeLoadMore">
      <!-- 热搜关键词直达 -->
      <div class="hot-strip" aria-label="热门搜索">
        <span class="hot-label">热搜</span>
        <button
          v-for="word in HOT_KEYWORDS"
          :key="word"
          type="button"
          class="hot-pill"
          @click="goSearch(word)"
        >{{ word }}</button>
      </div>

      <!-- 活动横幅 + 快捷入口 -->
      <section class="hero-stage">
        <div class="flash-hero" @click="goSearch('香锅')">
          <img class="hero-photo" :src="foodPhoto('spicy-hotpot')" alt="" fetchpriority="high" />
          <div class="hero-brand">
            <span class="hero-eyebrow">午间特惠</span>
            <h2>热食现做，准时送达</h2>
            <p>周边多家合作门店满减叠加，支持红包与积分抵扣</p>
            <div class="hero-perks">
              <span>准时送达</span>
              <span>满减优惠</span>
              <span>积分抵现</span>
            </div>
          </div>
        </div>

        <div class="promo-tiles">
          <button
            v-for="tile in PROMO_TILES"
            :key="tile.title"
            type="button"
            class="promo-tile"
            :class="`tone-${tile.tone}`"
            @click="handleTileClick(tile)"
          >
            <div class="tile-copy">
              <span class="tile-badge">{{ tile.badge }}</span>
              <strong>{{ tile.title }}</strong>
              <small>{{ tile.sub }}</small>
            </div>
            <span class="tile-arrow" aria-hidden="true">›</span>
          </button>
        </div>
      </section>

      <!-- 金刚区：经营品类导航 -->
      <section class="channel-card">
        <div class="channel" data-testid="home-channel" @wheel="onChannelWheel">
          <button
            v-for="item in categories"
            :key="item.id"
            class="channel-chip"
            :class="{ active: activeCategoryId === item.id }"
            :data-testid="`home-category-${item.id}`"
            @click="selectCategory(item.id)"
          >
            <span class="chip-emoji" aria-hidden="true">
              <img v-if="categoryPhoto(item.name)" :src="categoryPhoto(item.name)" alt="" loading="lazy" />
              <template v-else>{{ item.emoji }}</template>
            </span>
            <span class="chip-label">{{ item.displayName }}</span>
          </button>
        </div>
      </section>

      <!-- 猜你喜欢横向卷轴 -->
      <section v-if="recommended.length" class="recommend" data-testid="home-recommend">
        <div class="section-head">
          <div class="section-head-left">
            <h2 class="recommend-title">猜你喜欢</h2>
            <span class="section-pill">口碑推荐</span>
          </div>
          <button type="button" class="section-more" @click="goSearch()">全部店铺 ›</button>
        </div>
        <div class="recommend-row" @wheel="onChannelWheel">
          <RouterLink
            v-for="shop in recommended"
            :key="shop.id"
            :to="`/shops/${shop.id}`"
            :data-testid="`home-recommend-${shop.id}`"
            class="recommend-card"
          >
            <div class="rec-media">
              <img
                v-if="shop.imageUrl || demoShopPhoto(shop)"
                :src="shop.imageUrl || demoShopPhoto(shop)"
                class="recommend-thumb"
                alt="店铺照片"
                :data-testid="`home-recommend-image-${shop.id}`"
              />
              <div v-else class="recommend-thumb" :style="{ background: shop.bg }">{{ shop.emoji }}</div>
              <span v-if="shop.meta.badge" class="rec-ribbon">{{ shop.meta.badge }}</span>
              <span class="rec-eta">{{ shop.meta.deliveryMins }}分钟</span>
            </div>
            <div class="rec-body">
              <strong class="recommend-name">{{ shop.shopName }}</strong>
              <div class="rec-stats">
                <span class="rec-rating">★ {{ shop.meta.rating.toFixed(1) }}</span>
                <span class="rec-sales">月售{{ formatSales(shop.meta.monthlySales) }}</span>
                <span class="recommend-status" :class="{ open: shop.status === 'OPEN' }">{{ statusText(shop.status) }}</span>
              </div>
              <div class="rec-tags">
                <span v-for="promo in shop.meta.promos.slice(0, 2)" :key="promo" class="promo-tag">{{ promo }}</span>
              </div>
            </div>
          </RouterLink>
        </div>
      </section>

      <!-- 附近好店流 + 美团/饿了么筛选排序条 -->
      <section class="shop-feed">
        <div class="feed-head">
          <div class="section-head-left">
            <h2 class="section-title">{{ activeCategoryName }}</h2>
            <span v-if="displayedShops.length" class="shop-count">共 {{ displayedShops.length }} 家</span>
          </div>
          <button v-if="hasActiveFilters" type="button" class="reset-btn" @click="resetAllFilters">重置筛选</button>
        </div>

        <div class="filter-bar">
          <div class="sort-tabs" role="tablist">
            <button
              v-for="opt in SORT_OPTIONS"
              :key="opt.key"
              type="button"
              class="sort-tab"
              :class="{ active: sortKey === opt.key }"
              @click="sortKey = opt.key"
            >{{ opt.label }}</button>
          </div>
          <div class="quick-filters">
            <button type="button" class="q-chip" :class="{ active: filterOpenOnly }" @click="filterOpenOnly = !filterOpenOnly">
              营业中
            </button>
            <button type="button" class="q-chip" :class="{ active: filterFreeDelivery }" @click="filterFreeDelivery = !filterFreeDelivery">
              免配送费
            </button>
            <button type="button" class="q-chip" :class="{ active: filterHighRated }" @click="filterHighRated = !filterHighRated">
              4.8分以上
            </button>
          </div>
        </div>

        <p v-if="feedError" data-testid="home-feed-note" class="feed-note">{{ feedError }}</p>

        <div v-if="displayedShops.length" class="shop-stream">
          <RouterLink
            v-for="shop in displayedShops"
            :key="shop.id"
            :to="`/shops/${shop.id}`"
            :data-testid="`home-shop-${shop.id}`"
            class="shop-card"
            :class="{ closed: shop.status !== 'OPEN' }"
          >
            <div class="shop-thumb-wrap">
              <img
                v-if="shop.imageUrl || demoShopPhoto(shop)"
                :src="shop.imageUrl || demoShopPhoto(shop)"
                class="shop-thumb"
                alt="店铺照片"
                :data-testid="`home-shop-image-${shop.id}`"
              />
              <div v-else class="shop-thumb" :style="{ background: shop.bg }">{{ shop.emoji }}</div>
              <span v-if="shop.meta.badge" class="thumb-badge">{{ shop.meta.badge }}</span>
            </div>

            <div class="shop-body">
              <div class="shop-line">
                <strong class="shop-name">{{ shop.shopName }}</strong>
                <span class="shop-status" :class="{ open: shop.status === 'OPEN' }">
                  {{ statusText(shop.status) }}
                </span>
              </div>

              <div class="shop-metrics">
                <span class="metric-rating">★ {{ shop.meta.rating.toFixed(1) }}</span>
                <span class="metric-muted">月售 {{ formatSales(shop.meta.monthlySales) }}</span>
                <span class="metric-eta">{{ shop.meta.deliveryMins }}分钟 · {{ shop.meta.distanceKm }}km</span>
              </div>

              <div class="shop-delivery">
                <span>起送 ¥{{ shop.meta.minOrder }}</span>
                <span v-if="shop.meta.deliveryFee === 0" class="free-fee">免配送费</span>
                <span v-else>配送 ¥{{ shop.meta.deliveryFee }}</span>
                <span>人均 ¥{{ shop.meta.perCapita }}</span>
                <span class="delivery-badge">{{ shop.meta.deliveryTag }}</span>
              </div>

              <p v-if="shop.notice" class="shop-notice">{{ shop.notice }}</p>
              <p v-if="shop.shopAddress" class="shop-address">{{ shop.shopAddress }}</p>

              <div class="shop-promos">
                <span v-for="promo in shop.meta.promos" :key="promo" class="promo-tag">{{ promo }}</span>
                <span class="enter">进店 ›</span>
              </div>
            </div>
          </RouterLink>
        </div>

        <p v-else-if="!feedError && !feedLoading" class="feed-note">
          当前筛选条件下暂无符合条件的店铺，可点击「重置筛选」查看全部门店。
        </p>

        <p v-if="feedLoading" class="feed-loading">加载中…</p>
      </section>
    </div>
  </div>
</template>

<style scoped>
.flash-home {
  display: grid;
  gap: 0.75rem;
}

/* 吸顶搜索框 */
.search-box {
  position: sticky;
  top: var(--brand-h, 3.6rem);
  z-index: 4;
  display: flex;
  align-items: center;
  gap: 0.65rem;
  padding: 0.35rem 0.38rem 0.35rem 1rem;
  background: #ffffff;
  border: 2px solid #ff6a00;
  border-radius: 999px;
  cursor: pointer;
  box-shadow: 0 4px 16px rgba(255, 85, 0, 0.1);
  transition: box-shadow 0.15s ease;
}
.search-box:hover {
  box-shadow: 0 6px 20px rgba(255, 85, 0, 0.18);
}
.search-icon {
  color: #ff5500;
  flex: 0 0 auto;
}
.search-placeholder {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--text-muted);
  font-size: 0.9rem;
}
.search-action {
  color: #fff;
  background: var(--brand-gradient);
  border-radius: 999px;
  padding: 0.5rem 1.25rem;
  font-size: 0.85rem;
  font-weight: 700;
  flex-shrink: 0;
}

.browse-block {
  height: var(--browse-h, auto);
  overflow: auto;
  scrollbar-width: thin;
  display: flex;
  flex-direction: column;
  gap: 1rem;
  padding-bottom: 0.75rem;
}

/* 热搜词条 */
.hot-strip {
  display: flex;
  align-items: center;
  gap: 0.45rem;
  flex-wrap: nowrap;
  overflow-x: auto;
  scrollbar-width: none;
  flex: 0 0 auto;
  padding: 0.1rem 0;
}
.hot-label {
  font-size: 0.74rem;
  font-weight: 700;
  color: #ff4500;
  background: #fff0e6;
  border-radius: 999px;
  padding: 0.18rem 0.55rem;
  flex-shrink: 0;
}
.hot-pill {
  border: 1px solid rgba(15, 23, 42, 0.06);
  background: #ffffff;
  color: var(--text-secondary);
  border-radius: 999px;
  padding: 0.22rem 0.7rem;
  font-size: 0.78rem;
  cursor: pointer;
  white-space: nowrap;
  flex-shrink: 0;
  transition: all 0.15s ease;
}
.hot-pill:hover {
  border-color: #ffb88c;
  color: #ff4500;
  background: #fff7f0;
}

/* 主视觉活动区 + 4 瓷片 */
.hero-stage {
  display: grid;
  grid-template-columns: minmax(0, 1.35fr) minmax(0, 1fr);
  gap: 0.75rem;
  flex: 0 0 auto;
}
.flash-hero {
  position: relative;
  isolation: isolate;
  display: flex;
  align-items: flex-end;
  min-height: 11.5rem;
  overflow: hidden;
  border-radius: 18px;
  background: #2b1409;
  color: #fff;
  cursor: pointer;
  box-shadow: var(--shadow-card);
}
.hero-photo {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: center;
  z-index: -2;
  transition: transform 0.35s ease;
}
.flash-hero:hover .hero-photo {
  transform: scale(1.04);
}
.flash-hero::before {
  content: '';
  position: absolute;
  inset: 0;
  z-index: -1;
  background: linear-gradient(95deg, rgba(24, 10, 4, 0.9) 0%, rgba(28, 12, 5, 0.68) 52%, rgba(28, 12, 5, 0.15) 100%);
}
.hero-brand {
  padding: 1.25rem 1.4rem;
  display: flex;
  flex-direction: column;
  gap: 0.45rem;
}
.hero-eyebrow {
  display: inline-flex;
  align-self: flex-start;
  background: #ffd100;
  color: #2b1700;
  font-size: 0.72rem;
  font-weight: 800;
  padding: 0.18rem 0.6rem;
  border-radius: 999px;
}
.hero-brand h2 {
  font-size: clamp(1.35rem, 2.8vw, 1.95rem);
  line-height: 1.18;
  margin: 0;
  color: #ffffff;
  letter-spacing: -0.025em;
}
.hero-brand p {
  margin: 0;
  font-size: 0.85rem;
  color: rgba(255, 246, 236, 0.92);
}
.hero-perks {
  display: flex;
  flex-wrap: wrap;
  gap: 0.45rem;
  margin-top: 0.2rem;
}
.hero-perks span {
  font-size: 0.72rem;
  font-weight: 600;
  padding: 0.18rem 0.55rem;
  border-radius: 6px;
  background: rgba(255, 255, 255, 0.16);
  backdrop-filter: blur(4px);
}

.promo-tiles {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.6rem;
}
.promo-tile {
  border: none;
  border-radius: 16px;
  padding: 0.85rem 0.9rem;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.45rem;
  text-align: left;
  cursor: pointer;
  box-shadow: var(--shadow-card);
  transition: transform 0.15s ease, box-shadow 0.15s ease;
}
.promo-tile:hover {
  transform: translateY(-2px);
  box-shadow: 0 8px 18px rgba(15, 23, 42, 0.08);
}
.tile-copy {
  display: flex;
  flex-direction: column;
  gap: 0.18rem;
  min-width: 0;
}
.tile-badge {
  align-self: flex-start;
  font-size: 0.65rem;
  font-weight: 800;
  padding: 0.08rem 0.42rem;
  border-radius: 6px;
  background: rgba(255, 255, 255, 0.72);
}
.tile-copy strong {
  font-size: 0.96rem;
  color: #1f2329;
}
.tile-copy small {
  font-size: 0.73rem;
  color: #555e6a;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.tile-arrow {
  font-size: 1.2rem;
  color: rgba(31, 35, 41, 0.4);
  flex-shrink: 0;
}
.hero-eyebrow,
.rec-ribbon,
.thumb-badge,
.recommend-title,
.section-title,
.shop-name,
.metric-rating,
.rec-rating {
  font-weight: 600;
}
.metric-rating,
.rec-rating,
.metric-muted,
.metric-eta,
.shop-delivery,
.rec-sales,
.rec-eta {
  font-family: var(--font-num);
  font-variant-numeric: tabular-nums;
}
.tone-orange { background: linear-gradient(135deg, #fff1e6 0%, #ffd8bd 100%); }
.tone-orange .tile-badge { color: #d93f00; }
.tone-gold { background: linear-gradient(135deg, #fffbe6 0%, #ffe994 100%); }
.tone-gold .tile-badge { color: #9c6500; }
.tone-blue { background: linear-gradient(135deg, #eef6ff 0%, #d4e8ff 100%); }
.tone-blue .tile-badge { color: #0058cc; }
.tone-purple { background: linear-gradient(135deg, #f6f0ff 0%, #e5d4ff 100%); }
.tone-purple .tile-badge { color: #6728c9; }

/* 金刚区 */
.channel-card {
  background: #ffffff;
  border-radius: 18px;
  padding: 0.7rem 0.65rem;
  border: 1px solid var(--border-soft);
  box-shadow: var(--shadow-card);
  flex: 0 0 auto;
}
.channel {
  display: flex;
  gap: 0.4rem;
  overflow: auto hidden;
  scrollbar-width: none;
}
.channel-chip {
  flex: 1 0 5.3rem;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 0.42rem;
  padding: 0.5rem 0.25rem;
  border: 1.5px solid transparent;
  border-radius: 14px;
  background: transparent;
  color: var(--text-primary);
  cursor: pointer;
  white-space: nowrap;
  font-weight: 600;
  font-size: 0.8rem;
  transition: all 0.15s ease;
}
.channel-chip:hover {
  background: #fff6f0;
}
.channel-chip.active {
  background: #fff2e8;
  border-color: #ff6a00;
  color: #e64500;
}
.chip-emoji {
  display: grid;
  place-items: center;
  width: 3.35rem;
  height: 3.35rem;
  overflow: hidden;
  border-radius: 50%;
  background: #f8f2ec;
  font-size: 1.55rem;
  box-shadow: 0 3px 10px rgba(0, 0, 0, 0.08);
}
.channel-chip.active .chip-emoji {
  box-shadow: 0 0 0 2px #ff5500;
}
.chip-emoji img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.chip-label {
  font-size: 0.79rem;
}

/* 区块标题 */
.recommend, .shop-feed {
  display: grid;
  gap: 0.75rem;
  min-width: 0;
  flex: 0 0 auto;
}
.section-head, .feed-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
}
.section-head-left {
  display: flex;
  align-items: center;
  gap: 0.55rem;
}
.recommend-title, .section-title {
  margin: 0;
  font-size: 1.2rem;
  font-weight: 800;
  letter-spacing: -0.02em;
  color: var(--text-primary);
}
.section-pill {
  font-size: 0.7rem;
  font-weight: 700;
  color: #b35900;
  background: #fff3cc;
  border-radius: 999px;
  padding: 0.15rem 0.55rem;
}
.shop-count {
  font-size: 0.76rem;
  color: var(--text-muted);
}
.section-more, .reset-btn {
  border: none;
  background: transparent;
  color: #ff5500;
  font-size: 0.82rem;
  font-weight: 600;
  cursor: pointer;
}

/* 猜你喜欢卡片 */
.recommend-row {
  display: flex;
  gap: 0.75rem;
  overflow: auto hidden;
  scrollbar-width: none;
  padding-bottom: 0.2rem;
}
.recommend-card {
  flex: 0 0 clamp(12.2rem, 23vw, 15.5rem);
  min-width: 0;
  display: flex;
  flex-direction: column;
  color: inherit;
  text-decoration: none;
  background: #ffffff;
  border: 1px solid var(--border-soft);
  border-radius: 16px;
  overflow: hidden;
  box-shadow: var(--shadow-card);
  transition: transform 0.15s ease, box-shadow 0.15s ease, border-color 0.15s ease;
}
.recommend-card:hover {
  transform: translateY(-2px);
  border-color: #ffc399;
  box-shadow: var(--shadow-card-hover);
}
.rec-media {
  position: relative;
  width: 100%;
  height: 7.4rem;
  overflow: hidden;
  background: #f5ede6;
}
.recommend-thumb {
  width: 100%;
  height: 100%;
  display: grid;
  place-items: center;
  object-fit: cover;
  font-size: 2.2rem;
}
.rec-ribbon {
  position: absolute;
  top: 0.45rem;
  left: 0.45rem;
  font-size: 0.66rem;
  font-weight: 800;
  background: linear-gradient(135deg, #ffd100, #ffb000);
  color: #2b1700;
  padding: 0.14rem 0.45rem;
  border-radius: 6px;
}
.rec-eta {
  position: absolute;
  right: 0.45rem;
  bottom: 0.45rem;
  font-size: 0.68rem;
  font-weight: 600;
  color: #fff;
  background: rgba(15, 23, 42, 0.72);
  padding: 0.12rem 0.45rem;
  border-radius: 999px;
}
.rec-body {
  padding: 0.65rem 0.75rem 0.75rem;
  display: flex;
  flex-direction: column;
  gap: 0.35rem;
}
.recommend-name {
  font-size: 0.94rem;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.rec-stats {
  display: flex;
  align-items: center;
  gap: 0.4rem;
  font-size: 0.74rem;
}
.rec-rating {
  color: #ff6a00;
  font-weight: 800;
}
.rec-sales {
  color: var(--text-muted);
}
.recommend-status {
  margin-left: auto;
  font-size: 0.68rem;
  color: var(--text-muted);
}
.recommend-status.open {
  color: #169c53;
  font-weight: 600;
}
.rec-tags {
  display: flex;
  gap: 0.3rem;
  flex-wrap: nowrap;
  overflow: hidden;
}

/* 排序 & 快捷筛选条 */
.filter-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.6rem;
  flex-wrap: wrap;
  background: #ffffff;
  border-radius: 14px;
  padding: 0.55rem 0.8rem;
  border: 1px solid var(--border-soft);
}
.sort-tabs {
  display: flex;
  align-items: center;
  gap: 0.25rem;
  flex-wrap: wrap;
}
.sort-tab {
  border: none;
  background: transparent;
  color: var(--text-secondary);
  font-size: 0.84rem;
  font-weight: 500;
  padding: 0.3rem 0.65rem;
  border-radius: 999px;
  cursor: pointer;
}
.sort-tab.active {
  background: #fff1e6;
  color: #ff4500;
  font-weight: 700;
}
.quick-filters {
  display: flex;
  align-items: center;
  gap: 0.4rem;
  flex-wrap: wrap;
}
.q-chip {
  border: 1px solid #e5e7eb;
  background: #f8f9fb;
  color: var(--text-secondary);
  border-radius: 999px;
  padding: 0.24rem 0.68rem;
  font-size: 0.76rem;
  cursor: pointer;
  transition: all 0.15s ease;
}
.q-chip.active {
  border-color: #ff6a00;
  background: #fff2e8;
  color: #e64500;
  font-weight: 700;
}

/* 美团/饿了么门店流卡片 */
.shop-stream {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.85rem;
}
.shop-card {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr);
  gap: 0.85rem;
  align-items: start;
  padding: 0.9rem;
  color: inherit;
  text-decoration: none;
  background: #ffffff;
  border: 1px solid var(--border-soft);
  border-radius: 16px;
  box-shadow: var(--shadow-card);
  transition: transform 0.15s ease, box-shadow 0.15s ease, border-color 0.15s ease;
}
.shop-card:hover {
  transform: translateY(-2px);
  border-color: #ffc399;
  box-shadow: var(--shadow-card-hover);
}
.shop-card.closed {
  opacity: 0.75;
}
.shop-thumb-wrap {
  position: relative;
  width: 6.4rem;
  height: 6.4rem;
  flex-shrink: 0;
}
.shop-thumb {
  width: 100%;
  height: 100%;
  display: grid;
  place-items: center;
  object-fit: cover;
  font-size: 2.3rem;
  background: #f5ede6;
  border-radius: 12px;
}
.thumb-badge {
  position: absolute;
  top: 0;
  left: 0;
  font-size: 0.64rem;
  font-weight: 800;
  background: linear-gradient(135deg, #ffd100, #ffae00);
  color: #2b1700;
  padding: 0.12rem 0.42rem;
  border-radius: 12px 0 8px 0;
}
.shop-body {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 0.3rem;
}
.shop-line {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.45rem;
}
.shop-name {
  font-size: 1.02rem;
  font-weight: 800;
  color: var(--text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.shop-status {
  flex-shrink: 0;
  font-size: 0.68rem;
  font-weight: 600;
  padding: 0.12rem 0.48rem;
  border-radius: 999px;
  background: #f1f2f5;
  color: var(--text-muted);
}
.shop-status.open {
  background: #e9f9ef;
  color: #169c53;
}
.shop-metrics {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  font-size: 0.78rem;
}
.metric-rating {
  color: #ff5500;
  font-weight: 800;
}
.metric-muted {
  color: var(--text-secondary);
}
.metric-eta {
  margin-left: auto;
  color: var(--text-muted);
  font-size: 0.75rem;
}
.shop-delivery {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 0.45rem;
  font-size: 0.75rem;
  color: var(--text-secondary);
}
.free-fee {
  color: #169c53;
  font-weight: 700;
}
.delivery-badge {
  margin-left: auto;
  font-size: 0.66rem;
  font-weight: 700;
  color: #0066e6;
  background: #ebf4ff;
  padding: 0.08rem 0.38rem;
  border-radius: 4px;
}
.shop-notice, .shop-address {
  margin: 0;
  color: var(--text-muted);
  font-size: 0.76rem;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.shop-promos {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 0.32rem;
  margin-top: 0.12rem;
}
.promo-tag {
  font-size: 0.68rem;
  font-weight: 600;
  color: #e63e00;
  background: #fff3ed;
  border: 1px solid #ffd0b8;
  border-radius: 5px;
  padding: 0.06rem 0.38rem;
  white-space: nowrap;
}
.enter {
  margin-left: auto;
  color: #ff5500;
  font-size: 0.78rem;
  font-weight: 700;
}
.feed-note, .feed-loading {
  margin: 0;
  padding: 1.2rem;
  text-align: center;
  background: #ffffff;
  border-radius: 14px;
  color: var(--text-secondary);
  font-size: 0.88rem;
}

@media (max-width: 900px) {
  .hero-stage {
    grid-template-columns: minmax(0, 1fr);
  }
  .shop-stream {
    grid-template-columns: minmax(0, 1fr);
  }
}
@media (max-width: 600px) {
  .flash-hero {
    min-height: 9.5rem;
  }
  .shop-thumb-wrap {
    width: 5.4rem;
    height: 5.4rem;
  }
  .channel-chip {
    flex-basis: 4.5rem;
  }
}
</style>
