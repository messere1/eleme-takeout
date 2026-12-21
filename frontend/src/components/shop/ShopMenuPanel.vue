<script setup>
// 点菜区：左侧分类栏 + 右侧可滚动菜品流（触底加载更多由父级注入滚动回调）。
import ShopProductCard from '@/components/shop/ShopProductCard.vue'

defineProps({
  shopId: { type: [Number, String], required: true },
  shopOpen: { type: Boolean, default: false },
  categories: { type: Array, default: () => [] },
  activeCategoryId: { type: [Number, String], default: null },
  activeCategoryName: { type: String, default: '' },
  products: { type: Array, default: () => [] },
  prodLoading: { type: Boolean, default: false },
  pendingAddId: { type: [Number, String], default: null },
  cartQtyByProduct: { type: Map, default: () => new Map() },
})

const emit = defineEmits(['select-category', 'scroll-products', 'add'])
</script>

<template>
  <div class="shop-body">
    <aside class="cat-rail">
      <button
        v-for="category in categories"
        :key="category.id"
        :data-testid="`category-${category.id}`"
        class="cat-tab rail-tab"
        :class="{ active: activeCategoryId === category.id }"
        @click="emit('select-category', category.id)"
      >
        {{ category.name }}
      </button>
    </aside>

    <div class="prod-scroll" @scroll="emit('scroll-products', $event)">
      <div class="cat-section-head">
        <h3>{{ activeCategoryName }}</h3>
        <span>共 {{ products.length }} 道菜品</span>
      </div>

      <ul v-if="products.length" class="product-list">
        <ShopProductCard
          v-for="(product, idx) in products"
          :key="product.id"
          :product="product"
          :index="idx"
          :shop-id="shopId"
          :shop-open="shopOpen"
          :pending-add-id="pendingAddId"
          :cart-qty="cartQtyByProduct.get(product.id) || 0"
          @add="emit('add', $event)"
        />
      </ul>
      <p v-else class="empty-tip">该分类暂时没有商品</p>
      <p v-if="prodLoading" class="feed-loading">加载中…</p>
    </div>
  </div>
</template>

<style scoped>
.shop-body {
  display: flex;
  gap: 0.9rem;
  align-items: stretch;
}
.cat-rail {
  width: 7.5rem;
  flex-shrink: 0;
  height: 62vh;
  position: sticky;
  top: 0.75rem;
  overflow-y: auto;
  overscroll-behavior: contain;
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
  background: #f7f8fa;
  border-radius: 14px;
  padding: 0.4rem;
}
.cat-tab {
  border: none;
  border-left: 3px solid transparent;
  background: transparent;
  padding: 0.62rem 0.5rem;
  border-radius: 10px;
  cursor: pointer;
  color: var(--text-secondary);
  font-size: 0.84rem;
  font-weight: 500;
  line-height: 1.35;
  transition: all 0.14s ease;
}
.cat-tab:hover {
  background: rgba(255, 255, 255, 0.7);
}
.cat-tab.active {
  background: #ffffff;
  border-left-color: #ff5500;
  color: #e64500;
  font-weight: 600;
  box-shadow: 0 2px 8px rgba(15, 23, 42, 0.05);
}
.rail-tab {
  width: 100%;
  text-align: center;
  word-break: break-word;
}
.prod-scroll {
  flex: 1;
  min-width: 0;
  height: 62vh;
  overflow-y: auto;
  overscroll-behavior: contain;
  display: flex;
  flex-direction: column;
  gap: 0.7rem;
  padding-right: 0.2rem;
}
.cat-section-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  padding: 0.1rem 0.2rem;
}
.cat-section-head h3 {
  margin: 0;
  font-size: 0.96rem;
  font-weight: 600;
}
.cat-section-head span {
  font-size: 0.75rem;
  color: var(--text-muted);
}
.product-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.75rem;
}
.empty-tip,
.feed-loading {
  color: var(--text-muted);
  text-align: center;
  padding: 1.5rem 0;
}
@media (max-width: 960px) {
  .product-list { grid-template-columns: minmax(0, 1fr); }
}
@media (max-width: 640px) {
  .shop-body { gap: 0.45rem; }
  .cat-rail {
    width: 4.9rem;
    height: auto;
    max-height: 68dvh;
    top: calc(var(--brand-h, 5rem) + 0.35rem);
    padding: 0.25rem;
    border-radius: 10px;
  }
  .cat-tab {
    padding: 0.52rem 0.25rem;
    font-size: 0.76rem;
    border-radius: 8px;
  }
  .prod-scroll {
    height: auto;
    max-height: none;
    overflow: visible;
    padding-right: 0;
    gap: 0.55rem;
  }
  .product-list { gap: 0.55rem; }
}
</style>
