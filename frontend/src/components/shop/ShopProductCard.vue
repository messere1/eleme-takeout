<script setup>
// 单个菜品卡片：图片/占位、月售好评率、库存提示、价格与加购按钮。
import { foodBg, foodEmoji } from '@/domain/shop'
import { demoDishPhoto } from '@/utils/foodPhotos'
import { formatMoney } from '@/utils/format'
import { getDishMeta } from '@/utils/shopMeta'

const props = defineProps({
  product: { type: Object, required: true },
  index: { type: Number, default: 0 },
  shopId: { type: [Number, String], required: true },
  shopOpen: { type: Boolean, default: false },
  pendingAddId: { type: [Number, String], default: null },
  cartQty: { type: Number, default: 0 },
})

const emit = defineEmits(['add'])
</script>

<template>
  <li
    :data-testid="`product-card-${product.id}`"
    class="product-card"
    :class="{ off: product.status !== 'ON_SALE' || product.stock === 0 }"
  >
    <div class="dish-media">
      <img
        v-if="product.imageUrl || demoDishPhoto(product, shopId)"
        :src="product.imageUrl || demoDishPhoto(product, shopId)"
        class="dish-thumb"
        :alt="product.imageUrl ? product.name : '菜品示意图'"
        loading="lazy"
      />
      <div
        v-else
        class="dish-thumb"
        :style="{ background: foodBg(product.name) }"
      >{{ foodEmoji(product.name) }}</div>
      <span v-if="getDishMeta(product, index).badge" class="dish-badge">
        {{ getDishMeta(product, index).badge }}
      </span>
    </div>

    <div class="product-info">
      <strong class="product-name">{{ product.name }}</strong>
      <span class="product-desc">{{ product.description || '门店招牌热卖，现点现做' }}</span>
      <div class="product-stats">
        <span>月售 {{ getDishMeta(product, index).monthlySales }}</span>
        <span>好评率 {{ getDishMeta(product, index).likeRate }}%</span>
        <span v-if="product.pointsEnabled && product.pointsPrice" class="points-tag">
          {{ product.pointsPrice }}积分可兑
        </span>
        <span v-if="product.stock !== undefined && product.stock <= 5" class="low-stock">
          {{ product.stock > 0 ? `仅剩 ${product.stock} 份` : '已售罄' }}
        </span>
      </div>
      <div class="product-foot">
        <div class="price-box">
          <span class="product-price"><em>¥</em>{{ formatMoney(product.price) }}</span>
          <span v-if="cartQty" class="in-cart-pill">已选 {{ cartQty }}</span>
        </div>
        <button
          :data-testid="`add-${product.id}`"
          class="add-btn"
          :disabled="product.status !== 'ON_SALE' || !shopOpen || pendingAddId === product.id"
          @click="emit('add', product)"
        >
          {{ pendingAddId === product.id ? '加入中…' : '+ 加购' }}
        </button>
      </div>
    </div>
  </li>
</template>

<style scoped>
.product-card {
  display: flex;
  align-items: stretch;
  gap: 0.8rem;
  padding: 0.75rem;
  background: #ffffff;
  border: 1px solid #eff0f4;
  border-radius: 14px;
  transition: box-shadow 0.14s ease, border-color 0.14s ease;
}
.product-card:hover {
  border-color: #ffc399;
  box-shadow: 0 6px 18px rgba(255, 85, 0, 0.08);
}
.product-card.off {
  opacity: 0.65;
}
.dish-media {
  position: relative;
  flex-shrink: 0;
  width: 6.4rem;
  height: 6.4rem;
  border-radius: 12px;
  overflow: hidden;
}
.dish-thumb {
  width: 100%;
  height: 100%;
  border-radius: 12px;
  object-fit: cover;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 2.6rem;
  transition: transform 0.3s ease;
}
.product-card:hover .dish-thumb {
  transform: scale(1.06);
}
.dish-badge {
  position: absolute;
  top: 0;
  left: 0;
  font-size: 0.62rem;
  font-weight: 600;
  background: linear-gradient(135deg, #ffd100, #ffb000);
  color: #2b1700;
  padding: 0.1rem 0.36rem;
  border-radius: 12px 0 8px 0;
}
.product-info {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 0.24rem;
}
.product-name {
  font-size: 0.98rem;
  font-weight: 600;
  color: var(--text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.product-desc {
  color: var(--text-muted);
  font-size: 0.78rem;
  line-height: 1.35;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.product-stats {
  display: flex;
  align-items: center;
  gap: 0.45rem;
  font-size: 0.72rem;
  color: var(--text-muted);
  font-family: var(--font-num);
  font-variant-numeric: tabular-nums;
}
.low-stock {
  color: #e63e00;
  font-weight: 600;
}
.points-tag {
  color: #b45309;
  background: #fef3c7;
  border-radius: 5px;
  padding: 0.04rem 0.35rem;
  font-weight: 600;
}
.product-foot {
  margin-top: auto;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.4rem;
  padding-top: 0.25rem;
}
.price-box {
  display: flex;
  align-items: center;
  gap: 0.35rem;
}
.product-price {
  color: #ff3b00;
  font-family: var(--font-num);
  font-variant-numeric: tabular-nums;
  font-weight: 700;
  font-size: 1.12rem;
}
.product-price em {
  font-style: normal;
  font-size: 0.78rem;
  margin-right: 1px;
}
.in-cart-pill {
  font-size: 0.68rem;
  font-weight: 700;
  color: #ff4500;
  background: #fff1e6;
  padding: 0.08rem 0.4rem;
  border-radius: 999px;
}
.add-btn {
  flex-shrink: 0;
  border: none;
  background: var(--brand-gradient);
  color: #ffffff;
  font-weight: 700;
  font-size: 0.8rem;
  padding: 0.38rem 0.9rem;
  border-radius: 999px;
  cursor: pointer;
  box-shadow: 0 3px 10px rgba(255, 69, 0, 0.25);
  transition: transform 0.12s ease;
}
.add-btn:hover:not(:disabled) {
  transform: scale(1.03);
}
.add-btn:disabled {
  background: #eceef2;
  color: #9ca3af;
  box-shadow: none;
  cursor: not-allowed;
}
@media (max-width: 640px) {
  .product-card {
    gap: 0.55rem;
    padding: 0.58rem;
    border-radius: 12px;
    min-width: 0;
    overflow: hidden;
  }
  .dish-media { width: 4.55rem; height: 4.55rem; }
  .dish-thumb { border-radius: 9px; font-size: 2rem; }
  .dish-badge { font-size: 0.58rem; padding: 0.06rem 0.28rem; }
  .product-info { gap: 0.16rem; }
  .product-name {
    font-size: 0.88rem;
    white-space: normal;
    line-height: 1.3;
    display: -webkit-box;
    -webkit-line-clamp: 2;
    -webkit-box-orient: vertical;
  }
  .product-desc { font-size: 0.72rem; -webkit-line-clamp: 1; }
  .product-stats { font-size: 0.68rem; gap: 0.35rem; flex-wrap: wrap; }
  .product-foot { gap: 0.3rem; padding-top: 0.15rem; }
  .product-price { font-size: 0.98rem; }
  .in-cart-pill { font-size: 0.64rem; padding: 0.04rem 0.3rem; }
  .add-btn { padding: 0.3rem 0.62rem; font-size: 0.74rem; white-space: nowrap; }
}
</style>
