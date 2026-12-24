<script setup>
import { writeWallet } from '@/api/wallet'
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getOrder, requestRefund } from '@/api/order'
import { getShop } from '@/api/shop'
import { getOrderReview } from '@/api/v2/reviews'
import { openConversation } from '@/api/v2/chat'
import OrderTrackingMap from '@/components/map/OrderTrackingMap.vue'
import RefundForm from '@/components/order/RefundForm.vue'
import { canPayOrder } from '@/domain/order'
import { parseEvidenceUrls, validateRefundInput } from '@/domain/refund'
import { foodBg, foodEmoji } from '@/domain/shop'
import { errorMessage } from '@/utils/errors'
import { formatDateTime, formatMoney } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const orderId = Number(route.params.id)

const detail = ref(null)
// 订单详情接口只带 shopId 和店铺图片，不带店名；店名/地址从公开店铺接口补齐。
const shop = ref(null)
const shopName = computed(
  () => shop.value?.shopName || detail.value?.shopName || `店铺 #${detail.value?.shopId ?? ''}`,
)
const shopThumb = computed(
  () => detail.value?.shopImage || shop.value?.imageUrl || shop.value?.coverImageUrl || '',
)
const redeemedPoints = computed(() => (detail.value?.items ?? []).reduce(
  (sum, item) => sum + Math.round(Number(item.subtotal) * 100), 0,
))
const deliveryFee = computed(() => (Math.round(Number(detail.value?.totalAmount) * 100) - redeemedPoints.value) / 100)
const loadError = ref('')
const refundAmount = ref('')
const refundReason = ref('')
const refundEvidence = ref('')
const refundMessage = ref('')
const refundSubmitting = ref(false)
const review = ref(null)
const contactError = ref('')
const contacting = ref('')

const refundEvidenceUrls = computed(() => parseEvidenceUrls(refundEvidence.value))
const refundBlockedReason = computed(() => validateRefundInput({
  amount: refundAmount.value,
  reason: refundReason.value,
  evidenceUrls: refundEvidenceUrls.value,
}))
// 提交期间禁用，防止重复提交。
const canSubmitRefund = computed(() => !refundBlockedReason.value && !refundSubmitting.value)
const showRefundHint = computed(
  () => !!refundBlockedReason.value
    && (!!refundAmount.value.trim() || !!refundReason.value.trim() || !!refundEvidence.value.trim()),
)

// 支付只对未支付订单开放（领域规则统一在 domain/order）。
const canPay = computed(() => canPayOrder(detail.value))
const showTrackingMap = computed(() => {
  const st = detail.value?.status
  return st === 'ACCEPTED' || st === 'DELIVERING' || st === 'DELIVERED' || st === 'COMPLETED'
})

async function contact(peerRole) {
  if (!detail.value || contacting.value) return
  contacting.value = peerRole
  contactError.value = ''
  try {
    // 同一商家/骑手共用一个会话：这里只传「对端身份 + 当前订单」，
    // 后端（mock）按 peer 去重，不会为每个订单新建对话。
    const conv = await openConversation({
      orderId: detail.value.id,
      peerRole,
      orderNo: detail.value.orderNo,
      shopId: detail.value.shopId,
      riderId: detail.value.riderId,
      peerName: peerRole === 'RIDER' ? '骑手' : undefined,
    })
    router.push(`/messages/${conv.id}`)
  } catch (error) {
    contactError.value = errorMessage(error, '无法联系对方，请稍后重试')
  } finally {
    contacting.value = ''
  }
}

onMounted(async () => {
  try {
    detail.value = await getOrder(orderId)
  } catch {
    loadError.value = '未连接后端，无法加载订单详情（仅静态预览）'
  }
  // 店铺信息为公开接口，失败时静默降级为「店铺 #id」占位，不影响订单主流程。
  if (detail.value?.shopId) {
    try {
      shop.value = await getShop(detail.value.shopId)
    } catch {
      shop.value = null
    }
  }
  // 评价属于 V2 扩展能力，后端未部署时静默降级，不影响订单详情主流程。
  try {
    review.value = await getOrderReview(orderId)
  } catch {
    review.value = null
  }
})

