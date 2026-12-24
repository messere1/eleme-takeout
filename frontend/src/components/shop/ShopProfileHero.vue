<script setup>
// 店铺头图与档案摘要：封面、Logo、评分月售、公告、营业时间、满减券。
import { demoShopPhoto } from '@/utils/foodPhotos'
import { shopStatusText } from '@/domain/shop'
import { formatClock } from '@/utils/format'
import { formatSales } from '@/utils/shopMeta'

defineProps({
  shop: { type: Object, required: true },
  shopMeta: { type: Object, required: true },
  reviewSummary: { type: Object, default: null },
})
</script>

<template>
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
          >{{ shopStatusText(shop.status) }}</span>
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
          >营业时间 {{ formatClock(shop.openingTime) }}–{{ formatClock(shop.closingTime) }}</p>
          <span v-if="shop.shopAddress" class="shop-addr-pill">{{ shop.shopAddress }}</span>
        </div>

        <div class="shop-coupon-strip">
          <span v-for="p in shopMeta.promos" :key="p" class="coupon-pill">{{ p }}</span>
          <RouterLink to="/coupons" class="coupon-more">领券 ›</RouterLink>
        </div>
      </div>
    </header>
  </div>
</template>

<style scoped>
.shop-hero-wrap {
  display: flex;
  flex-direction: column;
}
.shop-cover {
  display: block;
  width: 100%;
  aspect-ratio: 4 / 1;
  max-height: 15.5rem;
  object-fit: cover;
  object-position: center;
  border-radius: 20px;
  background: #fff4ec;
  filter: brightness(0.92) contrast(1.04);
  box-shadow: 0 8px 24px rgba(15, 23, 42, 0.1);
}
.shop-head {
  display: flex;
  align-items: flex-start;
  gap: 1.05rem;
  padding: 1.15rem 1.25rem;
  background: rgba(255, 255, 255, 0.98);
  backdrop-filter: blur(8px);
  border-radius: 18px;
  border: 1px solid rgba(15, 23, 42, 0.06);
  box-shadow: 0 10px 28px rgba(15, 23, 42, 0.08);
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
  font-family: var(--font-num);
  font-variant-numeric: tabular-nums;
}
.m-score {
  color: #ff5500;
  font-weight: 800;
  font-family: var(--font-num);
  font-variant-numeric: tabular-nums;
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
@media (max-width: 640px) {
  .shop-cover { aspect-ratio: 16 / 6; max-height: 7.4rem; border-radius: 12px; }
  .shop-head { gap: 0.65rem; padding: 0.72rem 0.75rem; border-radius: 12px; }
  .shop-head.overlap { margin: -1.1rem 0 0; }
  .shop-logo { width: 3.35rem; height: 3.35rem; border-radius: 10px; }
  .shop-info { gap: 0.24rem; }
  .shop-title-row { flex-wrap: nowrap; gap: 0.35rem; }
  .shop-brand-badge { display: none; }
  .shop-head h2 { font-size: 1.06rem; font-weight: 600; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .shop-status { flex-shrink: 0; font-size: 0.68rem; padding: 0.12rem 0.45rem; }
  .shop-metrics-row { font-size: 0.74rem; gap: 0.32rem 0.5rem; }
  .shop-notice { font-size: 0.74rem; display: -webkit-box; -webkit-line-clamp: 1; -webkit-box-orient: vertical; overflow: hidden; }
  .shop-sub-meta { gap: 0.3rem 0.55rem; }
  .shop-hours, .shop-addr-pill { font-size: 0.72rem; }
  .shop-coupon-strip { gap: 0.25rem; margin-top: 0.08rem; }
  .coupon-pill { font-size: 0.66rem; padding: 0.06rem 0.34rem; }
  .coupon-more { font-size: 0.72rem; }
}
</style>
