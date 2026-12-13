<script setup>
// 订单列表：顶部四个分类页签直接切换（全部 / 待收货·使用 / 待评价 / 退款·取消）。
// 说明：V1 订单接口只能按单一状态过滤，为了让「全部」不重复、顺序稳定，
// 这里一次性拉全量订单，分类与分页都在前端完成（评价状态另查 V2 review-status）。
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { cancelOrder, confirmOrder, getOrder, listOrders } from '@/api/order'
import { listReviewStatus } from '@/api/v2/reviews'

const router = useRouter()
const route = useRoute()

const REVIEW_WINDOW_DAYS = 7
const PAGE_SIZE = 10

const TABS = [
  { key: 'ALL', label: '全部订单' },
  { key: 'TO_RECEIVE', label: '待收货/使用' },
  { key: 'TO_REVIEW', label: '待评价' },
  { key: 'AFTER_SALE', label: '退款/取消' },
]

const TAB_KEYS = ['ALL', 'TO_RECEIVE', 'TO_REVIEW', 'AFTER_SALE']
function normalizeTab(value) {
  return TAB_KEYS.includes(String(value || '').toUpperCase()) ? String(value).toUpperCase() : 'ALL'
}

const orders = ref([])
const reviewMap = ref({})
// 订单列表接口不返回商品明细，按当前页订单逐个取详情（最多 10 单）补齐「点了什么」。
const itemMap = ref({})
// 商品图可能缺失/加载失败，失败后退化成占位块，避免出现破图与 alt 文字
const brokenThumbs = ref(new Set())

function isBroken(orderId, index) {
  return brokenThumbs.value.has(`${orderId}-${index}`)
}

function markBroken(orderId, index) {
  brokenThumbs.value = new Set([...brokenThumbs.value, `${orderId}-${index}`])
}
const activeTab = ref(normalizeTab(route.query.tab))
const currentPage = ref(1)
const loading = ref(false)
const loadError = ref('')

function fmt(value) {
  return (Number(value) || 0).toFixed(2)
}

function fmtTime(value) {
  return value ? String(value).replace('T', ' ').slice(0, 16) : ''
}

// 订单状态取值，后端不产生 PENDING。
const STATUS_TEXT = {
  CREATED: '待处理',
  CANCELLED: '已取消',
  ACCEPTED: '已接单',
  DELIVERING: '配送中',
  DELIVERED: '已送达',
  COMPLETED: '已完成',
  REFUND_PENDING: '退款处理中',
  REFUND_REJECTED: '退款已驳回',
  REFUNDED: '已退款',
}

function statusText(status) {
  return STATUS_TEXT[status] || status
}

function isAfterSale(order) {
  return order.status === 'CANCELLED' || String(order.status).startsWith('REFUND')
}

function isToReceive(order) {
  return ['CREATED', 'ACCEPTED', 'DELIVERING', 'DELIVERED'].includes(order.status)
}

// 完成时间：优先用 V2 评价状态里给的完成时间，其次订单上的字段。
function completedAt(order) {
  const status = reviewMap.value[order.id] || {}
  return status.completedAt || order.completedAt || order.paidAt || order.createdAt
}

function isReviewed(order) {
  return Boolean(reviewMap.value[order.id]?.reviewed)
}

function withinReviewWindow(order) {
  const time = completedAt(order)
  if (!time) return true
  const ms = Date.now() - new Date(time).getTime()
  return Number.isNaN(ms) ? true : ms <= REVIEW_WINDOW_DAYS * 86400000
}

function isToReview(order) {
  return order.status === 'COMPLETED' && !isReviewed(order) && withinReviewWindow(order)
}

/** 评价状态：reviewed 已评价 / none 可评价 / closed 超时关闭 / '' 不适用 */
function reviewState(order) {
  if (order.status !== 'COMPLETED') return ''
  if (isReviewed(order)) return 'reviewed'
  return withinReviewWindow(order) ? 'none' : 'closed'
}

const sortedOrders = computed(() =>
  [...orders.value].sort((a, b) => String(b.createdAt || '').localeCompare(String(a.createdAt || ''))),
)

