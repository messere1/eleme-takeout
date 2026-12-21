<script setup>
// 订单评价页：星级 + 标签 + 文字，匿名可选；已评价订单直接展示结果。
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getOrder } from '@/api/order'
import { describeError, isConflict } from '@/api/v2/client'
import { getOrderReview, getReviewTags, mockReviews, submitReview } from '@/api/v2/reviews'
import ReviewImages from '@/components/ReviewImages.vue'
import { formatMoney } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const orderId = computed(() => String(route.params.id))

const order = ref(null)
const existing = ref(null)
const tags = ref([])
const score = ref(5)
const pickedTags = ref([])
const content = ref('')
const anonymous = ref(false)
const images = ref([])
const loading = ref(true)
const submitting = ref(false)
const error = ref('')
const done = ref(false)

const SCORE_TEXT = { 5: '非常满意', 4: '满意', 3: '一般', 2: '不满意', 1: '很差' }
const contentLength = computed(() => content.value.trim().length)
const canSubmit = computed(
  () => !submitting.value && score.value >= 1 && contentLength.value >= 1 && contentLength.value <= 500,
)

function toggleTag(tag) {
  const i = pickedTags.value.indexOf(tag)
  if (i >= 0) pickedTags.value.splice(i, 1)
  else pickedTags.value.push(tag)
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [o, review, tagList] = await Promise.all([
      getOrder(orderId.value),
      getOrderReview(orderId.value),
      mockReviews ? getReviewTags().catch(() => []) : [],
    ])
    order.value = o
    existing.value = review
    tags.value = Array.isArray(tagList) ? tagList : []
  } catch (e) {
    error.value = describeError(e)
  } finally {
    loading.value = false
  }
}

async function submit() {
  if (!canSubmit.value) return
  submitting.value = true
  error.value = ''
  try {
    existing.value = await submitReview(orderId.value, {
      score: score.value,
      content: content.value.trim(),
      tags: pickedTags.value,
      anonymous: anonymous.value,
      images: images.value,
    })
    images.value = []
    done.value = true
  } catch (e) {
    // 409 = 已经评价过，直接刷新成只读态
    if (isConflict(e)) {
      existing.value = await getOrderReview(orderId.value).catch(() => null)
      if (!existing.value) error.value = describeError(e)
    } else {
      error.value = describeError(e)
    }
  } finally {
    submitting.value = false
  }
}

onMounted(load)
</script>

<template>
  <section class="review-page">
    <button class="back" data-testid="review-back" @click="router.push(`/orders/${orderId}`)">← 返回订单</button>
    <h2>评价订单</h2>
    <p v-if="order" class="order-line">
      {{ order.shopName || '商家' }} · ¥{{ formatMoney(order.totalAmount) }} · {{ order.orderNo }}
    </p>

    <p v-if="loading" class="muted">加载中…</p>
    <p v-if="error" class="error" data-testid="review-error">{{ error }}</p>

    <template v-if="existing">
      <div class="done-card" data-testid="review-existing">
        <p class="done-title">{{ done ? '评价成功，感谢你的反馈！' : '你已经评价过这笔订单' }}</p>
        <p v-if="done && !mockReviews && order?.orderType !== 'POINTS_REDEMPTION'" class="muted">
          评价奖励按当前规则自动发放，稍后可在<RouterLink to="/points">积分中心</RouterLink>查看。
        </p>
        <p class="stars">{{ '★★★★★'.slice(0, existing.score) }}<span class="dim">{{ '★★★★★'.slice(existing.score) }}</span></p>
        <p class="done-content">{{ existing.content }}</p>
        <p v-if="existing.tags?.length" class="tags">{{ existing.tags.join(' · ') }}</p>
        <div v-if="existing.images?.length" class="done-images" data-testid="review-existing-images">
          <img v-for="(url, i) in existing.images" :key="url" :src="url" :alt="`评价图片${i + 1}`" />
        </div>
        <div class="done-actions">
          <button class="ghost" @click="router.push(`/orders/${orderId}`)">返回订单</button>
          <button
            v-if="order?.shopId"
            class="primary"
            data-testid="review-goto-shop"
            @click="router.push(`/shops/${order.shopId}/reviews`)"
          >查看店铺评价</button>
        </div>
      </div>
    </template>

    <template v-else-if="!loading && order">
      <div class="score-row" data-testid="review-score">
        <button
          v-for="n in 5"
          :key="n"
          class="star"
          :class="{ on: n <= score }"
          :data-testid="`review-score-${n}`"
          :aria-label="`${n} 星`"
          @click="score = n"
        >★</button>
        <span class="score-text">{{ SCORE_TEXT[score] }}</span>
      </div>

      <div v-if="tags.length" class="tag-row">
        <button
          v-for="tag in tags"
          :key="tag"
          class="tag"
          :class="{ on: pickedTags.includes(tag) }"
          :data-testid="`review-tag-${tag}`"
          @click="toggleTag(tag)"
        >{{ tag }}</button>
      </div>

      <textarea
        v-model="content"
        class="content"
        data-testid="review-content"
        maxlength="500"
        rows="5"
        placeholder="说说这份外卖的味道、分量、配送速度…（1–500 字）"
      />
      <p class="counter">{{ contentLength }} / 500</p>

      <div v-if="mockReviews" class="images-block" data-testid="review-images">
        <p class="images-label">上传图片（选填）</p>
        <ReviewImages v-model="images" :max="3" :disabled="submitting" />
      </div>

      <label v-if="mockReviews" class="anon">
        <input v-model="anonymous" type="checkbox" data-testid="review-anonymous" />
        匿名评价（商家看不到你的昵称）
      </label>

      <button
        class="primary submit"
        :disabled="!canSubmit"
        data-testid="review-submit"
        @click="submit"
      >{{ submitting ? '提交中…' : '提交评价' }}</button>
    </template>
  </section>
