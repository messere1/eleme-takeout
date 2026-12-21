<script setup>
import { useRoute, useRouter } from 'vue-router'
import { demoShopPhoto } from '@/utils/foodPhotos'
import { formatSales } from '@/utils/shopMeta'
import { SEARCH_HOT } from '@/domain/storefront'
import { useSearchHistory } from '@/composables/useSearchHistory'
import { useShopSearch } from '@/composables/useShopSearch'

const route = useRoute()
const router = useRouter()
const HOT = SEARCH_HOT

// 搜索历史与搜索请求分别封装在独立 composable 中，视图只负责渲染与绑定事件。
const { history, saveHistory, clearHistory } = useSearchHistory()
const { keyword, results, searched, searching, message, localOnly, search, pickHot } = useShopSearch({
  route,
  router,
  onFound: saveHistory,
})
</script>

<template>
  <section class="search-page">
    <div class="search-bar">
      <button class="back" type="button" aria-label="返回" @click="router.back()">←</button>
      <input
        v-model="keyword"
        class="search-input"
        type="search"
        data-testid="search-input"
        placeholder="搜索店铺 / 经营类别 / 菜品"
        @keyup.enter="search()"
      />
      <button class="search-btn" data-testid="search-submit" @click="search()">搜索</button>
    </div>

    <p v-if="message" data-testid="search-message" class="search-message">{{ message }}</p>

    <template v-if="!searched">
      <section v-if="history.length" class="search-card">
        <div class="card-head">
          <h3 class="block-title">历史搜索</h3>
          <button type="button" class="clear-history" @click="clearHistory">清空</button>
        </div>
        <div class="hot-tags">
          <button
            v-for="word in history"
            :key="word"
            type="button"
            class="history-tag"
            @click="pickHot(word)"
          >{{ word }}</button>
        </div>
      </section>

      <section class="search-card">
        <h3 class="block-title">热门搜索</h3>
        <div class="hot-tags">
          <button
            v-for="item in HOT"
            :key="item.word"
            type="button"
            class="hot-tag"
            :class="{ flame: item.hot }"
            @click="pickHot(item.word)"
          >{{ item.word }}</button>
        </div>
      </section>
    </template>

    <template v-else>
      <p v-if="localOnly" data-testid="search-local-note" class="local-note">
        当前仅按店铺名匹配（经营类别 / 菜品搜索待后端接口）
      </p>
      <p v-if="searching" class="search-empty">搜索中…</p>
      <ul v-else-if="results.length" class="result-list">
        <li
          v-for="shop in results"
          :key="shop.id"
          :data-testid="`search-result-${shop.id}`"
          class="result-card"
          @click="router.push({ path: `/shops/${shop.id}`, query: { from: 'search', q: keyword } })"
        >
          <img
            v-if="shop.imageUrl || demoShopPhoto(shop)"
            class="result-thumb"
            :src="shop.imageUrl || demoShopPhoto(shop)"
            alt=""
            loading="lazy"
          />
          <div v-else class="result-thumb" aria-hidden="true">🏪</div>
          <div class="result-body">
            <div class="result-top">
              <strong>{{ shop.shopName }}</strong>
              <span class="result-rating">★ {{ shop.meta.rating.toFixed(1) }}</span>
              <span class="result-sales">月售 {{ formatSales(shop.meta.monthlySales) }}</span>
            </div>
            <div class="result-meta">
              <span>起送 ¥{{ shop.meta.minOrder }}</span>
              <span>{{ shop.meta.deliveryFee === 0 ? '免配送费' : `配送 ¥${shop.meta.deliveryFee}` }}</span>
              <span>{{ shop.meta.deliveryMins }}分钟</span>
            </div>
            <span class="result-notice">{{ shop.notice || '暂无公告' }}</span>
            <div class="result-promos">
              <span v-for="p in shop.meta.promos.slice(0, 3)" :key="p" class="promo-tag">{{ p }}</span>
            </div>
          </div>
          <span class="result-enter">进店 ›</span>
        </li>
      </ul>
      <div v-else data-testid="search-empty" class="search-empty">
        <p>没有找到相关店铺</p>
        <button type="button" class="retry-btn" @click="searched = false; keyword = ''">换个关键词试试</button>
      </div>
    </template>
  </section>
</template>