const buckets = computed(() => ({
  ALL: sortedOrders.value,
  TO_RECEIVE: sortedOrders.value.filter(isToReceive),
  TO_REVIEW: sortedOrders.value.filter(isToReview),
  AFTER_SALE: sortedOrders.value.filter(isAfterSale),
}))

const visibleOrders = computed(() => {
  const list = buckets.value[activeTab.value] || []
  const start = (currentPage.value - 1) * PAGE_SIZE
  return list.slice(start, start + PAGE_SIZE)
})

const totalPages = computed(() => Math.max(1, Math.ceil((buckets.value[activeTab.value] || []).length / PAGE_SIZE)))

const activeLabel = computed(() => TABS.find((t) => t.key === activeTab.value)?.label || '')

function switchTab(key) {
  if (activeTab.value === key) return
  activeTab.value = key
  currentPage.value = 1
}

// 从「我的」页点订单分类进来时，按 query 选中对应页签
watch(
  () => route.query.tab,
  (value) => {
    const next = normalizeTab(value)
    if (next !== activeTab.value) {
      activeTab.value = next
      currentPage.value = 1
    }
  },
)

async function cancelRow(order) {
  loadError.value = ''
  try {
    const res = await cancelOrder(order.id)
    order.status = res?.status || 'CANCELLED'
  } catch (error) {
    loadError.value = error?.message || '取消失败，请稍后重试'
  }
}

async function confirmRow(order) {
  // 后端确认收货只接受 DELIVERED → COMPLETED，状态不对时不发请求，避免无意义的 409
  if (order.status !== 'DELIVERED') return
  loadError.value = ''
  try {
    const res = await confirmOrder(order.id)
    order.status = res?.status || 'COMPLETED'
  } catch (error) {
    loadError.value = error?.message || '确认失败，请稍后重试'
  }
}

async function loadItems(list) {
  const missing = list.map((o) => o.id).filter((id) => !itemMap.value[id])
  if (!missing.length) return
  const entries = await Promise.all(
    missing.map(async (id) => {
      try {
        const detail = await getOrder(id)
        return [id, detail?.items || []]
      } catch {
        return [id, []]
      }
    }),
  )
  itemMap.value = { ...itemMap.value, ...Object.fromEntries(entries) }
}

function itemsOf(order) {
  return itemMap.value[order.id] || []
}

function itemSummary(order) {
  const items = itemsOf(order)
  if (!items.length) return ''
  const first = `${items[0].productName} ×${items[0].quantity}`
  return items.length > 1 ? `${first} 等 ${items.length} 件` : first
}

watch(visibleOrders, (list) => {
  if (list.length) loadItems(list)
})

async function loadReviewStatus(list) {
  const ids = list.filter((o) => o.status === 'COMPLETED').map((o) => o.id)
  if (!ids.length) {
    reviewMap.value = {}
    return
  }
  try {
    reviewMap.value = (await listReviewStatus(ids)) || {}
  } catch {
    // V2 未部署时不影响订单列表本身，最多看不到评价入口。
    reviewMap.value = {}
  }
}

async function load() {
  loading.value = true
  try {
    // 一次性拉取（上限 100 单），分类/分页在前端完成。
    const data = await listOrders({ page: 1, size: 100 })
    orders.value = data?.items ?? []
    await loadReviewStatus(orders.value)
    if (currentPage.value > totalPages.value) currentPage.value = 1
  } catch (error) {
    if (error?.code === 'AUTH_INVALID' || error?.code === 'AUTH_EXPIRED') {
      router.push('/login')
      return
    }
    loadError.value = '无法加载订单：' + (error?.message || '请确认已登录且后端服务正常')
  } finally {
    loading.value = false
  }
}

function go(page) {
  if (page < 1 || page > totalPages.value) return
  currentPage.value = page
}

function goDetail(order) {
  router.push(`/orders/${order.id}`)
}

function goReview(order) {
  router.push(`/orders/${order.id}/review`)
}

