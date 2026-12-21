<script setup>
import { reactive } from 'vue'
import { canRedeemItem, clampRedeemQuantity } from '@/domain/points'
import { formatInteger } from '@/utils/format'
import { foodBg, foodEmoji } from '@/domain/shop'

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
    <div class="card-head">
      <h3>积分商城</h3>
      <span class="mall-count" v-if="items.length">共 {{ items.length }} 款可兑</span>
    </div>
    <p v-if="loading" class="muted">加载中…</p>
    <p v-else-if="error" class="error-box" data-testid="mall-error">{{ error }}</p>
    <p v-else-if="!items.length" class="muted" data-testid="mall-empty">暂无可兑换商品</p>
    <div v-else class="mall-grid">
      <article
        v-for="item in items"
        :key="item.itemId"
        :data-testid="`mall-${item.itemId}`"
        class="mall-card"
        :class="{ off: !item.enabled || Number(item.stock) <= 0 }"
      >
        <div class="mall-thumb-wrap">
          <img v-if="item.imageUrl" :src="item.imageUrl" :alt="item.name" class="mall-thumb" />
          <div v-else class="mall-thumb placeholder" :style="{ background: foodBg(item.name) }">
            {{ foodEmoji(item.name) }}
          </div>
          <span class="stock-pill" :class="{ low: Number(item.stock) > 0 && Number(item.stock) <= 5, zero: Number(item.stock) <= 0 }">
            {{ !item.enabled ? '已下架' : Number(item.stock) <= 0 ? '已兑完' : `剩 ${formatInteger(item.stock)}` }}
          </span>
        </div>

        <span class="mall-shop">{{ item.shopName }}</span>
        <h4>{{ item.name }}</h4>
        <div class="mall-price-row">
          <p class="mall-price num">{{ formatInteger(item.pointsPrice) }} <small>积分</small></p>
          <span class="fee-tag num">配送 ¥{{ ((item.deliveryFeeCents ?? 0) / 100).toFixed(2) }}</span>
        </div>

        <div class="mall-actions">
          <div class="stepper">
            <button
              type="button"
              class="step-btn"
              aria-label="减少数量"
              :disabled="!canRedeem(item) || qtyOf(item) <= 1"
              @click="setQty(item, qtyOf(item) - 1)"
            >−</button>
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
              type="button"
              class="step-btn"
              aria-label="增加数量"
              :disabled="!canRedeem(item) || qtyOf(item) >= (Number(item.stock) || 1)"
              @click="setQty(item, qtyOf(item) + 1)"
            >+</button>
          </div>
          <button
            class="redeem-btn"
            :data-testid="`mall-redeem-${item.itemId}`"
            :disabled="!canRedeem(item)"
            @click="redeem(item)"
          >{{ redeeming === item.itemId ? '兑换中…' : '立即兑换' }}</button>
        </div>
      </article>
    </div>
  </section>
</template>

<style scoped>
.card {
  background: #fff;
  border: 1px solid var(--border-soft);
  border-radius: 16px;
  padding: 1.1rem 1.25rem;
  box-shadow: var(--shadow-card);
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
}
.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.card h3 {
  margin: 0;
  font-size: 1.02rem;
  font-weight: 600;
}
.mall-count {
  font-size: 0.78rem;
  color: var(--text-muted);
}
.mall-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(12rem, 1fr));
  gap: 0.85rem;
}
.mall-card {
  border: 1px solid var(--border-line);
  border-radius: 14px;
  padding: 0.75rem;
  display: flex;
  flex-direction: column;
  gap: 0.35rem;
  min-width: 0;
  background: #ffffff;
  transition: transform 0.16s ease, box-shadow 0.16s ease;
}
.mall-card:hover:not(.off) {
  transform: translateY(-2px);
  box-shadow: var(--shadow-card-hover);
}
.mall-card.off {
  opacity: 0.58;
}
.mall-thumb-wrap {
  position: relative;
  border-radius: 10px;
  overflow: hidden;
  margin-bottom: 0.25rem;
}
.mall-thumb {
  width: 100%;
  height: 118px;
  object-fit: cover;
  display: block;
}
.mall-thumb.placeholder {
  display: grid;
  place-items: center;
  font-size: 2.35rem;
}
.stock-pill {
  position: absolute;
  right: 0.45rem;
  top: 0.45rem;
  padding: 0.14rem 0.5rem;
  border-radius: 999px;
  background: rgba(20, 25, 34, 0.72);
  color: #ffffff;
  font-size: 0.72rem;
  font-weight: 600;
}
.stock-pill.low {
  background: rgba(255, 85, 0, 0.9);
}
.stock-pill.zero {
  background: rgba(107, 114, 128, 0.85);
}
.mall-shop {
  font-size: 0.74rem;
  color: var(--text-muted);
}
.mall-card h4 {
  margin: 0;
  font-size: 0.94rem;
  font-weight: 600;
  color: var(--text-primary);
  overflow-wrap: anywhere;
}
.mall-price-row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 0.4rem;
  margin-top: 0.15rem;
}
.mall-price {
  margin: 0;
  color: #ff4500;
  font-size: 1.15rem;
  font-weight: 700;
}
.mall-price small {
  font-size: 0.74rem;
  font-weight: 500;
}
.fee-tag {
  font-size: 0.74rem;
  color: var(--text-secondary);
  background: var(--surface-subtle);
  padding: 0.12rem 0.45rem;
  border-radius: 6px;
}
.mall-actions {
  display: flex;
  align-items: center;
  gap: 0.45rem;
  margin-top: auto;
  padding-top: 0.45rem;
}
.stepper {
  display: inline-flex;
  align-items: center;
  border: 1px solid #e3e7ee;
  border-radius: 999px;
  overflow: hidden;
  background: #ffffff;
}
.step-btn {
  width: 1.65rem;
  height: 1.75rem;
  border: none;
  background: transparent;
  color: var(--text-primary);
  font-weight: 700;
  cursor: pointer;
}
.step-btn:disabled {
  opacity: 0.35;
  cursor: not-allowed;
}
.stepper input {
  width: 2.1rem;
  border: none;
  text-align: center;
  font-family: var(--font-num);
  font-weight: 600;
  font-size: 0.84rem;
  padding: 0;
  -moz-appearance: textfield;
}
.stepper input::-webkit-outer-spin-button,
.stepper input::-webkit-inner-spin-button {
  -webkit-appearance: none;
  margin: 0;
}
.redeem-btn {
  flex: 1;
  border: none;
  border-radius: 999px;
  background: var(--brand-gradient);
  color: #fff;
  font-weight: 600;
  font-size: 0.82rem;
  padding: 0.44rem 0.65rem;
  cursor: pointer;
  white-space: nowrap;
}
.redeem-btn:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}
.muted {
  color: var(--text-muted);
  text-align: center;
  padding: 1.2rem 0;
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
