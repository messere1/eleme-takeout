<script setup>
// 附近好店卡片：图片/占位、评分月售、配送费、公告与满减标签。
import { shopStatusText } from '@/domain/shop'
import { demoShopPhoto } from '@/utils/foodPhotos'
import { formatSales } from '@/utils/shopMeta'

defineProps({
  shop: { type: Object, required: true },
})
</script>

<template>
  <RouterLink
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
          {{ shopStatusText(shop.status) }}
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
      <p v-if="shop.shopAddress" class="shop-address">
        <svg width="11" height="11" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" aria-hidden="true"><path d="M20 10c0 6-8 12-8 12s-8-6-8-12a8 8 0 0 1 16 0Z"/><circle cx="12" cy="10" r="3"/></svg>
        <span>{{ shop.shopAddress }}</span>
      </p>

      <div class="shop-promos">
        <span v-for="promo in shop.meta.promos" :key="promo" class="promo-tag">{{ promo }}</span>
        <span class="enter">进店点餐 ›</span>
      </div>
    </div>
  </RouterLink>
</template>

<style scoped>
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
  width: 6.6rem;
  height: 6.6rem;
  flex-shrink: 0;
  border-radius: 14px;
  overflow: hidden;
}
.shop-thumb {
  width: 100%;
  height: 100%;
  display: grid;
  place-items: center;
  object-fit: cover;
  font-size: 2.3rem;
  background: #f5ede6;
  border-radius: 14px;
  transition: transform 0.32s ease;
}
.shop-card:hover .shop-thumb {
  transform: scale(1.06);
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
  color: #e64500;
  background: #fff3eb;
  padding: 0.06rem 0.4rem;
  border-radius: 6px;
  font-weight: 800;
  font-family: var(--font-num);
  font-variant-numeric: tabular-nums;
}
.metric-muted {
  color: var(--text-secondary);
  font-family: var(--font-num);
  font-variant-numeric: tabular-nums;
}
.metric-eta {
  margin-left: auto;
  color: var(--text-muted);
  font-size: 0.75rem;
  font-family: var(--font-num);
  font-variant-numeric: tabular-nums;
}
.shop-delivery {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 0.45rem;
  font-size: 0.75rem;
  color: var(--text-secondary);
  font-family: var(--font-num);
  font-variant-numeric: tabular-nums;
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
.shop-notice {
  margin: 0;
  color: var(--text-muted);
  font-size: 0.76rem;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.shop-address {
  margin: 0;
  display: flex;
  align-items: center;
  gap: 0.25rem;
  color: var(--text-muted);
  font-size: 0.74rem;
  min-width: 0;
}
.shop-address svg {
  flex: 0 0 auto;
  color: #9ca3af;
}
.shop-address span {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.shop-promos {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 0.34rem;
  margin-top: 0.2rem;
  padding-top: 0.38rem;
  border-top: 1px dashed #f0f2f5;
}
.promo-tag {
  font-size: 0.68rem;
  font-weight: 600;
  color: #e63e00;
  background: #fff3ed;
  border: 1px solid #ffd0b8;
  border-radius: 5px;
  padding: 0.08rem 0.4rem;
  white-space: nowrap;
}
.enter {
  margin-left: auto;
  color: #ff5500;
  background: #fff5ee;
  padding: 0.14rem 0.56rem;
  border-radius: 999px;
  font-size: 0.75rem;
  font-weight: 700;
  transition: background 0.15s ease, color 0.15s ease;
}
.shop-card:hover .enter {
  background: #ff5500;
  color: #ffffff;
}
@media (max-width: 640px) {
  .shop-card {
    grid-template-columns: 5rem minmax(0, 1fr);
    gap: 0.65rem;
    padding: 0.7rem;
    border-radius: 14px;
    min-width: 0;
  }
  .shop-thumb-wrap {
    width: 5rem;
    height: 5rem;
  }
  .shop-name { font-size: 0.94rem; font-weight: 600; }
  .shop-metrics { font-size: 0.74rem; gap: 0.35rem; flex-wrap: wrap; }
  .metric-eta { font-size: 0.72rem; }
  .shop-delivery { font-size: 0.72rem; gap: 0.32rem; }
  .shop-notice, .shop-address { font-size: 0.72rem; }
  .promo-tag { font-size: 0.64rem; padding: 0.04rem 0.3rem; }
  .enter { font-size: 0.74rem; }
}
</style>
