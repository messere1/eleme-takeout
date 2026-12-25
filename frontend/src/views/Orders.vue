<script setup>
import { writeWallet } from '@/api/wallet'
// 订单列表：顶部四个分类页签直接切换（全部 / 待收货·使用 / 待评价 / 退款·取消）。
// 说明：V1 订单接口只能按单一状态过滤，为了让「全部」不重复、顺序稳定，
// 这里一次性拉全量订单，分类与分页都在前端完成（已完成订单的评价状态通过单单评价接口查询）。
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { cancelOrder, confirmOrder, getOrder, listOrders } from '@/api/order'
import { getOrderReview } from '@/api/v2/reviews'
import OrderCard from '@/components/order/OrderCard.vue'
import { useNow } from '@/composables/useNow'
import {
  ORDER_TABS,
  REVIEW_WINDOW_DAYS,
  canCancelOrder,
  canConfirmOrder,
  filterOrdersByTab,
  normalizeOrderTab,
  orderTabLabel,
  reviewState as orderReviewState,
  sortOrdersByCreatedDesc,
} from '@/domain/order'
import { errorMessage, isAuthError } from '@/utils/errors'
import { formatDuration } from '@/utils/format'

const router = useRouter()
const route = useRoute()

const PAGE_SIZE = 10
const TABS = ORDER_TABS

const orders = ref([])
const reviewMap = ref({})
// 订单列表接口不返回商品明细，按当前页订单逐个取详情（最多 10 单）补齐「点了什么」。
const itemMap = ref({})
const activeTab = ref(normalizeOrderTab(route.query.tab))
const currentPage = ref(1)
const loading = ref(false)
const loadError = ref('')

const sortedOrders = computed(() => sortOrdersByCreatedDesc(orders.value))

const buckets = computed(() => {
  const context = { reviewMap: reviewMap.value, now: Date.now() }
  return {
    ALL: sortedOrders.value,
    TO_RECEIVE: filterOrdersByTab('TO_RECEIVE', sortedOrders.value, context),
    TO_REVIEW: filterOrdersByTab('TO_REVIEW', sortedOrders.value, context),
    AFTER_SALE: filterOrdersByTab('AFTER_SALE', sortedOrders.value, context),
  }
})

const visibleOrders = computed(() => {
  const list = buckets.value[activeTab.value] || []
  const start = (currentPage.value - 1) * PAGE_SIZE
  return list.slice(start, start + PAGE_SIZE)
})

const totalPages = computed(() => Math.max(1, Math.ceil((buckets.value[activeTab.value] || []).length / PAGE_SIZE)))

const activeLabel = computed(() => orderTabLabel(activeTab.value))

function switchTab(key) {
  if (activeTab.value === key) return
  activeTab.value = key
  currentPage.value = 1
}

// 从「我的」页点订单分类进来时，按 query 选中对应页签
watch(
  () => route.query.tab,
  (value) => {
    const next = normalizeOrderTab(value)
    if (next !== activeTab.value) {
      activeTab.value = next
      currentPage.value = 1
    }
  },
)

function reviewState(order) {
  return orderReviewState(order, reviewMap.value)
}

async function cancelRow(order) {
  loadError.value = ''
  try {
    const res = await cancelOrder(order.id)
    order.status = res?.status || 'CANCELLED'
  } catch (error) {
    loadError.value = errorMessage(error, '取消失败，请稍后重试')
  }
}

async function confirmRow(order) {
  // 后端确认收货只接受 DELIVERED → COMPLETED，状态不对时不发请求，避免无意义的 409
  if (!canConfirmOrder(order)) return
  loadError.value = ''
  try {
    const res = order.settlementMode === "WALLET" ? await writeWallet(`/orders/${order.id}/confirm`) : await confirmOrder(order.id)
    order.status = res?.status || 'COMPLETED'
  } catch (error) {
    loadError.value = errorMessage(error, '确认失败，请稍后重试')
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

watch(visibleOrders, (list) => {
  if (list.length) loadItems(list)
})

async function loadReviewStatus(list) {
  const completed = list.filter((o) => o.status === 'COMPLETED')
  if (!completed.length) {
    reviewMap.value = {}
    return
  }
  const entries = await Promise.all(
    completed.map(async (order) => {
      const completedAt = order.completedAt || order.paidAt || order.createdAt
      try {
        const review = await getOrderReview(order.id)
        return [
          order.id,
          {
            reviewed: Boolean(review),
            reviewId: review?.reviewId ?? review?.id ?? null,
            completedAt,
          },
        ]
      } catch {
        return [order.id, { reviewed: false, reviewId: null, completedAt }]
      }
    }),
  )
  reviewMap.value = Object.fromEntries(entries)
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
    if (isAuthError(error)) {
      router.push('/login')
      return
    }
    loadError.value = '无法加载订单：' + errorMessage(error, '请确认已登录且后端服务正常')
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

// 待支付订单倒计时：1 秒刷新一次，测试环境不启动定时器。
const { now } = useNow(1000)

function countdownText(order) {
  if (order.status !== 'CREATED' || order.paymentStatus === 'PAID') return ''
  if (!order.paymentDeadline) return ''
  const remain = new Date(order.paymentDeadline).getTime() - now.value
  if (Number.isNaN(remain)) return ''
  if (remain <= 0) return '已超时，等待自动取消'
  return `距自动取消 ${formatDuration(Math.floor(remain / 1000))}`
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
        <OrderCard
          v-for="order in visibleOrders"
          :key="order.id"
          :order="order"
          :items="itemsOf(order)"
          :items-loaded="Boolean(itemMap[order.id])"
          :review-state="reviewState(order)"
          :countdown="countdownText(order)"
          :can-cancel="canCancelOrder(order)"
          @open="goDetail"
          @cancel="cancelRow"
          @confirm="confirmRow"
          @review="goReview"
        />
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
.page-note {
  margin: 0 0 0.75rem;
  color: #e34d1c;
  font-size: 0.9rem;
}
@media (max-width: 560px) {
  .orders-page {
    padding: 0.85rem 0.75rem;
    border-radius: 14px;
  }
  .orders-tabs {
    flex-wrap: nowrap;
    overflow-x: auto;
    scrollbar-width: none;
    gap: 0.35rem;
  }
  .orders-tabs::-webkit-scrollbar { display: none; }
  .orders-tab {
    flex-shrink: 0;
    padding: 0.32rem 0.75rem;
    font-size: 0.82rem;
  }
}
</style>
