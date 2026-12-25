<script setup>
import { nextTick, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import HomeCategoryStrip from '@/components/home/HomeCategoryStrip.vue'
import HomeFilterBar from '@/components/home/HomeFilterBar.vue'
import HomeHero from '@/components/home/HomeHero.vue'
import HomeRecommendCard from '@/components/home/HomeRecommendCard.vue'
import HomeShopCard from '@/components/home/HomeShopCard.vue'
import NearbyShopsMap from '@/components/map/NearbyShopsMap.vue'
import { useScrollRelay } from '@/composables/useScrollRelay'
import { useShopFeed } from '@/composables/useShopFeed'
import { scrollHorizontallyOnWheel } from '@/utils/scroll'

const router = useRouter()
const showNearbyMap = ref(false)
const campusBarRef = ref(null)

async function toggleNearbyMap() {
  showNearbyMap.value = !showNearbyMap.value
  if (showNearbyMap.value) {
    await nextTick()
    campusBarRef.value?.scrollIntoView?.({ behavior: 'smooth', block: 'start' })
  }
}

function goSearch(q) {
  if (typeof q === 'string' && q.trim()) {
    router.push({ path: '/search', query: { q: q.trim() } })
    return
  }
  router.push('/search')
}

function handleTileClick(tile) {
  if (tile.query) {
    goSearch(tile.query)
    return
  }
  if (tile.to) router.push(tile.to)
}

const {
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
} = useShopFeed()

const { searchBox, browseBlock, shellStyle, maybeLoadMore } = useScrollRelay({
  currentPage,
  totalPages,
  loadMore: (page) => load(page, true),
})

onMounted(() => {
  load(1)
  loadRecommended()
  loadCategories()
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
      <HomeHero @search="goSearch" @open-tile="handleTileClick" />

      <div ref="campusBarRef" class="campus-map-wrap">
        <div class="campus-bar">
          <div class="campus-stats">
            <span class="c-stat"><strong>26</strong> 家校园严选门店</span>
            <span class="c-sep" aria-hidden="true">·</span>
            <span class="c-stat"><strong>200+</strong> 道现做热食</span>
            <span class="c-sep" aria-hidden="true">·</span>
            <span class="c-stat"><strong>高德实景</strong> 骑手实时追踪</span>
          </div>
          <button
            type="button"
            class="campus-map-cta"
            @click="toggleNearbyMap()"
          >
            <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" aria-hidden="true"><path d="M20 10c0 6-8 12-8 12s-8-6-8-12a8 8 0 0 1 16 0Z"/><circle cx="12" cy="10" r="3"/></svg>
            {{ showNearbyMap ? '收起高德地图' : '高德地图找附近好店' }}
          </button>
        </div>

        <NearbyShopsMap v-if="showNearbyMap" />
      </div>

      <section v-if="recommended.length" class="recommend" data-testid="home-recommend">
        <div class="section-head">
          <div class="section-head-left">
            <h2 class="recommend-title">猜你喜欢</h2>
            <span class="section-pill">口碑推荐</span>
          </div>
          <button type="button" class="section-more" @click="goSearch()">全部店铺 ›</button>
        </div>
        <div class="recommend-row" @wheel="scrollHorizontallyOnWheel">
          <HomeRecommendCard v-for="shop in recommended" :key="shop.id" :shop="shop" />
        </div>
      </section>

      <HomeCategoryStrip
        :categories="categories"
        :active-category-id="activeCategoryId"
        @select="selectCategory"
      />

      <section class="shop-feed">
        <div class="feed-head">
          <div class="section-head-left">
            <h2 class="section-title">{{ activeCategoryName }}</h2>
            <span v-if="displayedShops.length" class="shop-count">共 {{ displayedShops.length }} 家</span>
          </div>
          <div class="feed-head-actions">
            <button
              type="button"
              class="map-toggle-btn"
              :class="{ active: showNearbyMap }"
              data-testid="home-map-toggle"
              @click="toggleNearbyMap()"
            >{{ showNearbyMap ? '收起地图' : '地图找店' }}</button>
            <button v-if="hasActiveFilters" type="button" class="reset-btn" @click="resetAllFilters">重置筛选</button>
          </div>
        </div>

        <HomeFilterBar
          v-model:sort-key="sortKey"
          :open-only="filterOpenOnly"
          :free-delivery="filterFreeDelivery"
          :high-rated="filterHighRated"
          @toggle="toggleFilter"
        />

        <p v-if="feedError" data-testid="home-feed-note" class="feed-note">{{ feedError }}</p>

        <div v-if="displayedShops.length" class="shop-stream">
          <HomeShopCard v-for="shop in displayedShops" :key="shop.id" :shop="shop" />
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
  grid-template-columns: minmax(0, 1fr);
  gap: 0.7rem;
  min-width: 0;
  max-width: 100%;
}

/* 吸顶搜索框 */
.search-box {
  position: sticky;
  top: var(--brand-h, 3.6rem);
  z-index: 4;
  width: 100%;
  min-width: 0;
  display: flex;
  align-items: center;
  gap: 0.55rem;
  padding: 0.32rem 0.35rem 0.32rem 0.9rem;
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
  overflow-y: auto;
  overflow-x: hidden;
  scrollbar-width: thin;
  display: flex;
  flex-direction: column;
  gap: 0.9rem;
  min-width: 0;
  max-width: 100%;
  padding-bottom: 0.75rem;
}

/* 区块标题 */
.recommend,
.shop-feed {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 0.75rem;
  min-width: 0;
  max-width: 100%;
  flex: 0 0 auto;
}
.section-head,
.feed-head {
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
.recommend-title,
.section-title {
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
.section-more,
.reset-btn {
  border: none;
  background: transparent;
  color: #ff5500;
  font-size: 0.82rem;
  font-weight: 600;
  cursor: pointer;
}
.feed-head-actions {
  display: flex;
  align-items: center;
  gap: 0.5rem;
}
.map-toggle-btn {
  border: 1px solid #ff6a00;
  background: #fff5ee;
  color: #e34d1c;
  border-radius: 999px;
  padding: 0.28rem 0.78rem;
  font-size: 0.8rem;
  font-weight: 600;
  cursor: pointer;
}
.map-toggle-btn.active {
  background: #ff5a1f;
  color: #ffffff;
}
.campus-map-wrap {
  flex: 0 0 auto;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  gap: 0.45rem;
  scroll-margin-top: calc(var(--brand-h, 4.2rem) + 3.4rem);
}
.campus-bar {
  flex: 0 0 auto;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  flex-wrap: wrap;
  padding: 0.65rem 1rem;
  border-radius: 14px;
  background: linear-gradient(90deg, #ffffff 0%, #fff8f3 100%);
  border: 1px solid rgba(255, 85, 0, 0.14);
  box-shadow: var(--shadow-card);
}
.campus-stats {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  flex-wrap: wrap;
  font-size: 0.82rem;
  color: var(--text-secondary);
}
.c-stat strong {
  color: #e64500;
  font-family: var(--font-num);
  font-weight: 700;
}
.c-sep {
  color: #d1d5db;
}
.campus-map-cta {
  display: inline-flex;
  align-items: center;
  gap: 0.35rem;
  border: 0;
  border-radius: 999px;
  padding: 0.36rem 0.92rem;
  background: var(--brand-gradient);
  color: #ffffff;
  font-size: 0.8rem;
  font-weight: 600;
  cursor: pointer;
  box-shadow: 0 4px 12px rgba(255, 85, 0, 0.22);
  transition: transform 0.15s ease, opacity 0.15s ease;
}
.campus-map-cta:hover {
  transform: translateY(-1px);
  opacity: 0.95;
}

/* 猜你喜欢卷轴 */
.recommend-row {
  display: flex;
  gap: 0.75rem;
  overflow: auto hidden;
  scrollbar-width: none;
  padding-bottom: 0.2rem;
}

/* 门店流 */
.shop-stream {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.85rem;
}
.feed-note,
.feed-loading {
  margin: 0;
  padding: 1.2rem;
  text-align: center;
  background: #ffffff;
  border-radius: 14px;
  color: var(--text-secondary);
  font-size: 0.88rem;
}
@media (max-width: 900px) {
  .shop-stream {
    grid-template-columns: minmax(0, 1fr);
  }
}
@media (max-width: 768px) {
  .browse-block {
    height: auto;
    overflow: visible;
    gap: 0.75rem;
    padding-bottom: 0.5rem;
  }
  .search-box {
    top: calc(var(--brand-h, 5.2rem) + 0.25rem);
  }
}
@media (max-width: 640px) {
  .search-placeholder { font-size: 0.82rem; }
  .search-action { padding: 0.42rem 0.95rem; font-size: 0.8rem; }
  .recommend-title, .section-title { font-size: 1.06rem; font-weight: 600; }
  .shop-stream { gap: 0.65rem; }
}
</style>