async function submitRefund() {
  if (refundSubmitting.value) return
  if (refundBlockedReason.value) {
    refundMessage.value = refundBlockedReason.value
    return
  }
  refundSubmitting.value = true
  refundMessage.value = ''
  try {
    const wallet = detail.value.settlementMode === "WALLET"
    const submit = wallet ? (id, body) => writeWallet(`/orders/${id}/refunds`, body) : requestRefund
    await submit(orderId, {
      // 上面已校验过格式，这里的 Number 不会产生指数形式或多于两位的小数。
      amount: wallet ? refundAmount.value.trim() : Number(refundAmount.value.trim()),
      reason: refundReason.value.trim(),
      evidenceUrls: refundEvidenceUrls.value,
    })
    refundMessage.value = '退款申请已提交'
    refundAmount.value = ''
    refundReason.value = ''
    refundEvidence.value = ''
  } catch (e) {
    refundMessage.value = errorMessage(e, '退款申请失败')
  } finally {
    refundSubmitting.value = false
  }
}
</script>

<template>
  <section class="order-detail">
    <button class="back-btn" @click="router.push('/orders')">← 返回订单列表</button>

    <template v-if="detail">
      <header class="detail-head">
        <div>
          <h2 data-testid="order-no">{{ detail.orderNo }}</h2>
          <p class="order-time">{{ formatDateTime(detail.createdAt) }}</p>
        </div>
        <span data-testid="order-status" class="order-status" :class="`st-${(detail.status || '').toLowerCase()}`">{{ detail.status }}</span>
      </header>

      <ol v-if="detail.status !== 'CANCELLED'" class="order-stepper" aria-label="订单进度">
        <li
          v-for="(step, idx) in [
            { key: 'CREATED', label: '已下单' },
            { key: 'PAID', label: '已支付' },
            { key: 'ACCEPTED', label: '商家接单' },
            { key: 'DELIVERING', label: '骑手配送' },
            { key: 'DELIVERED', label: '已送达' },
            { key: 'COMPLETED', label: '已完成' },
          ]"
          :key="step.key"
          class="step-node"
          :class="{
            done: idx <= (
              detail.status === 'COMPLETED' ? 5 :
              detail.status === 'DELIVERED' ? 4 :
              detail.status === 'DELIVERING' ? 3 :
              detail.status === 'ACCEPTED' ? 2 :
              detail.paymentStatus === 'PAID' ? 1 : 0
            ),
          }"
        >
          <span class="step-dot"></span>
          <span class="step-label">{{ step.label }}</span>
        </li>
      </ol>
      <p v-else class="cancelled-banner">该订单已取消，如需重新下单可返回店铺选购。</p>

      <div v-if="detail.orderType === 'POINTS_REDEMPTION'" class="redemption-banner">
        <strong>积分兑换订单</strong>
        <span>已用 {{ redeemedPoints }} 积分 · 合计含配送费 ¥{{ formatMoney(deliveryFee) }} · 退款按比例退回有效积分与配送费本金</span>
      </div>

      <RouterLink
        v-if="canPay"
        :to="`/orders/${detail.id}/pay`"
        class="pay-link"
      >去支付 →</RouterLink>
      <p
        v-else-if="detail.paymentStatus === 'PAID' && detail.status === 'CREATED'"
        data-testid="order-paid-tip"
        class="pay-done-tip"
      >已支付，等待商家接单</p>

      <div class="order-actions">
        <RouterLink
          v-if="detail.status !== 'CANCELLED'"
          :to="`/orders/${detail.id}/map`"
          class="act map-act"
          data-testid="order-map-link"
        >查看配送地图</RouterLink>
        <button
          class="act"
          :disabled="contacting === 'MERCHANT'"
          data-testid="order-contact-merchant"
          @click="contact('MERCHANT')"
        >{{ contacting === 'MERCHANT' ? '打开中…' : '联系商家' }}</button>
        <button
          class="act"
          :disabled="contacting === 'RIDER'"
          data-testid="order-contact-rider"
          @click="contact('RIDER')"
        >{{ contacting === 'RIDER' ? '打开中…' : '联系骑手' }}</button>
        <RouterLink
          v-if="detail.status === 'COMPLETED' && !review"
          :to="`/orders/${detail.id}/review`"
          class="act primary"
          data-testid="order-review-link"
        >评价订单</RouterLink>
        <RouterLink
          v-else-if="review"
          :to="`/orders/${detail.id}/review`"
          class="act"
          data-testid="order-review-view"
        >已评价 {{ review.score }} 星 · 查看</RouterLink>
      </div>
      <p v-if="contactError" class="contact-error" data-testid="order-contact-error">{{ contactError }}</p>

      <div class="shop-banner">
        <img v-if="shopThumb" :src="shopThumb" class="shop-thumb" alt="商家图" />
        <div v-else class="shop-thumb shop-thumb-fallback" aria-hidden="true">
          <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="#ff5500" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="m2 7 4.41-4.41A2 2 0 0 1 7.83 2h8.34a2 2 0 0 1 1.42.59L22 7"/><path d="M4 12v8a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-8"/><path d="M15 22v-4a2 2 0 0 0-2-2h-2a2 2 0 0 0-2 2v4"/><path d="M2 7h20"/></svg>
        </div>
        <div class="shop-banner-info">
          <strong data-testid="order-shop-name">{{ shopName }}</strong>
          <span v-if="shop?.shopAddress" class="shop-address">{{ shop.shopAddress }}</span>
          <RouterLink v-if="detail.shopId" :to="`/shops/${detail.shopId}`" class="shop-visit-link">进店逛逛 ›</RouterLink>
        </div>
      </div>

      <div v-if="detail.shopPhone || detail.userPhoneMasked || detail.userAddress" class="contact-panel">
        <p v-if="detail.shopPhone">商家电话：{{ detail.shopPhone }}</p>
        <p v-if="detail.userPhoneMasked">联系电话：{{ detail.userPhoneMasked }}</p>
        <p v-if="detail.userAddress">收货地址：{{ detail.userAddress }}</p>
      </div>

      <OrderTrackingMap
        v-if="showTrackingMap"
        :order-id="detail.id"
        :order-status="detail.status"
      />

      <ul class="item-list">
        <li
          v-for="item in detail.items"
          :key="item.productId"
          :data-testid="`order-item-${item.productId}`"
          class="item-row"
        >
          <img v-if="item.imageUrl" :src="item.imageUrl" class="dish-thumb" alt="菜品图" />
          <div v-else class="dish-thumb" :style="{ background: foodBg(item.productName) }">
            {{ foodEmoji(item.productName) }}
          </div>
          <span class="item-name">{{ item.productName }}</span>
          <span class="item-meta">
            ¥{{ formatMoney(item.unitPrice) }} × {{ item.quantity }}
          </span>
          <strong class="item-subtotal">¥{{ formatMoney(item.subtotal) }}</strong>
        </li>
      </ul>

      <footer class="detail-footer">
        合计
        <strong data-testid="order-total" class="order-total">¥{{ formatMoney(detail.totalAmount) }}</strong>
      </footer>
      <p v-if="detail.paymentStatus === 'PAID' && detail.settlementMode === 'WALLET'" class="refund-policy-tip">
        确认收货后 48 小时内可申请退款，已提交的申请可在截止后继续审核。
      </p>
      <RefundForm
        v-if="detail.paymentStatus === 'PAID'"
        v-model:amount="refundAmount"
        v-model:reason="refundReason"
        v-model:evidence="refundEvidence"
        :can-submit="canSubmitRefund"
        :submitting="refundSubmitting"
        :hint="showRefundHint ? refundBlockedReason : ''"
        :message="refundMessage"
        @submit="submitRefund"
      />
    </template>
    <p v-else class="loading-tip">{{ loadError || '订单加载中…' }}</p>
  </section>
