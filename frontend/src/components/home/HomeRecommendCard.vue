<script setup>
// 猜你喜欢卡片：店铺图片/占位、评分、月售、状态与满减标签。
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
        <span class="recommend-status" :class="{ open: shop.status === 'OPEN' }">{{ shopStatusText(shop.status) }}</span>
      </div>
      <div class="rec-tags">
        <span v-for="promo in shop.meta.promos.slice(0, 2)" :key="promo" class="promo-tag">{{ promo }}</span>
      </div>
    </div>
  </RouterLink>
</template>

<style scoped>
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
  font-family: var(--font-num);
  font-variant-numeric: tabular-nums;
}
.rec-body {
  padding: 0.65rem 0.75rem 0.75rem;
  display: flex;
  flex-direction: column;
  gap: 0.35rem;
}
.recommend-name {
  font-size: 0.94rem;
  font-weight: 600;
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
  font-family: var(--font-num);
  font-variant-numeric: tabular-nums;
}
.rec-sales {
  color: var(--text-muted);
  font-family: var(--font-num);
  font-variant-numeric: tabular-nums;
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
@media (max-width: 640px) {
  .recommend-card { flex: 0 0 10.8rem; border-radius: 13px; }
  .rec-media { height: 6.2rem; }
  .rec-body { padding: 0.5rem 0.6rem 0.6rem; gap: 0.28rem; }
  .recommend-name { font-size: 0.86rem; }
}
</style>
