<script setup>
// 订单列表卡片：纯展示 + 事件上抛（取消/确认/评价/进入详情），不直接调用 API。
import { computed, ref } from 'vue'
import { orderStatusText } from '@/domain/order'
import { formatDateTime, formatMoney } from '@/utils/format'

const props = defineProps({
  order: { type: Object, required: true },
  items: { type: Array, default: () => [] },
  itemsLoaded: { type: Boolean, default: false },
  reviewState: { type: String, default: '' },
  countdown: { type: String, default: '' },
  canCancel: { type: Boolean, default: false },
})

const emit = defineEmits(['open', 'cancel', 'confirm', 'review'])

// 商品图可能缺失/加载失败，失败后退化成占位块，避免出现破图与 alt 文字。
const brokenThumbs = ref(new Set())

function isBroken(index) {
  return brokenThumbs.value.has(index)
}

function markBroken(index) {
  brokenThumbs.value = new Set([...brokenThumbs.value, index])
}

const itemSummary = computed(() => {
  const list = props.items
  if (!list.length) return ''
  const first = `${list[0].productName} ×${list[0].quantity}`
  return list.length > 1 ? `${first} 等 ${list.length} 件` : first
})
</script>

<template>
  <li
    :data-testid="`order-row-${order.id}`"
    class="order-row"
    @click="emit('open', order)"
  >
    <div class="order-head">
      <span class="order-no">{{ order.orderType === 'POINTS_REDEMPTION' ? '积分兑换 · ' : '' }}{{ order.orderNo }}</span>
      <span class="order-time">{{ formatDateTime(order.createdAt) }}</span>
    </div>

    <div class="order-body">
      <p class="order-items" :data-testid="`order-items-${order.id}`">
        <template v-if="items.length">{{ itemSummary }}</template>
        <template v-else-if="!itemsLoaded">加载商品…</template>
        <template v-else>（商品信息不可用）</template>
      </p>
      <div class="order-thumbs" :data-testid="`order-thumbs-${order.id}`">
        <template v-if="items.length">
          <template v-for="(item, index) in items.slice(0, 4)" :key="index">
            <img
              v-if="item.imageUrl && !isBroken(index)"
              class="item-thumb"
              :src="item.imageUrl"
              :alt="item.productName"
              :data-testid="`order-item-thumb-${order.id}-${index}`"
              @error="markBroken(index)"
            />
            <span v-else class="item-thumb placeholder" aria-hidden="true">🍽️</span>
          </template>
        </template>
      </div>
    </div>

    <div class="order-foot">
      <div class="order-tags">
        <span class="order-status" :class="`st-${(order.status || '').toLowerCase()}`">{{ orderStatusText(order.status) }}</span>
        <span v-if="countdown" class="order-countdown">{{ countdown }}</span>
      </div>
      <strong class="order-amount num">¥{{ formatMoney(order.totalAmount) }}</strong>
    <div class="order-actions">
      <RouterLink
        v-if="order.status !== 'CANCELLED'"
        :to="`/orders/${order.id}/map`"
        class="map-btn"
        :data-testid="`order-map-${order.id}`"
        @click.stop
      >看配送</RouterLink>
      <RouterLink
        v-if="order.status === 'CREATED' && order.paymentStatus === 'UNPAID'"
        :to="`/orders/${order.id}/pay`"
        class="pay-now-btn"
        @click.stop
      >去支付</RouterLink>
      <button
        v-if="canCancel"
        class="cancel-btn"
        :data-testid="`order-cancel-${order.id}`"
        @click.stop="emit('cancel', order)"
      >取消订单</button>
      <span
        v-else-if="order.status === 'CREATED'"
        :data-testid="`order-paid-hint-${order.id}`"
        class="confirm-hint"
      >已支付，不可取消</span>
      <div
        v-else-if="order.status === 'ACCEPTED' || order.status === 'DELIVERED'"
        class="order-confirm"
      >
        <button
          class="confirm-btn"
          :data-testid="`order-confirm-${order.id}`"
          :disabled="order.status !== 'DELIVERED'"
          @click.stop="emit('confirm', order)"
        >确认完成</button>
        <span v-if="order.status !== 'DELIVERED'" class="confirm-hint">骑手送达后可确认</span>
      </div>

      <!-- 评价入口直接放在列表里，不用再点进详情（仅已完成订单） -->
      <button
        v-if="reviewState === 'none'"
        class="review-btn"
        :data-testid="`orders-review-${order.id}`"
        @click.stop="emit('review', order)"
      >评价</button>
      <button
        v-else-if="reviewState === 'reviewed'"
        class="review-done"
        :data-testid="`orders-review-done-${order.id}`"
        @click.stop="emit('review', order)"
      >已评价 ›</button>
      <span
        v-else-if="reviewState === 'closed'"
        class="review-closed"
        :data-testid="`orders-review-closed-${order.id}`"
      >评价已关闭</span>
      </div>
    </div>
  </li>
</template>