</template>

<style scoped>
.review-page {
  max-width: 40rem;
  margin: 1.2rem auto 2.4rem;
  background: #fff;
  border-radius: var(--card-radius);
  padding: 1.5rem 1.7rem;
  box-shadow: 0 6px 24px rgba(0, 0, 0, 0.06);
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
.review-page h2 {
  margin: 0;
}
.order-line {
  margin: 0;
  color: #9a9a9a;
  font-size: 0.82rem;
}
.score-row {
  display: flex;
  align-items: center;
  gap: 0.25rem;
}
.star {
  border: 0;
  background: transparent;
  font-size: 2rem;
  line-height: 1;
  color: #e3e3e3;
  cursor: pointer;
  padding: 0;
  transition: transform 0.12s ease, color 0.12s ease;
}
.star.on {
  color: #ffb400;
}
.star:hover {
  transform: scale(1.08);
}
.score-text {
  margin-left: 0.6rem;
  color: #ff6a00;
  font-weight: 600;
  font-size: 0.9rem;
}
.tag-row {
  display: flex;
  flex-wrap: wrap;
  gap: 0.45rem;
}
.tag {
  border: 1px solid #eee;
  background: #fafafa;
  color: #666;
  border-radius: 999px;
  padding: 0.3rem 0.75rem;
  font-size: 0.78rem;
  cursor: pointer;
}
.tag.on {
  border-color: #ffb08a;
  background: #fff3ed;
  color: #ff5a1f;
  font-weight: 600;
}
.content {
  border: 1px solid #eee;
  border-radius: 12px;
  padding: 0.75rem;
  font-size: 0.9rem;
  resize: vertical;
  outline: none;
  font-family: inherit;
}
.content:focus {
  border-color: #ffb08a;
}
.counter {
  margin: 0;
  text-align: right;
  color: #b5b5b5;
  font-size: 0.72rem;
}
.anon {
  display: flex;
  align-items: center;
  gap: 0.4rem;
  color: #666;
  font-size: 0.84rem;
}
.primary {
  border: 0;
  border-radius: 999px;
  padding: 0.65rem 1.4rem;
  background: var(--brand-gradient);
  color: #fff;
  font-weight: 600;
  cursor: pointer;
}
.primary:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
.submit {
  align-self: flex-start;
}
.ghost {
  border: 1px solid #eee;
  background: #fff;
  border-radius: 999px;
  padding: 0.55rem 1.2rem;
  cursor: pointer;
  color: #666;
}
.done-images {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
}
.done-images img {
  width: 84px;
  height: 84px;
  object-fit: cover;
  border-radius: 8px;
  border: 1px solid #eee;
}
.images-block {
  display: flex;
  flex-direction: column;
  gap: 0.4rem;
}
.images-label {
  margin: 0;
  font-size: 0.85rem;
  color: #666;
}
.done-card {
  border: 1px dashed #ffd9c4;
  background: #fffaf7;
  border-radius: 14px;
  padding: 1.1rem;
  display: flex;
  flex-direction: column;
  gap: 0.5rem;
}
.done-title {
  margin: 0;
  font-weight: 700;
  color: #ff5a1f;
}
.stars {
  margin: 0;
  color: #ffb400;
  letter-spacing: 0.15rem;
  font-size: 1.15rem;
}
.stars .dim {
  color: #e6e6e6;
}
.done-content {
  margin: 0;
  color: #444;
  line-height: 1.6;
}
.tags {
  margin: 0;
  color: #9a9a9a;
  font-size: 0.8rem;
}
.done-actions {
  display: flex;
  gap: 0.6rem;
  margin-top: 0.3rem;
}
.error {
  color: #c0392b;
  font-size: 0.86rem;
}
.muted {
  color: #9a9a9a;
}
</style>