const now = ref(Date.now())
let ticker = null
if (import.meta.env.MODE !== 'test') {
  ticker = setInterval(() => {
    now.value = Date.now()
  }, 1000)
}
onUnmounted(() => {
  if (ticker) clearInterval(ticker)
})

function pad(n) {
  return String(n).padStart(2, '0')
}

function countdownText(order) {
  if (order.status !== 'CREATED' || order.paymentStatus === 'PAID') return ''
  if (!order.paymentDeadline) return ''
  const remain = new Date(order.paymentDeadline).getTime() - now.value
  if (Number.isNaN(remain)) return ''
  if (remain <= 0) return '已超时，等待自动取消'
  const s = Math.floor(remain / 1000)
  return `距自动取消 ${pad(Math.floor(s / 60))}:${pad(s % 60)}`
}

function canCancel(order) {
  return order.status === 'CREATED' && order.paymentStatus !== 'PAID'
}

onMounted(load)
</script>

<template>
  <section class="orders-page">
    <h2>我的订单</h2>
    <p v-if="loadError" class="page-note">{{ loadError }}</p>

    <nav class="orders-tabs" role="tablist" data-testid="orders-tabs">
      <button
        v-for="tab in TABS"
        :key="tab.key"
        type="button"
        role="tab"
        class="orders-tab"
        :class="{ active: activeTab === tab.key }"
        :aria-selected="activeTab === tab.key"
        :data-testid="`orders-tab-${tab.key}`"
        @click="switchTab(tab.key)"
      >
        {{ tab.label }}
        <span v-if="buckets[tab.key].length" class="tab-count">{{ buckets[tab.key].length }}</span>
      </button>
    </nav>

    <p v-if="activeTab === 'TO_REVIEW'" class="tab-hint" data-testid="review-window-hint">
      订单完成后 {{ REVIEW_WINDOW_DAYS }} 天内可以评价，超时将关闭评价入口。
    </p>

    <div v-if="loading" class="orders-empty" data-testid="orders-loading">加载中…</div>

    <template v-else-if="visibleOrders.length">
      <ul class="order-list">
        <li
          v-for="order in visibleOrders"
          :key="order.id"
          :data-testid="`order-row-${order.id}`"
          class="order-row"
          @click="goDetail(order)"
        >
          <div class="order-head">
            <span class="order-no">{{ order.orderNo }}</span>
            <span class="order-time">{{ fmtTime(order.createdAt) }}</span>
          </div>

          <div class="order-body">
            <p class="order-items" :data-testid="`order-items-${order.id}`">
              <template v-if="itemsOf(order).length">{{ itemSummary(order) }}</template>
              <template v-else-if="!itemMap[order.id]">加载商品…</template>
              <template v-else>（商品信息不可用）</template>
            </p>
            <div class="order-thumbs" :data-testid="`order-thumbs-${order.id}`">
              <template v-if="itemsOf(order).length">
                <template v-for="(item, index) in itemsOf(order).slice(0, 4)" :key="index">
                  <img
                    v-if="item.imageUrl && !isBroken(order.id, index)"
                    class="item-thumb"
                    :src="item.imageUrl"
                    :alt="item.productName"
                    :data-testid="`order-item-thumb-${order.id}-${index}`"
                    @error="markBroken(order.id, index)"
                  />
                  <span v-else class="item-thumb placeholder" aria-hidden="true">🍽️</span>
                </template>
              </template>
            </div>
          </div>

          <div class="order-foot">
            <div class="order-tags">
              <span class="order-status">{{ statusText(order.status) }}</span>
              <span v-if="countdownText(order)" class="order-countdown">{{ countdownText(order) }}</span>
            </div>
            <strong class="order-amount">¥{{ fmt(order.totalAmount) }}</strong>
          <div class="order-actions">
            <button
              v-if="canCancel(order)"
              class="cancel-btn"
              :data-testid="`order-cancel-${order.id}`"
              @click.stop="cancelRow(order)"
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
                @click.stop="confirmRow(order)"
              >确认完成</button>
              <span v-if="order.status !== 'DELIVERED'" class="confirm-hint">骑手送达后可确认</span>
            </div>

            <!-- 评价入口直接放在列表里，不用再点进详情（仅已完成订单） -->
            <button
              v-if="reviewState(order) === 'none'"
              class="review-btn"
              :data-testid="`orders-review-${order.id}`"
              @click.stop="goReview(order)"
            >评价</button>
            <button
              v-else-if="reviewState(order) === 'reviewed'"
              class="review-done"
              :data-testid="`orders-review-done-${order.id}`"
              @click.stop="goReview(order)"
            >已评价 ›</button>
            <span
              v-else-if="reviewState(order) === 'closed'"
              class="review-closed"
              :data-testid="`orders-review-closed-${order.id}`"
            >评价已关闭</span>
            </div>
          </div>
        </li>
      </ul>

      <footer class="order-pager">
        <button
          data-testid="orders-prev"
          class="page-btn"
          :disabled="currentPage <= 1"
          @click="go(currentPage - 1)"
        >上一页</button>
        <span class="page-info">第 {{ currentPage }} / {{ totalPages }} 页</span>
        <button
          data-testid="orders-next"
          class="page-btn"
          :disabled="currentPage >= totalPages"
          @click="go(currentPage + 1)"
        >下一页</button>
      </footer>
    </template>

    <div v-else data-testid="orders-empty" class="orders-empty">
      {{ activeTab === 'ALL' ? '暂无订单' : `「${activeLabel}」里还没有订单` }}
    </div>
  </section>
