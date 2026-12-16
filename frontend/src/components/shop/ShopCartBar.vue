<script setup>
// 店铺页底部深色购物车条。
import { formatMoney } from '@/utils/format'

defineProps({
  count: { type: Number, default: 0 },
  total: { type: [Number, String], default: 0 },
  deliveryFee: { type: Number, default: 0 },
  sheetOpen: { type: Boolean, default: false },
})

const emit = defineEmits(['open'])
</script>

<template>
  <button
    type="button"
    data-testid="shop-cart-bar"
    class="shop-cart-bar"
    :aria-expanded="sheetOpen"
    aria-controls="shop-cart-sheet"
    @click="emit('open')"
  >
    <span class="cart-left">
      <span class="cart-summary">🛒 共 {{ count }} 件</span>
      <span class="cart-fee-tip">{{ deliveryFee === 0 ? '免配送费' : `另需配送费 ¥${deliveryFee}` }}</span>
    </span>
    <strong class="cart-total-num">合计 ¥{{ formatMoney(total) }}</strong>
    <span class="cart-go">{{ sheetOpen ? '收起 ▲' : '去结算' }}</span>
  </button>
</template>

<style scoped>
.shop-cart-bar {
  position: fixed;
  left: 50%;
  transform: translateX(-50%);
  bottom: calc(var(--tabbar-height) + 0.5rem);
  box-sizing: border-box;
  width: min(94%, 46rem);
  border: none;
  font: inherit;
  background: linear-gradient(135deg, #24262c 0%, #15171c 100%);
  color: #ffffff;
  border-radius: 999px;
  padding: 0.5rem 0.55rem 0.5rem 1.25rem;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  box-shadow: 0 10px 28px rgba(15, 23, 42, 0.34);
  cursor: pointer;
  z-index: 25;
}
.cart-left {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  line-height: 1.2;
}
.cart-summary {
  font-weight: 700;
  font-size: 0.88rem;
  color: #ffd100;
}
.cart-fee-tip {
  font-size: 0.7rem;
  color: rgba(255, 255, 255, 0.68);
}
.cart-total-num {
  margin-left: auto;
  font-size: 1.05rem;
  color: #ffffff;
  font-family: var(--font-num);
  font-variant-numeric: tabular-nums;
}
.cart-go {
  background: var(--brand-gradient);
  color: #ffffff;
  border-radius: 999px;
  padding: 0.48rem 1.25rem;
  font-size: 0.88rem;
  font-weight: 700;
}
@media (max-width: 640px) {
  .shop-cart-bar {
    width: calc(100% - 1.3rem);
    padding: 0.42rem 0.46rem 0.42rem 0.95rem;
    gap: 0.5rem;
  }
  .cart-summary { font-size: 0.82rem; }
  .cart-total-num { font-size: 0.96rem; }
  .cart-go { padding: 0.4rem 0.95rem; font-size: 0.82rem; }
}
</style>
