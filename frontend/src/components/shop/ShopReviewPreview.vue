<script setup>
// 店铺页评价摘要：展示平均分、总数与最近三条评价预览。
defineProps({
  shopId: { type: [Number, String], required: true },
  summary: { type: Object, default: null },
  preview: { type: Array, default: () => [] },
})
</script>

<template>
  <section v-if="summary" class="shop-reviews" data-testid="shop-reviews">
    <header class="sr-head">
      <h3>用户评价 <b>{{ summary.avgScore.toFixed(1) }}</b></h3>
      <RouterLink :to="`/shops/${shopId}/reviews`" class="sr-all" data-testid="shop-reviews-all">
        查看全部 {{ summary.total }} 条 ›
      </RouterLink>
    </header>
    <p v-if="!preview.length" class="sr-empty">还没有评价，点完餐来写第一条吧。</p>
    <article v-for="r in preview" :key="r.reviewId" class="sr-item">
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
</template>

<style scoped>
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
</style>
