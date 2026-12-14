<script setup>
// 商家评价管理：查看本店评价、按待回复筛选、逐条回复。
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { describeError } from '@/api/v2/client'
import { listMerchantReviews, replyReview } from '@/api/v2/reviews'
import { session } from '@/utils/session'

const router = useRouter()
const shop = session.loadShop()
const shopId = computed(() => shop?.shopId ?? null)

const summary = ref(null)
const items = ref([])
const filter = ref('all') // all | pending
const score = ref(0)
const page = ref(1)
const totalPages = ref(1)
const loading = ref(true)
const loadingMore = ref(false)
const error = ref('')
const message = ref('')
const editing = reactive({}) // reviewId -> 草稿
const submittingId = ref(null)

function stars(n) {
  return '★★★★★'.slice(0, n) + '☆☆☆☆☆'.slice(n)
}

function fmtTime(value) {
  return value ? String(value).replace('T', ' ').slice(0, 16) : ''
}

function initial(name) {
  return String(name || '客').slice(0, 1)
}

async function load(targetPage = 1) {
  if (targetPage === 1) loading.value = true
  else loadingMore.value = true
  error.value = ''
  message.value = ''
  try {
    const data = await listMerchantReviews({
      shopId: shopId.value,
      page: targetPage,
      size: 10,
      pending: filter.value === 'pending' ? 'true' : undefined,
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

async function switchFilter(value) {
  filter.value = value
  score.value = 0
  await load(1)
}

async function submitReply(review) {
  const content = String(editing[review.reviewId] || '').trim()
  if (!content || content.length > 200) {
    message.value = '回复需为 1–200 字'
    return
  }
  submittingId.value = review.reviewId
  message.value = ''
  try {
    const updated = await replyReview(review.reviewId, content)
    review.reply = updated?.reply || { content, createdAt: new Date().toISOString() }
    editing[review.reviewId] = ''
    message.value = '回复已发布'
    // 概览里的「已回复 N 条」依赖后端统计，发布后重新拉一次列表保持一致。
    await load(1)
  } catch (e) {
    message.value = describeError(e)
  } finally {
    submittingId.value = null
  }
}

onMounted(() => load(1))
</script>

<template>
  <section class="mr-page">
    <button class="back" data-testid="merchant-reviews-back" @click="router.push('/merchant/profile')">← 返回我的</button>
    <header class="head">
      <h2>评价管理</h2>
      <p class="hint">及时回复差评，能明显提升店铺评分和复购。</p>
    </header>

    <p v-if="loading" class="muted">评价加载中…</p>
    <p v-else-if="error" class="error" data-testid="merchant-reviews-error">{{ error }}</p>

    <template v-else>
      <div v-if="summary" class="summary">
        <span class="avg" data-testid="merchant-reviews-avg">{{ (summary.avgScore ?? 0).toFixed(1) }}</span>
        <span class="metrics">
          共 {{ summary.total }} 条评价 · 已回复 {{ summary.repliedCount }} 条
        </span>
      </div>

      <div class="filters">
        <button
          class="chip"
          :class="{ on: filter === 'all' }"
          data-testid="merchant-reviews-all"
          @click="switchFilter('all')"
        >全部</button>
        <button
          class="chip"
          :class="{ on: filter === 'pending' }"
          data-testid="merchant-reviews-pending"
          @click="switchFilter('pending')"
        >待回复</button>
        <select v-model="score" class="score-select" data-testid="merchant-reviews-score" @change="load(1)">
          <option :value="0">全部星级</option>
          <option v-for="n in [5, 4, 3, 2, 1]" :key="n" :value="n">{{ n }} 星</option>
        </select>
      </div>

      <p v-if="message" class="message" data-testid="merchant-reviews-message">{{ message }}</p>

      <p v-if="!items.length" class="muted" data-testid="merchant-reviews-empty">
        {{ filter === 'pending' ? '没有待回复的评价，真棒 🎉' : '暂无评价' }}
      </p>

      <article
        v-for="r in items"
        :key="r.reviewId"
        class="review"
        :data-testid="`mr-review-${r.reviewId}`"
      >
        <header class="r-head">
          <span class="avatar">{{ initial(r.anonymous ? '匿' : r.userName) }}</span>
          <span class="who">
            <b>{{ r.anonymous ? '匿名用户' : r.userName }}</b>
            <span class="r-stars">{{ stars(r.score) }}</span>
          </span>
          <time class="r-time">{{ fmtTime(r.createdAt) }}</time>
        </header>
        <p class="r-content">{{ r.content }}</p>
        <div v-if="r.images?.length" class="r-images">
          <img v-for="(url, i) in r.images" :key="url" :src="url" :alt="`评价图片${i + 1}`" />
        </div>
        <p v-if="r.tags?.length" class="r-tags">
          <span v-for="t in r.tags" :key="t">{{ t }}</span>
        </p>

        <div v-if="r.reply" class="reply">
          <b>我的回复：</b>{{ r.reply.content }}
        </div>
        <div v-else class="reply-editor">
          <input
            v-model="editing[r.reviewId]"
            maxlength="200"
            :data-testid="`mr-reply-input-${r.reviewId}`"
            placeholder="回复顾客，例如：非常抱歉，已为你补偿～"
          />
          <button
            class="primary"
            :disabled="submittingId === r.reviewId"
            :data-testid="`mr-reply-submit-${r.reviewId}`"
            @click="submitReply(r)"
          >{{ submittingId === r.reviewId ? '发布中…' : '回复' }}</button>
        </div>
      </article>

      <button
        v-if="page < totalPages"
        class="more"
        :disabled="loadingMore"
        data-testid="merchant-reviews-more"
        @click="load(page + 1)"
      >{{ loadingMore ? '加载中…' : '加载更多' }}</button>
    </template>
  </section>
</template>

<style scoped>
.mr-page {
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
.head h2 {
  margin: 0;
}
.hint {
  margin: 0.25rem 0 0;
  color: #9a9a9a;
  font-size: 0.8rem;
}
.summary {
  display: flex;
  align-items: baseline;
  gap: 0.6rem;
  background: #fff;
  border-radius: 14px;
  padding: 0.9rem 1.1rem;
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.05);
}
.avg {
  font-size: 1.8rem;
  font-weight: 800;
  color: #ff5a1f;
}
.metrics {
  color: #8a8a8a;
  font-size: 0.8rem;
}
.filters {
  display: flex;
  align-items: center;
  gap: 0.5rem;
}
.chip {
  border: 1px solid #eee;
  background: #fff;
  color: #777;
  border-radius: 999px;
  padding: 0.32rem 0.9rem;
  font-size: 0.8rem;
  cursor: pointer;
}
.chip.on {
  border-color: #ffb08a;
  background: #fff3ed;
  color: #ff5a1f;
  font-weight: 600;
}
.score-select {
  margin-left: auto;
  border: 1px solid #eee;
  border-radius: 10px;
  padding: 0.35rem 0.6rem;
  font-size: 0.8rem;
  color: #555;
  background: #fff;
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
}
.r-tags span {
  font-size: 0.72rem;
  color: #ff6a00;
  background: #fff3ed;
  border-radius: 6px;
  padding: 0.1rem 0.45rem;
}
.reply {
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
.reply-editor {
  display: flex;
  gap: 0.5rem;
}
.reply-editor input {
  flex: 1;
  border: 1px solid #eee;
  border-radius: 999px;
  padding: 0.45rem 0.9rem;
  font-size: 0.84rem;
  outline: none;
}
.reply-editor input:focus {
  border-color: #ffb08a;
}
.primary {
  border: 0;
  border-radius: 999px;
  padding: 0.45rem 1.1rem;
  background: var(--brand-gradient);
  color: #fff;
  font-weight: 600;
  cursor: pointer;
}
.primary:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
.message {
  margin: 0;
  color: #ff6a00;
  font-size: 0.82rem;
}
.muted {
  color: #9a9a9a;
  background: #fff;
  padding: 1.2rem;
  border-radius: 14px;
  text-align: center;
  font-size: 0.86rem;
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
.error {
  color: #c0392b;
}
</style>
