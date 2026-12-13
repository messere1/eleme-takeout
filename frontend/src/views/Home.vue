<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { listRecommendedShops, listShops } from '@/api/shop'
import { listBusinessCategories } from '@/api/merchant'
import { categoryPhoto, demoShopPhoto, foodPhoto } from '@/utils/foodPhotos'

const router = useRouter()

function goSearch() {
  router.push('/search')
}

const EMOJI = ['🥞', '🌶️', '🧋', '🍣', '🍢', '🍞', '🍔', '🥡']
const BG = ['#fff1e8', '#fff0f0', '#f4f1ff', '#eef8ff', '#fff7ed', '#fdeef7']

const shops = ref([])
const feedError = ref('')

// 短标签只给不与其它品类重名的用；奶茶甜品/甜品烘焙、中式快餐/快餐便当这类
// 名字相近的品类保留全名，否则两个 chip 会显示成同一个词。
const CATEGORY_META = { 快餐便当:['🍜','快餐'],奶茶饮品:['🧋','奶茶'],小吃炸物:['🥡','小吃'],汉堡披萨:['🍔','汉堡'],日韩料理:['🍣','日料'],烧烤夜宵:['🍢','烧烤'],甜品烘焙:['🍰','甜品'],健康轻食:['🥗','轻食'],中式快餐:['🍚','中式快餐'],西式简餐:['🍝','西式简餐'],奶茶甜品:['🍮','奶茶甜品'],地方菜系:['🥘','地方菜系'] }
const categories = ref([])
const activeCategoryId = ref(null)

function decorate(shop, index) {
  return {
    ...shop,
    emoji: shop.emoji || EMOJI[index % EMOJI.length],
    bg: shop.bg || BG[index % BG.length],
  }
}

function statusText(status) {
  return { OPEN: '营业中', CLOSED: '休息中', TEMP_CLOSED: '临时闭店' }[status] || status
}

const currentPage = ref(1)
const totalPages = ref(1)
const feedLoading = ref(false)
let latestLoadId = 0

const recommended = ref([])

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

async function selectCategory(id) { activeCategoryId.value = activeCategoryId.value === id ? null : id; await load(1,false,activeCategoryId.value) }

const brandHeight = ref(56) // 动态测量品牌栏高度
const browseHeight = ref(0) // 店铺区可视高度：视口扣掉顶栏、吸顶搜索框和底栏
const searchBox = ref(null)
const browseBlock = ref(null)

// 店铺区高度按真实测量值算，不再写死 rem：写死会在字号/缩放/安全区变化时
// 比可用空间高出一截，底部被固定 Tab 挡住，最后一张卡片滚不出来。
function measureShell() {
  const bar = document.querySelector('.brand-bar')
  if (bar) brandHeight.value = bar.offsetHeight
  const tabbar = document.querySelector('.tabbar')
  const searchHeight = searchBox.value ? searchBox.value.offsetHeight : 0
  const reserved =
    brandHeight.value + searchHeight + (tabbar ? tabbar.offsetHeight : 0) + 12 // 12 = 店铺区与搜索框的间距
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
  // 搜索框吸到品牌栏下方
  return box.getBoundingClientRect().top <= brandHeight.value + 2
}

function relayScroll(delta) {
  const block = browseBlock.value
  if (!block || delta === 0) return false
  if (!searchStuck()) return false // 搜索框未触顶：整页滚动

  const canDown = block.scrollTop + block.clientHeight < block.scrollHeight - 1
  const canUp = block.scrollTop > 0

  if (delta > 0) {
    // 往下：列表还能滚就滚列表，到底了才交回整页
    if (!canDown) return false
    block.scrollTop += delta
    maybeLoadMore()
  } else {
    // 往上：列表没到顶就滚列表，到顶了才交回整页
    if (!canUp) return false
    block.scrollTop += delta
  }
  return true
}