<style scoped>
.search-page {
  max-width: 52rem;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 0.9rem;
}
.search-bar {
  position: sticky;
  top: 0.2rem;
  z-index: 5;
  display: flex;
  align-items: center;
  gap: 0.5rem;
  background: #ffffff;
  border: 2px solid #ff6a00;
  border-radius: 999px;
  padding: 0.35rem 0.4rem 0.35rem 0.85rem;
  box-shadow: 0 4px 16px rgba(255, 85, 0, 0.1);
}
.back {
  border: none;
  background: transparent;
  font-size: 1.15rem;
  cursor: pointer;
  color: var(--text-secondary);
}
.search-input {
  flex: 1;
  border: none;
  outline: none;
  background: transparent;
  font-size: 0.95rem;
  color: var(--text-primary);
}
.search-btn {
  border: none;
  background: var(--brand-gradient);
  color: #ffffff;
  font-weight: 700;
  border-radius: 999px;
  padding: 0.46rem 1.15rem;
  cursor: pointer;
}
.search-message {
  margin: 0;
  color: #e64500;
  font-size: 0.88rem;
  padding-left: 0.5rem;
}
.search-card {
  background: #ffffff;
  border-radius: 16px;
  padding: 1rem 1.1rem;
  border: 1px solid var(--border-soft);
  box-shadow: var(--shadow-card);
  display: flex;
  flex-direction: column;
  gap: 0.7rem;
}
.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.clear-history {
  border: none;
  background: transparent;
  color: var(--text-muted);
  font-size: 0.8rem;
  cursor: pointer;
}
.block-title {
  margin: 0;
  font-size: 0.95rem;
  font-weight: 700;
}
.hot-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
}
.hot-tag, .history-tag {
  border: 1px solid #eceef2;
  background: #f7f8fa;
  color: var(--text-secondary);
  border-radius: 999px;
  padding: 0.34rem 0.85rem;
  cursor: pointer;
  font-size: 0.84rem;
}
.hot-tag.flame {
  border-color: #ffd0b8;
  background: #fff3eb;
  color: #e64500;
  font-weight: 600;
}
.hot-tag:hover, .history-tag:hover {
  border-color: #ff8533;
  color: #ff4500;
}
.result-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
}
.result-card {
  display: flex;
  align-items: center;
  gap: 0.9rem;
  background: #ffffff;
  border: 1px solid var(--border-soft);
  border-radius: 16px;
  padding: 0.9rem 1rem;
  box-shadow: var(--shadow-card);
  cursor: pointer;
  transition: transform 0.14s ease, box-shadow 0.14s ease;
}
.result-card:hover {
  transform: translateY(-2px);
  box-shadow: var(--shadow-card-hover);
}
.result-thumb {
  flex-shrink: 0;
  width: 5.2rem;
  height: 5.2rem;
  border-radius: 12px;
  background: #fff4ec;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 1.9rem;
  object-fit: cover;
}
.result-body {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
}
.result-top {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  flex-wrap: wrap;
}
.result-top strong {
  font-size: 1rem;
}
.result-rating {
  color: #ff5500;
  font-family: var(--font-num);
  font-variant-numeric: tabular-nums;
  font-weight: 600;
  font-size: 0.82rem;
}
.result-sales, .result-meta {
  font-family: var(--font-num);
  font-variant-numeric: tabular-nums;
}
.result-sales {
  color: var(--text-muted);
  font-size: 0.76rem;
}
.result-meta {
  display: flex;
  gap: 0.6rem;
  font-size: 0.76rem;
  color: var(--text-secondary);
}
.result-notice {
  color: var(--text-muted);
  font-size: 0.78rem;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.result-promos {
  display: flex;
  gap: 0.3rem;
  flex-wrap: wrap;
  margin-top: 0.1rem;
}
.promo-tag {
  font-size: 0.68rem;
  font-weight: 600;
  color: #e63e00;
  background: #fff3ed;
  border: 1px solid #ffd0b8;
  border-radius: 5px;
  padding: 0.05rem 0.36rem;
}
.result-enter {
  color: #ff5500;
  font-weight: 700;
  font-size: 0.84rem;
  flex-shrink: 0;
}
.local-note {
  margin: 0;
  color: var(--text-muted);
  font-size: 0.82rem;
}
.search-empty {
  text-align: center;
  color: var(--text-muted);
  padding: 2.5rem 1rem;
  background: #ffffff;
  border-radius: 16px;
}
.retry-btn {
  margin-top: 0.5rem;
  border: 1px solid #ffd0b8;
  background: #fff4ec;
  color: #ff4500;
  border-radius: 999px;
  padding: 0.4rem 1rem;
  font-weight: 600;
  cursor: pointer;
}
@media (max-width: 600px) {
  .search-bar { padding: 0.28rem 0.32rem 0.28rem 0.7rem; }
  .search-btn { padding: 0.4rem 0.9rem; font-size: 0.82rem; }
  .result-card { gap: 0.68rem; padding: 0.72rem 0.75rem; border-radius: 13px; }
  .result-thumb { width: 4.3rem; height: 4.3rem; border-radius: 10px; }
  .result-enter { display: none; }
}
</style>