<style scoped>
.order-row {
  display: flex;
  flex-direction: column;
  align-items: stretch;
  gap: 0.55rem;
  padding: 1rem 1.15rem;
  border: 1px solid var(--border-line);
  border-radius: 14px;
  background: #ffffff;
  cursor: pointer;
  transition: box-shadow 0.16s ease, border-color 0.16s ease, transform 0.12s ease;
}
.order-row:hover {
  border-color: #ffd5bc;
  box-shadow: var(--shadow-card-hover);
  transform: translateY(-1px);
}
.order-status.st-completed {
  background: #edf9f0 !important;
  color: #1f7a3e !important;
}
.order-status.st-cancelled {
  background: #f2f4f7 !important;
  color: #6b7280 !important;
}
.order-status.st-delivering,
.order-status.st-delivered {
  background: #edf5ff !important;
  color: #1664d6 !important;
}
.pay-now-btn {
  display: inline-flex;
  align-items: center;
  padding: 0.32rem 0.85rem;
  border-radius: 999px;
  background: var(--brand-gradient);
  color: #ffffff;
  font-size: 0.8rem;
  font-weight: 600;
  text-decoration: none;
}
.map-btn {
  display: inline-flex;
  align-items: center;
  padding: 0.3rem 0.8rem;
  border-radius: 999px;
  border: 1px solid #cfe3ff;
  background: #f3f9ff;
  color: #1a6fd6;
  font-size: 0.8rem;
  font-weight: 600;
  text-decoration: none;
  white-space: nowrap;
}
.order-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 0.75rem;
}
.order-body {
  display: flex;
  flex-direction: column;
  gap: 0.4rem;
}
.order-foot {
  display: flex;
  align-items: center;
  gap: 0.75rem;
  flex-wrap: wrap;
}
.order-foot .order-amount {
  margin-left: auto;
}
.order-thumbs {
  display: flex;
  gap: 0.3rem;
  flex-shrink: 0;
  align-items: center;
}
.item-thumb {
  width: 2.6rem;
  height: 2.6rem;
  border-radius: 8px;
  object-fit: cover;
  background: #fff4ec;
}
.item-thumb.placeholder {
  display: grid;
  place-items: center;
  font-size: 1.2rem;
}
.order-items {
  margin: 0;
  font-size: 0.82rem;
  color: #777;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 26rem;
}
@media (max-width: 520px) {
  .order-items {
    max-width: 12rem;
  }
}
.order-tags {
  display: flex;
  align-items: center;
  gap: 0.4rem;
  flex-wrap: wrap;
}
.order-no {
  word-break: break-all;
  font-weight: 600;
}
.order-time {
  color: #aaa;
  font-size: 0.8rem;
}
.order-amount {
  color: #ff6a00;
}
.order-status {
  font-size: 0.8rem;
  color: #ff6a00;
  background: #fff4ea;
  border-radius: 999px;
  padding: 0.1rem 0.5rem;
  align-self: flex-start;
}
.order-countdown {
  font-size: 0.78rem;
  color: #e34d1c;
  font-variant-numeric: tabular-nums;
}
.order-actions {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  flex-wrap: wrap;
}
.cancel-btn {
  border: 1px solid #ff6a00;
  color: #ff6a00;
  background: #fff;
  border-radius: 999px;
  padding: 0.3rem 0.8rem;
  cursor: pointer;
  font-size: 0.85rem;
  white-space: nowrap;
}
.confirm-btn {
  border: none;
  background: #17a25c;
  color: #fff;
  border-radius: 999px;
  padding: 0.32rem 0.9rem;
  cursor: pointer;
  font-size: 0.85rem;
  white-space: nowrap;
}
.confirm-btn:disabled {
  background: #ececec;
  color: #999;
  cursor: not-allowed;
}
.order-confirm {
  display: flex;
  align-items: center;
  gap: 0.5rem;
}
.confirm-hint {
  color: #aaa;
  font-size: 0.78rem;
  white-space: nowrap;
}
.review-btn {
  border: none;
  background: #ff5000;
  color: #fff;
  border-radius: 999px;
  padding: 0.32rem 0.95rem;
  cursor: pointer;
  font-size: 0.85rem;
  white-space: nowrap;
}
.review-btn:hover {
  background: #e84800;
}
.review-done {
  border: 1px solid #ffd2ba;
  background: #fff7f2;
  color: #ff6a00;
  border-radius: 999px;
  padding: 0.3rem 0.8rem;
  cursor: pointer;
  font-size: 0.85rem;
  white-space: nowrap;
}
.review-closed {
  color: #b0b3ba;
  font-size: 0.78rem;
  white-space: nowrap;
}
@media (max-width: 520px) {
  .order-row {
    gap: 0.5rem;
    padding: 0.6rem 0.7rem;
  }
  .order-status,
  .order-countdown {
    font-size: 0.72rem;
  }
  .order-amount {
    font-size: 0.95rem;
  }
  .cancel-btn,
  .confirm-btn,
  .review-btn,
  .review-done {
    font-size: 0.78rem;
    padding: 0.28rem 0.7rem;
  }
}
</style>