function onWindowWheel(event) {
  // 列表吃掉这次滚动后必须拦掉默认行为：否则整页会跟着一起滚，店铺区被顶到
  // 吸顶搜索框下面，表现为滚动错位、顶部/底部被截断。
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

// 鼠标在品类条上滚动时转成横向滚动；滚到两端就把这次滚动交回页面。
// 必须 stopPropagation：否则 window 上的 onWindowWheel 还会再滚一次店铺区。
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
  listBusinessCategories().then(items=>{categories.value=(items||[]).map(c=>{const meta=CATEGORY_META[c.name]||['🍽️',c.name.slice(0,4)];return {...c,emoji:meta[0],displayName:meta[1]}})}).catch(()=>{categories.value=[]})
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
    <section class="flash-hero">
      <img class="hero-photo" :src="foodPhoto('hero')" alt="" fetchpriority="high" />
      <div class="hero-brand">
        <div>
          <h2>今天吃什么？</h2>
          <p>发现店铺，挑选想吃的菜。</p>
        </div>
      </div>
    </section>

    <div
      ref="searchBox"
      class="search-box"
      data-testid="home-search-entry"
      role="button"
      tabindex="0"
      @click="goSearch"
      @keyup.enter="goSearch"
    >
      <svg class="search-icon" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true"><circle cx="10.5" cy="10.5" r="6.5"/><path d="m15.5 15.5 4 4"/></svg>
      <span class="search-placeholder">搜索店铺或菜品</span>
      <span class="search-action" aria-hidden="true">搜索</span>
    </div>

    <div ref="browseBlock" class="browse-block" @scroll.passive="maybeLoadMore">
      <section class="channel" data-testid="home-channel" @wheel="onChannelWheel">
        <button v-for="item in categories" :key="item.id" class="channel-chip" :class="{ active: activeCategoryId === item.id }" :data-testid="`home-category-${item.id}`" @click="selectCategory(item.id)">
          <span class="chip-emoji" aria-hidden="true">
            <img v-if="categoryPhoto(item.name)" :src="categoryPhoto(item.name)" alt="" loading="lazy" />
            <template v-else>{{ item.emoji }}</template>
          </span>
          <span>{{ item.displayName }}</span>
        </button>
      </section>

      <section v-if="recommended.length" class="recommend" data-testid="home-recommend">
        <h2 class="recommend-title">猜你喜欢</h2>
        <div class="recommend-row" @wheel="onChannelWheel">
          <RouterLink
            v-for="shop in recommended"
            :key="shop.id"
            :to="`/shops/${shop.id}`"
            :data-testid="`home-recommend-${shop.id}`"
            class="recommend-card"
          >
            <img
              v-if="shop.imageUrl || demoShopPhoto(shop)"
              :src="shop.imageUrl || demoShopPhoto(shop)"
              class="recommend-thumb"
              alt="店铺照片"
              :data-testid="`home-recommend-image-${shop.id}`"
            />
            <div v-else class="recommend-thumb" :style="{ background: shop.bg }">{{ shop.emoji }}</div>
            <strong class="recommend-name">{{ shop.shopName }}</strong>
            <span class="recommend-status" :class="{ open: shop.status === 'OPEN' }">{{ statusText(shop.status) }}</span>
          </RouterLink>
        </div>
      </section>

      <section class="shop-feed">
        <h2 class="section-title">{{ categories.find(item => item.id === activeCategoryId)?.name || '全部店铺' }}</h2>
        <p v-if="feedError" data-testid="home-feed-note" class="feed-note">{{ feedError }}</p>

        <div class="shop-stream">
          <RouterLink
            v-for="shop in shops"
            :key="shop.id"
            :to="`/shops/${shop.id}`"
            :data-testid="`home-shop-${shop.id}`"
            class="shop-card"
          >
            <img
              v-if="shop.imageUrl || demoShopPhoto(shop)"
              :src="shop.imageUrl || demoShopPhoto(shop)"
              class="shop-thumb"
              alt="店铺照片"
              :data-testid="`home-shop-image-${shop.id}`"
            />
            <div v-else class="shop-thumb" :style="{ background: shop.bg }">{{ shop.emoji }}</div>
            <div class="shop-body">
              <div class="shop-line">
                <strong>{{ shop.shopName }}</strong>
                <span
                  class="shop-status"
                  :class="{ open: shop.status === 'OPEN' }"
                >{{ statusText(shop.status) }}</span>
              </div>
              <p class="shop-notice">{{ shop.notice }}</p>
              <p v-if="shop.shopAddress" class="shop-address">{{ shop.shopAddress }}</p>
            </div>
            <span class="enter">进店 ›</span>
          </RouterLink>
        </div>

        <p v-if="feedLoading" class="feed-loading">加载中…</p>
      </section>
    </div>

  </div>
</template>

<style scoped>
.flash-home { display: grid; gap: 1rem; }
.flash-hero { position: relative; isolation: isolate; display: flex; align-items: center; min-height: clamp(10rem, 21vw, 16rem); overflow: hidden; border-radius: 1.5rem; background: #342016; color: white; }
.hero-photo { position: absolute; inset: 0; width: 100%; height: 100%; object-fit: cover; object-position: center 54%; z-index: -2; }
.flash-hero::before { content: ''; position: absolute; inset: 0; z-index: -1; background: linear-gradient(90deg, #25160ef5, #27170f9c 42%, #27170f15); }
.hero-brand { padding: clamp(1.25rem, 5vw, 4rem); }
.hero-brand h2 { font-size: clamp(2rem, 5vw, 4.1rem); line-height: 1.12; margin: 0 0 .6rem; letter-spacing: -.035em; }
.hero-brand p { margin: 0; font-size: clamp(.9rem, 2vw, 1.1rem); color: #fff4e9; }
.search-box { position: sticky; top: var(--brand-h, 3.6rem); z-index: 4; display: flex; align-items: center; gap: .7rem; padding: .45rem .5rem .45rem 1rem; background: #fff; border: 1px solid #eaded5; border-radius: 1rem; cursor: pointer; }
.search-box:focus-visible { outline: 2px solid var(--el-color-primary); outline-offset: 2px; }
.search-icon { color: #a74623; flex: 0 0 auto; }
.search-placeholder { flex: 1; color: #675e58; font-size: .95rem; }
.search-action { color: white; background: #b7421e; border-radius: .72rem; padding: .6rem 1.15rem; font-size: .85rem; font-weight: 700; }
.browse-block { height: var(--browse-h, auto); overflow: auto; scrollbar-width: thin; display: flex; flex-direction: column; gap: 1.25rem; }
.channel, .recommend-row { display: flex; flex: 0 0 auto; gap: .75rem; overflow: auto hidden; scrollbar-width: none; }
.channel { padding: .65rem; background: #fff; border: 1px solid #eee3da; border-radius: 1rem; }
.channel-chip { flex: 1 0 5rem; display: grid; justify-items: center; gap: .45rem; padding: .6rem .25rem; border: 1px solid transparent; border-radius: .9rem; background: transparent; color: #48362c; cursor: pointer; white-space: nowrap; font-weight: 650; }
.channel-chip:hover, .channel-chip.active { background: #fff2e6; }
.channel-chip.active { border-color: #edac8f; color: #9c3419; }
.chip-emoji { display: grid; place-items: center; width: 3.2rem; height: 3.2rem; overflow: hidden; border-radius: 50%; background: #f8ede4; font-size: 1.55rem; }
.chip-emoji img { width: 100%; height: 100%; object-fit: cover; }
.recommend, .shop-feed { display: grid; gap: .65rem; min-width: 0; flex: 0 0 auto; }
.recommend-title, .section-title { margin: 0; font-size: 1.3rem; letter-spacing: -.02em; }
.recommend-card, .shop-card { color: inherit; text-decoration: none; background: #fff; border: 1px solid #eee3da; border-radius: 1rem; overflow: hidden; }
.recommend-card:hover, .shop-card:hover { border-color: #d89679; }
.recommend-card { display: grid; gap: .35rem; flex: 0 0 clamp(10rem, 24vw, 17rem); min-width: 0; padding-bottom: .65rem; }
.recommend-thumb { width: 100%; height: clamp(5rem, 11vw, 9rem); }
.recommend-name, .recommend-status { margin-inline: .7rem; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.recommend-status { font-size: .75rem; color: #6e655d; }
.recommend-status.open { color: #27744f; }
.shop-stream { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: .8rem; }
.shop-card { display: grid; grid-template-columns: auto minmax(0, 1fr); gap: .55rem .85rem; align-items: center; padding: .75rem; }
.shop-thumb, .recommend-thumb { display: grid; place-items: center; object-fit: cover; font-size: 2rem; background: #f3e6da; }
.shop-thumb { grid-row: span 2; width: clamp(4.25rem, 14vw, 7rem); aspect-ratio: 1; border-radius: .7rem; }
.shop-line { display: flex; gap: .35rem .6rem; flex-wrap: wrap; align-items: center; }
.shop-line strong { min-width: 0; overflow-wrap: anywhere; }
.shop-status { font-size: .72rem; padding: .14rem .5rem; border-radius: 1rem; background: #efeeec; color: #594e46; }
.shop-status.open { background: #e9f4ec; color: #246a3e; }
.shop-notice, .shop-address { margin: .3rem 0 0; color: #6e655d; font-size: .82rem; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.enter { color: #a23a1d; font-size: .8rem; font-weight: 700; }
.feed-note, .feed-loading { margin: 0; padding: 1rem; background: #fff; border-radius: .8rem; color: #66584e; }
@media (max-width: 680px) { .shop-stream { grid-template-columns: minmax(0, 1fr); } .flash-home { gap: .75rem; } .channel-chip { flex-basis: 4.5rem; } }
</style>