</template>

<style scoped>
.order-stepper {
  list-style: none;
  margin: 0.25rem 0 0.4rem;
  padding: 0.85rem 0.75rem;
  border-radius: 12px;
  background: var(--surface-subtle);
  border: 1px solid var(--border-line);
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: 0.25rem;
}
.step-node {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 0.35rem;
  position: relative;
  text-align: center;
}
.step-dot {
  width: 0.62rem;
  height: 0.62rem;
  border-radius: 50%;
  background: #d5dce6;
  border: 2px solid #ffffff;
  box-shadow: 0 0 0 1px #d5dce6;
}
.step-node.done .step-dot {
  background: var(--brand-primary);
  box-shadow: 0 0 0 3px rgba(255, 85, 0, 0.16);
}
.step-label {
  font-size: 0.72rem;
  color: var(--text-muted);
}
.step-node.done .step-label {
  color: var(--text-primary);
  font-weight: 600;
}
.cancelled-banner {
  margin: 0;
  padding: 0.65rem 0.85rem;
  border-radius: 10px;
  background: #f5f6f8;
  color: var(--text-secondary);
  font-size: 0.84rem;
}
.redemption-banner {
  padding: 0.7rem 0.9rem;
  border-radius: 12px;
  background: #fff8f2;
  border: 1px solid #ffe0c7;
  display: flex;
  flex-direction: column;
  gap: 0.2rem;
  font-size: 0.82rem;
  color: #8c3d0c;
}
.shop-banner-info {
  display: flex;
  flex-direction: column;
  gap: 0.2rem;
  min-width: 0;
}
.shop-banner-info strong {
  font-size: 0.96rem;
  color: var(--text-primary);
}
.shop-address {
  font-size: 0.78rem;
  color: var(--text-muted);
}
.act.map-act {
  border-color: #cfe3ff;
  background: #f3f9ff;
  color: #1a6fd6;
}
.shop-visit-link {
  font-size: 0.8rem;
  color: var(--brand-primary);
  text-decoration: none;
  font-weight: 600;
}
.refund-policy-tip {
  margin: 0;
  padding: 0.6rem 0.85rem;
  border-radius: 10px;
  background: #fff9f4;
  border: 1px solid #ffe3ce;
  color: #9e4710;
  font-size: 0.82rem;
}
.order-status.st-completed {
  background: #edf9f0;
  color: #1f7a3e;
}
.order-status.st-cancelled {
  background: #f2f4f7;
  color: #6b7280;
}
.order-detail {
  max-width: 42rem;
  margin: 0 auto;
  background: #fff;
  border-radius: var(--card-radius);
  padding: 1.5rem;
  box-shadow: 0 6px 24px rgba(0, 0, 0, 0.06);
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
}
.back-btn {
  align-self: flex-start;
  border: none;
  background: transparent;
  color: #666;
  cursor: pointer;
  padding: 0;
}
.order-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
  margin-top: 0.1rem;
}
.act {
  border: 1px solid #ffe0d0;
  background: #fff7f2;
  color: #ff5a1f;
  border-radius: 999px;
  padding: 0.4rem 1rem;
  font-size: 0.82rem;
  cursor: pointer;
  text-decoration: none;
}
.act.primary {
  background: var(--brand-gradient);
  border-color: transparent;
  color: #fff;
  font-weight: 600;
}
.act:disabled {
  opacity: 0.6;
  cursor: progress;
}
.contact-error {
  margin: 0;
  color: #c0392b;
  font-size: 0.8rem;
}
.back-btn:hover {
  color: #ff6a00;
}
.detail-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 1rem;
}
.detail-head h2 {
  margin: 0;
  font-size: 1.2rem;
}
.order-status {
  font-size: 0.85rem;
  color: #ff6a00;
  background: #fff4ea;
  border-radius: 999px;
  padding: 0.2rem 0.7rem;
}
.order-time {
  margin: 0;
  color: #aaa;
  font-size: 0.85rem;
}
.shop-banner {
  display: flex;
  align-items: center;
  gap: 0.75rem;
}
.shop-thumb {
  /* 3rem × 1.5 */
  width: 4.5rem;
  height: 4.5rem;
  border-radius: 10px;
  object-fit: cover;
  background: #fff4ec;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 2.4rem;
}
.dish-thumb {
  flex-shrink: 0;
  /* 2.6rem × 1.5 */
  width: 3.9rem;
  height: 3.9rem;
  border-radius: 8px;
  object-fit: cover;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 2.1rem;
}
.contact-panel {
  background: #fff7f0;
  border: 1px solid #ffe3cf;
  border-radius: 10px;
  padding: 0.7rem 1rem;
  display: flex;
  flex-direction: column;
  gap: 0.3rem;
}
.contact-panel p {
  margin: 0;
  font-size: 0.9rem;
  color: #4a3a2a;
}
.item-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 0.6rem;
}
.item-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 1rem;
  padding: 0.75rem 1rem;
  border: 1px solid #f0f0f0;
  border-radius: 10px;
}
.item-name {
  font-weight: 600;
}
.item-meta {
  color: #999;
  font-size: 0.9rem;
}
.item-subtotal {
  color: #ff6a00;
}
.detail-footer {
  display: flex;
  justify-content: flex-end;
  align-items: center;
  gap: 0.6rem;
  border-top: 1px dashed #eee;
  padding-top: 0.9rem;
  color: #666;
}
.order-total {
  color: #ff6a00;
  font-size: 1.2rem;
}
.loading-tip {
  color: #aaa;
  text-align: center;
}
.pay-done-tip{margin:0;font-size:.85rem;color:#52a05a}
.detail-head {
  flex-wrap: wrap;
}
.detail-head h2 {
  word-break: break-all;
}
.item-row {
  flex-wrap: wrap;
}
.contact-panel p {
  overflow-wrap: anywhere;
}
@media (max-width: 520px) {
  .order-detail {
    padding: 1rem;
    gap: 0.6rem;
  }
  .detail-head h2 {
    font-size: 1rem;
  }
  .dish-thumb {
    /* 2.2rem × 1.5 */
    width: 3.3rem;
    height: 3.3rem;
    font-size: 1.65rem;
  }
  .item-name {
    font-size: 0.92rem;
  }
}
</style>
