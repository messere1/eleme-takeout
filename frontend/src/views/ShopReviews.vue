<script setup>
// 店铺评价页：评分概览 + 星级分布筛选 + 评价列表（含商家回复）。
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { describeError } from '@/api/v2/client'
import { getShopReviews } from '@/api/v2/reviews'
import { formatDateTime } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const shopId = computed(() => String(route.params.id))

const summary = ref(null)
const items = ref([])
const score = ref(0)
const page = ref(1)
const totalPages = ref(1)
const loading = ref(true)
const loadingMore = ref(false)
const error = ref('')

const avgText = computed(() => (summary.value?.avgScore ?? 0).toFixed(1))

function stars(scoreValue) {
  return '★★★★★'.slice(0, scoreValue) + '☆☆☆☆☆'.slice(scoreValue)
}

function initial(name) {
  return String(name || '客').slice(0, 1)
}

function percent(count) {
  const total = summary.value?.total || 0
  return total ? Math.round((count / total) * 100) : 0
}

async function load(targetPage = 1) {
  if (targetPage === 1) loading.value = true
  else loadingMore.value = true
  error.value = ''
  try {
    const data = await getShopReviews(shopId.value, {
      page: targetPage,
      size: 10,
      score: score.value || undefined,
    })
    summary.value = data?.summary || null
    const list = data?.items || []
    items.value = targetPage === 1 ? list : [...items.value, ...list]
    page.value = data?.page || targetPage
    totalPages.value = data?.totalPages || 1
  } catch (e) {
    error.value = describeError(e)
  } finally {
    loading.value = false
    loadingMore.value = false
  }
}

async function filterBy(scoreValue) {
  score.value = scoreValue
  await load(1)
}

onMounted(() => load(1))
</script>

<template>
  <section class="reviews-page">
    <button class="back" data-testid="reviews-back" @click="router.push(`/shops/${shopId}`)">← 返回店铺</button>
    <h2>店铺评价</h2>

    <p v-if="loading" class="muted">评价加载中…</p>
    <p v-else-if="error" class="error" data-testid="reviews-error">{{ error }}</p>

    <template v-else>
      <div v-if="summary" class="summary">
        <div class="avg">
          <strong data-testid="reviews-avg">{{ avgText }}</strong>
          <span class="avg-stars">{{ stars(Math.round(summary.avgScore)) }}</span>
          <span class="avg-total">共 {{ summary.total }} 条<span v-if="summary.repliedCount != null"> · 商家已回复 {{ summary.repliedCount }} 条</span></span>
        </div>
        <div v-if="summary.counts" class="bars">
          <button
            v-for="n in [5, 4, 3, 2, 1]"
            :key="n"
            class="bar-row"
            :class="{ active: score === n }"
            :data-testid="`reviews-filter-${n}`"
            @click="filterBy(score === n ? 0 : n)"
          >
            <span class="bar-label">{{ n }} 星</span>
            <span class="bar-track"><span class="bar-fill" :style="{ width: `${percent(summary.counts?.[n] || 0)}%` }" /></span>
            <span class="bar-count">{{ summary.counts?.[n] || 0 }}</span>
          </button>
        </div>
      </div>

      <p v-if="!items.length" class="muted" data-testid="reviews-empty">
        {{ score ? `${score} 星暂无评价` : '还没有评价，成为第一个评价的人吧' }}
      </p>

      <article
        v-for="r in items"
        :key="r.reviewId"
        class="review"
        :data-testid="`review-${r.reviewId}`"
      >
        <header class="r-head">
          <span class="avatar">{{ initial(r.anonymous ? '匿' : r.userName) }}</span>
          <span class="who">
            <b>{{ r.anonymous ? '匿名用户' : r.userName }}</b>
            <span class="r-stars">{{ stars(r.score) }}</span>
          </span>
          <time class="r-time">{{ formatDateTime(r.createdAt) }}</time>
        </header>
        <p class="r-content">{{ r.content }}</p>
        <div v-if="r.images?.length" class="r-images">
          <img v-for="(url, i) in r.images" :key="url" :src="url" :alt="`评价图片${i + 1}`" />
        </div>
        <p v-if="r.tags?.length" class="r-tags">
          <span v-for="t in r.tags" :key="t">{{ t }}</span>
        </p>
        <div v-if="r.reply" class="reply" data-testid="review-reply">
          <b>商家回复：</b>{{ r.reply.content }}
        </div>
      </article>

      <button
        v-if="page < totalPages"
        class="more"
        :disabled="loadingMore"
        data-testid="reviews-more"
        @click="load(page + 1)"
      >{{ loadingMore ? '加载中…' : '加载更多评价' }}</button>
    </template>
  </section>
