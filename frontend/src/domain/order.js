// 订单领域规则：状态文案、列表页签分类、评价窗口、可执行操作。
// 页面只消费这些纯函数/策略表，不在 SFC 内散落 if/else 判断。

export const REVIEW_WINDOW_DAYS = 7
export const REVIEW_WINDOW_MS = REVIEW_WINDOW_DAYS * 24 * 60 * 60 * 1000

// 订单状态取值（后端不产生 PENDING）。
export const ORDER_STATUS_TEXT = {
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

export function orderStatusText(status) {
  return ORDER_STATUS_TEXT[status] || status
}

export const ORDER_TABS = [
  { key: 'ALL', label: '全部订单' },
  { key: 'TO_RECEIVE', label: '待收货/使用' },
  { key: 'TO_REVIEW', label: '待评价' },
  { key: 'AFTER_SALE', label: '退款/取消' },
]

export const ORDER_TAB_KEYS = ORDER_TABS.map((tab) => tab.key)

export function normalizeOrderTab(value) {
  const key = String(value || '').toUpperCase()
  return ORDER_TAB_KEYS.includes(key) ? key : 'ALL'
}

export function orderTabLabel(key) {
  return ORDER_TABS.find((tab) => tab.key === key)?.label || ''
}

export function isAfterSale(order) {
  return order.status === 'CANCELLED' || String(order.status).startsWith('REFUND')
}

export function isToReceive(order) {
  return ['CREATED', 'ACCEPTED', 'DELIVERING', 'DELIVERED'].includes(order.status)
}

// 完成时间：优先用 V2 评价状态里给的完成时间，其次订单上的字段。
export function completedAt(order, reviewMap = {}) {
  const status = reviewMap[order.id] || {}
  return status.completedAt || order.completedAt || order.paidAt || order.createdAt
}

export function isReviewed(order, reviewMap = {}) {
  return Boolean(reviewMap[order.id]?.reviewed)
}

export function withinReviewWindow(order, reviewMap = {}, now = Date.now()) {
  const time = completedAt(order, reviewMap)
  if (!time) return true
  const ms = now - new Date(time).getTime()
  return Number.isNaN(ms) ? true : ms <= REVIEW_WINDOW_MS
}

export function isToReview(order, reviewMap = {}, now = Date.now()) {
  return order.status === 'COMPLETED' && !isReviewed(order, reviewMap) && withinReviewWindow(order, reviewMap, now)
}

/** 评价状态：reviewed 已评价 / none 可评价 / closed 超时关闭 / '' 不适用 */
export function reviewState(order, reviewMap = {}, now = Date.now()) {
  if (order.status !== 'COMPLETED') return ''
  if (isReviewed(order, reviewMap)) return 'reviewed'
  return withinReviewWindow(order, reviewMap, now) ? 'none' : 'closed'
}

export function canCancelOrder(order) {
  return order.status === 'CREATED' && order.paymentStatus !== 'PAID'
}

/** 支付只对未支付订单开放；已支付但尚未接单的订单不能再付款。 */
export function canPayOrder(order) {
  return Boolean(order) && order.paymentStatus !== 'PAID' && order.status === 'CREATED'
}

export function canConfirmOrder(order) {
  return order.status === 'DELIVERED'
}

// 页签 -> 订单过滤策略（策略表，新增页签只需登记一条策略）。
export const ORDER_TAB_FILTERS = {
  ALL: () => true,
  TO_RECEIVE: (order) => isToReceive(order),
  TO_REVIEW: (order, reviewMap, now) => isToReview(order, reviewMap, now),
  AFTER_SALE: (order) => isAfterSale(order),
}

export function sortOrdersByCreatedDesc(orders) {
  return [...orders].sort((a, b) => String(b.createdAt || '').localeCompare(String(a.createdAt || '')))
}

/** 按页签过滤订单；reviewMap 为 V2 评价状态映射。 */
export function filterOrdersByTab(tab, orders, { reviewMap = {}, now = Date.now() } = {}) {
  const strategy = ORDER_TAB_FILTERS[normalizeOrderTab(tab)] || ORDER_TAB_FILTERS.ALL
  return orders.filter((order) => strategy(order, reviewMap, now))
}

/** 「我的」页订单入口计数（保持该页按创建时间统计的评价口径）。 */
export function summarizeOrderCounts(orders, now = Date.now()) {
  const completed = orders.filter((order) => order.status === 'COMPLETED')
  return {
    all: orders.length,
    toReceive: orders.filter(isToReceive).length,
    toReview: completed.filter(
      (order) => now - new Date(order.createdAt || 0).getTime() <= REVIEW_WINDOW_MS,
    ).length,
    afterSale: orders.filter(isAfterSale).length,
  }
}