</template>

<style scoped>
.orders-page {
  max-width: 48rem;
  margin: 0 auto;
  background: #ffffff;
  border-radius: 18px;
  border: 1px solid var(--border-soft);
  padding: 1.4rem;
  box-shadow: var(--shadow-card);
}
.orders-page h2 {
  margin: 0 0 0.85rem;
  font-weight: 800;
}
.orders-tabs {
  display: flex;
  flex-wrap: wrap;
  gap: 0.45rem;
  margin-bottom: 0.9rem;
  border-bottom: 1px solid #f0f1f5;
  padding-bottom: 0.65rem;
}
.orders-tab {
  border: none;
  background: #f5f6f8;
  color: var(--text-secondary);
  border-radius: 999px;
  padding: 0.38rem 0.95rem;
  font-size: 0.86rem;
  font-weight: 600;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  gap: 0.3rem;
  white-space: nowrap;
}
.orders-tab.active {
  background: var(--brand-gradient);
  color: #ffffff;
  font-weight: 700;
  box-shadow: 0 3px 10px rgba(255, 69, 0, 0.22);
}
.tab-count {
  font-size: 0.72rem;
  opacity: 0.85;
}
.tab-hint {
  margin: 0 0 0.75rem;
  font-size: 0.8rem;
  color: #999;
}
.order-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 0.7rem;
}
.order-row {
  display: flex;
  flex-direction: column;
  align-items: stretch;
  gap: 0.45rem;
  padding: 0.9rem 1rem;
  border: 1px solid #f0f0f0;
  border-radius: 10px;
  cursor: pointer;
  transition: box-shadow 0.12s ease;
}
.order-row:hover {
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.08);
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
.order-shop-thumb {
  flex-shrink: 0;
  width: 2.6rem;
  height: 2.6rem;
  border-radius: 8px;
  background: #fff4ec;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 1.4rem;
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
.order-pager {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 1rem;
  margin-top: 1rem;
}
.page-btn {
  border: 1px solid #ddd;
  background: #fff;
  border-radius: 999px;
  padding: 0.35rem 1rem;
  cursor: pointer;
  color: #444;
}
.page-btn:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}
.page-info {
  color: #999;
  font-size: 0.9rem;
}
.orders-empty {
  text-align: center;
  color: #999;
  padding: 2.5rem 0;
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
.page-note {
  margin: 0 0 0.75rem;
  color: #e34d1c;
  font-size: 0.9rem;
}
@media (max-width: 520px) {
  .orders-page {
    padding: 1rem;
  }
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
