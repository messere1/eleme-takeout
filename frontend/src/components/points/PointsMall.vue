<script setup>
// 积分商城：商品卡片 + 兑换数量控制；兑换请求由父页面发起。
import { reactive } from 'vue'
import { canRedeemItem, clampRedeemQuantity } from '@/domain/points'
import { formatInteger } from '@/utils/format'

const props = defineProps({
  items: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  redeeming: { type: [Number, String], default: 0 },
})

const emit = defineEmits(['redeem'])

const qtyMap = reactive({})

function qtyOf(item) {
  return qtyMap[item.itemId] || 1
}

function setQty(item, value) {
  qtyMap[item.itemId] = clampRedeemQuantity(item, value)
}

function canRedeem(item) {
  return canRedeemItem(item, props.redeeming)
}

function redeem(item) {
  if (!canRedeem(item)) return
  emit('redeem', { item, quantity: qtyOf(item) })
}
</script>

<template>
  <section class="card">
    <h3>积分商城</h3>
    <p v-if="loading" class="muted">加载中…</p>
    <p v-else-if="error" class="error-box" data-testid="mall-error">{{ error }}</p>
    <p v-else-if="!items.length" class="muted" data-testid="mall-empty">暂无可兑换商品</p>
    <div v-else class="mall-grid">
      <article v-for="item in items" :key="item.itemId" :data-testid="`mall-${item.itemId}`" class="mall-card" :class="{ off: !item.enabled || Number(item.stock) <= 0 }">
        <div class="mall-emoji">🎁</div>
        <h4>{{ item.name }}</h4>
        <p class="mall-price">{{ formatInteger(item.pointsPrice) }} 积分</p>
        <p v-if="item.couponAmount" class="mall-coupon">
          红包 ¥{{ Number(item.couponAmount).toFixed(0) }}<span v-if="Number(item.minSpend) > 0"> · 满 {{ Number(item.minSpend).toFixed(0) }} 可用</span>
        </p>
        <p class="mall-stock">库存 {{ formatInteger(item.stock) }}<span v-if="!item.enabled"> · 已下架</span></p>
        <div class="mall-actions">
          <input
            type="number"
            min="1"
            :max="Math.max(1, Number(item.stock) || 1)"
            :value="qtyOf(item)"
            :data-testid="`mall-qty-${item.itemId}`"
            :disabled="!canRedeem(item)"
            @change="setQty(item, $event.target.value)"
          />
          <button
            :data-testid="`mall-redeem-${item.itemId}`"
            :disabled="!canRedeem(item)"
            @click="redeem(item)"
          >{{ redeeming === item.itemId ? '兑换中…' : '兑换' }}</button>
        </div>
      </article>
    </div>
  </section>
</template>

<style scoped>
.card {
  background: #fff;
  border-radius: var(--card-radius);
  padding: 1rem 1.2rem;
  box-shadow: 0 6px 24px rgba(0, 0, 0, 0.06);
  display: flex;
  flex-direction: column;
  gap: 0.6rem;
}
.card h3 {
  margin: 0;
  font-size: 1rem;
}
.mall-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(9.5rem, 1fr));
  gap: 0.7rem;
}
.mall-card {
  border: 1px solid #f0f0f0;
  border-radius: 12px;
  padding: 0.8rem;
  display: flex;
  flex-direction: column;
  gap: 0.3rem;
  min-width: 0;
}
.mall-card.off {
  opacity: 0.55;
}
.mall-emoji {
  font-size: 1.6rem;
}
.mall-card h4 {
  margin: 0;
  font-size: 0.92rem;
  overflow-wrap: anywhere;
}
.mall-price {
  margin: 0;
  color: #ff5000;
  font-weight: 700;
}
.mall-coupon {
  margin: 0.15rem 0 0;
  font-size: 0.78rem;
  color: #ff5000;
}
.mall-stock {
  margin: 0;
  color: #999;
  font-size: 0.78rem;
}
.mall-actions {
  display: flex;
  gap: 0.4rem;
  margin-top: 0.2rem;
}
.mall-actions input {
  width: 3.2rem;
  border: 1px solid #eee;
  border-radius: 8px;
  padding: 0.3rem 0.4rem;
  font: inherit;
}
.mall-actions button {
  flex: 1;
  border: none;
  border-radius: 999px;
  background: var(--brand-gradient);
  color: #fff;
  font-weight: 600;
  padding: 0.35rem 0;
  cursor: pointer;
  white-space: nowrap;
}
.mall-actions button:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}
.muted {
  color: #aaa;
  text-align: center;
  margin: 0;
}
.error-box {
  margin: 0;
  background: #fff7f5;
  border: 1px solid #ffd9cc;
  border-radius: 10px;
  padding: 0.6rem 0.9rem;
  color: #b3261e;
  font-size: 0.86rem;
}
</style>