</template>

<style scoped>
.reviews-page {
  max-width: 44rem;
  margin: 1.2rem auto 2.4rem;
  display: flex;
  flex-direction: column;
  gap: 0.8rem;
}
.back {
  align-self: flex-start;
  border: 0;
  background: transparent;
  color: #888;
  cursor: pointer;
  padding: 0;
  font-size: 0.85rem;
}
.reviews-page h2 {
  margin: 0;
}
.summary {
  display: grid;
  grid-template-columns: 12rem 1fr;
  gap: 1.2rem;
  background: #fff;
  border-radius: 16px;
  padding: 1.1rem 1.3rem;
  box-shadow: 0 6px 20px rgba(0, 0, 0, 0.05);
}
.avg {
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
}
.avg strong {
  font-size: 2.4rem;
  color: #ff5a1f;
  line-height: 1;
}
.avg-stars {
  color: #ffb400;
  letter-spacing: 0.1rem;
}
.avg-total {
  color: #9a9a9a;
  font-size: 0.76rem;
}
.bars {
  display: flex;
  flex-direction: column;
  gap: 0.3rem;
  justify-content: center;
}
.bar-row {
  display: grid;
  grid-template-columns: 2.4rem 1fr 2rem;
  align-items: center;
  gap: 0.5rem;
  border: 0;
  background: transparent;
  padding: 0.15rem 0.2rem;
  border-radius: 8px;
  cursor: pointer;
}
.bar-row.active {
  background: #fff3ed;
}
.bar-label,
.bar-count {
  font-size: 0.74rem;
  color: #8a8a8a;
}
.bar-track {
  height: 0.42rem;
  border-radius: 999px;
  background: #f2f2f2;
  overflow: hidden;
}
.bar-fill {
  display: block;
  height: 100%;
  background: var(--brand-gradient);
}
.review {
  background: #fff;
  border-radius: 16px;
  padding: 1rem 1.2rem;
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.05);
  display: flex;
  flex-direction: column;
  gap: 0.5rem;
}
.r-head {
  display: flex;
  align-items: center;
  gap: 0.6rem;
}
.avatar {
  width: 2.1rem;
  height: 2.1rem;
  border-radius: 50%;
  background: #fff3ed;
  color: #ff6a00;
  display: grid;
  place-items: center;
  font-weight: 700;
}
.who {
  display: flex;
  flex-direction: column;
  gap: 0.1rem;
  flex: 1;
}
.who b {
  font-size: 0.88rem;
}
.r-stars {
  color: #ffb400;
  font-size: 0.8rem;
  letter-spacing: 0.05rem;
}
.r-time {
  color: #b5b5b5;
  font-size: 0.72rem;
}
.r-images {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin: 6px 0 0;
}
.r-images img {
  width: 72px;
  height: 72px;
  object-fit: cover;
  border-radius: 8px;
  border: 1px solid #f0f0f0;
}
.r-content {
  margin: 0;
  color: #333;
  line-height: 1.65;
}
.r-tags {
  margin: 0;
  display: flex;
  gap: 0.35rem;
  flex-wrap: wrap;
}
.r-tags span {
  font-size: 0.72rem;
  color: #ff6a00;
  background: #fff3ed;
  border-radius: 6px;
  padding: 0.1rem 0.45rem;
}
.reply {
  margin-top: 0.15rem;
  background: #fafafa;
  border-radius: 10px;
  padding: 0.55rem 0.7rem;
  font-size: 0.82rem;
  color: #555;
  line-height: 1.55;
}
.reply b {
  color: #ff6a00;
}
.more {
  align-self: center;
  border: 1px solid #ffe0d0;
  background: #fff;
  color: #ff5a1f;
  border-radius: 999px;
  padding: 0.5rem 1.4rem;
  cursor: pointer;
}
.muted {
  color: #9a9a9a;
  background: #fff;
  padding: 1.2rem;
  border-radius: 14px;
  text-align: center;
  font-size: 0.86rem;
}
.error {
  color: #c0392b;
}
@media (max-width: 560px) {
  .summary {
    grid-template-columns: 1fr;
  }
}
</style>
