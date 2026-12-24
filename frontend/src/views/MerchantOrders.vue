<script setup>
import { onMounted, ref } from 'vue'
import { acceptOrder, listMerchantOrders, listMerchantRefunds, decideMerchantRefund } from '@/api/order'
import { formatMoney } from '@/utils/format'


const STATUS_TEXT = {
  CREATED: '待接单',
  ACCEPTED: '已接单',
  DELIVERING: '配送中',
  DELIVERED: '已送达',
  COMPLETED: '已完成',
  CANCELLED: '已取消',
}
const STATUS_OPTIONS = Object.keys(STATUS_TEXT)

const orders = ref([])
const message = ref('')
const refunds = ref([])
const selectedStatus = ref('')
const startTime = ref('')
const endTime = ref('')
const currentPage = ref(1)
const totalPages = ref(1)

function statusText(status) {
  return STATUS_TEXT[status] || status
}


function canAccept(order) {
  return order.status === 'CREATED' && order.paymentStatus === 'PAID'
}

//分页、状态、时间查询参数
function query(page) {
  const params = { page, size: 20 }
  if (selectedStatus.value) params.status = selectedStatus.value
  if (startTime.value) params.startTime = startTime.value
  if (endTime.value) params.endTime = endTime.value
  return params
}

async function load(page = 1) {
  try {
    const [orderData,refundData]=await Promise.all([listMerchantOrders(query(page)),listMerchantRefunds()])
    orders.value=orderData?.items ?? (Array.isArray(orderData) ? orderData : [])
    currentPage.value = orderData?.page ?? page
    totalPages.value = orderData?.totalPages ?? 1
    refunds.value=refundData||[]
  } catch (error) {
    message.value = error?.message || '加载订单失败'
  }
}

function applyFilters() {
  load(1)
}

function go(page) {
  if (page < 1 || page > totalPages.value) return
  load(page)
}

async function accept(order) {
  message.value = ''
  try {
    const res = await acceptOrder(order.id)
    order.status = res?.status || 'ACCEPTED'
  } catch (error) {
    message.value = error?.message || '接单失败，请稍后重试'
  }
}

// 完成路径是「骑手送达 → 顾客确认收货」，商家不能直接完成，这里只说明流程。
function complete(order) {
  message.value = `订单 ${order.orderNo} 需骑手送达后由顾客确认收货才能完成`
}

onMounted(() => load(1))
async function decideRefund(r,status){try{const x=await decideMerchantRefund(r.id,status);r.status=x.status}catch(e){message.value=e?.message||'退款处理失败'}}
</script>

<template>
  <section class="console">
    <h2>订单管理</h2>

    <p v-if="message" class="console-message">{{ message }}</p>

    <div class="mo-kpis">
      <div class="mo-kpi">
        <span>本页订单</span>
        <strong class="num">{{ orders.length }}</strong>
      </div>
      <div class="mo-kpi accent">
        <span>待接单</span>
        <strong class="num">{{ orders.filter((o) => canAccept(o)).length }}</strong>
      </div>
      <div class="mo-kpi">
        <span>进行中</span>
        <strong class="num">{{ orders.filter((o) => o.status === 'ACCEPTED' || o.status === 'DELIVERING').length }}</strong>
      </div>
      <div class="mo-kpi">
        <span>本页金额</span>
        <strong class="num">¥{{ formatMoney(orders.reduce((s, o) => s + (Number(o.totalAmount) || 0), 0)) }}</strong>
      </div>
    </div>

    <div class="order-filters">
      <label for="order-mgmt-status">状态</label>
      <select
        id="order-mgmt-status"
        v-model="selectedStatus"
        data-testid="order-mgmt-status"
        class="status-select"
        @change="applyFilters"
      >
        <option value="">全部</option>
        <option v-for="s in STATUS_OPTIONS" :key="s" :value="s">{{ statusText(s) }}</option>
      </select>
      <label for="order-mgmt-start">起</label>
      <input
        id="order-mgmt-start"
        v-model="startTime"
        data-testid="order-mgmt-start"
        type="datetime-local"
        @change="applyFilters"
      />
      <label for="order-mgmt-end">止</label>
      <input
        id="order-mgmt-end"
        v-model="endTime"
        data-testid="order-mgmt-end"
        type="datetime-local"
        @change="applyFilters"
      />
    </div>

    <ul v-if="orders.length" class="order-list">
        <li
          v-for="order in orders"
          :key="order.id"
          :data-testid="`order-mgmt-item-${order.id}`"
          class="order-row"
        >
          <div class="order-main">
            <div class="order-head-line">
              <span class="order-no num">{{ order.orderType === 'POINTS_REDEMPTION' ? '积分兑换 · ' : '' }}{{ order.orderNo }}</span>
              <span class="order-status" :class="`st-${(order.status || '').toLowerCase()}`">{{ statusText(order.status) }}</span>
              <span class="pay-tag" :class="order.paymentStatus === 'PAID' ? 'paid' : 'unpaid'">
                {{ order.paymentStatus === 'PAID' ? '已支付' : '未支付' }}
              </span>
            </div>
            <span v-if="order.createdAt" class="order-sub-time num">{{ new Date(order.createdAt).toLocaleString() }}</span>
          </div>
          <div class="order-amount num">¥{{ formatMoney(order.totalAmount) }}</div>
          <div class="order-actions">
            <!-- 只看 status 不够：支付后 status 仍是 CREATED，必须同时看 paymentStatus -->
            <button
              v-if="canAccept(order)"
              class="primary-btn small"
              :data-testid="`order-mgmt-accept-${order.id}`"
              @click="accept(order)"
            >接单</button>
            <span
              v-else-if="order.status === 'CREATED'"
              :data-testid="`order-mgmt-unpaid-${order.id}`"
              class="order-hint"
            >等待顾客支付</span>
            <button
              v-if="order.status === 'ACCEPTED'"
              class="primary-btn small"
              :data-testid="`order-mgmt-complete-${order.id}`"
              @click="complete(order)"
            >完成</button>
            <span v-if="order.status === 'ACCEPTED'" class="order-hint">送达后由顾客确认收货</span>
            <RouterLink
              v-if="order.status !== 'CANCELLED'"
              :to="`/merchant/orders/${order.id}/map`"
              class="map-link"
              :data-testid="`order-mgmt-map-${order.id}`"
            >查看配送</RouterLink>
          </div>
        </li>
      </ul>
    <div v-else data-testid="order-mgmt-empty" class="orders-empty">暂无订单</div>

    <footer v-if="totalPages > 1" class="order-pager">
      <button
        data-testid="order-mgmt-prev"
        class="page-btn"
        :disabled="currentPage <= 1"
        @click="go(currentPage - 1)"
      >上一页</button>
      <span class="page-info">第 {{ currentPage }} / {{ totalPages }} 页</span>
      <button
        data-testid="order-mgmt-next"
        class="page-btn"
        :disabled="currentPage >= totalPages"
        @click="go(currentPage + 1)"
      >下一页</button>
    </footer>

    <section class="refund-panel">
      <div class="refund-panel-head">
        <h2>历史退款申请</h2>
        <RouterLink to="/merchant/refunds" class="v2-refund-link">前往钱包退款审批 ›</RouterLink>
      </div>
      <div v-if="!refunds.length" class="orders-empty">暂无退款申请</div>
      <div v-for="r in refunds" :key="r.id" class="order-row refund-row-card">
        <div class="order-main">
          <strong class="num">订单 #{{ r.orderId }} · ¥{{ formatMoney(r.amount) }}</strong>
          <span class="refund-reason">{{ r.reason }}</span>
        </div>
        <span class="order-status" :class="`st-${(r.status || '').toLowerCase()}`">
          {{ r.status === 'PENDING' ? '待审核' : r.status === 'APPROVED' ? '已批准' : r.status === 'REJECTED' ? '已拒绝' : r.status }}
        </span>
        <div v-if="r.status === 'PENDING'" class="order-actions">
          <button class="primary-btn small" @click="decideRefund(r, 'APPROVED')">批准</button>
          <button class="reject-btn" @click="decideRefund(r, 'REJECTED')">拒绝</button>
        </div>
      </div>
    </section>
  </section>
</template>

<style scoped>
.console {
  max-width: 52rem;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 1rem;
}
.console h2 {
  margin: 0;
}
.console-message {
  margin: 0;
  color: #ff6a00;
  font-weight: 600;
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
  background: #fff;
  border-radius: var(--card-radius);
  padding: 0.8rem 1rem;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.05);
  display: flex;
  align-items: center;
  gap: 1rem;
  flex-wrap: wrap;
}
.order-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
}
.order-no {
  font-weight: 600;
}
.order-status {
  align-self: flex-start;
  font-size: 0.78rem;
  background: #fff4ec;
  color: #ff6a00;
  border-radius: 999px;
  padding: 0.1rem 0.5rem;
}
.order-amount {
  color: #ff2f00;
  font-weight: 700;
}
.order-actions {
  display: flex;
  align-items: center;
  gap: 0.5rem;
}
.order-hint {
  color: #aaa;
  font-size: 0.78rem;
}
.map-link {
  display: inline-flex;
  align-items: center;
  border: 1px solid #cfe3ff;
  border-radius: 999px;
  padding: 0.28rem 0.8rem;
  background: #f3f9ff;
  color: #1a6fd6;
  font-size: 0.78rem;
  font-weight: 600;
  text-decoration: none;
  white-space: nowrap;
}
.mo-kpis {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 0.65rem;
}
.mo-kpi {
  background: #ffffff;
  border: 1px solid var(--border-soft);
  border-radius: 13px;
  padding: 0.8rem 0.95rem;
  box-shadow: var(--shadow-card);
}
.mo-kpi.accent {
  background: #fff7f2;
  border-color: #ffe0cc;
}
.mo-kpi span {
  display: block;
  font-size: 0.76rem;
  color: var(--text-muted);
}
.mo-kpi strong {
  display: block;
  margin-top: 0.2rem;
  font-size: 1.25rem;
  color: var(--text-primary);
}
.mo-kpi.accent strong {
  color: var(--brand-primary);
}
.order-head-line {
  display: flex;
  align-items: center;
  gap: 0.45rem;
  flex-wrap: wrap;
}
.order-sub-time {
  font-size: 0.76rem;
  color: var(--text-muted);
}
.pay-tag {
  font-size: 0.72rem;
  font-weight: 600;
  padding: 0.1rem 0.48rem;
  border-radius: 999px;
}
.pay-tag.paid {
  background: #edf9f0;
  color: #1f7a3e;
}
.pay-tag.unpaid {
  background: #f2f4f7;
  color: #6b7280;
}
.order-status.st-completed,
.order-status.st-approved {
  background: #edf9f0;
  color: #1f7a3e;
}
.order-status.st-accepted,
.order-status.st-delivering,
.order-status.st-delivered {
  background: #edf5ff;
  color: #1664d6;
}
.order-status.st-cancelled,
.order-status.st-rejected {
  background: #f2f4f7;
  color: #6b7280;
}
.refund-panel {
  margin-top: 0.5rem;
  display: flex;
  flex-direction: column;
  gap: 0.65rem;
}
.refund-panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.5rem;
}
.v2-refund-link {
  font-size: 0.82rem;
  font-weight: 600;
  color: var(--brand-primary);
  text-decoration: none;
}
.refund-reason {
  font-size: 0.84rem;
  color: var(--text-secondary);
}
.reject-btn {
  border: 1px solid #ffd5cc;
  background: #fff3f0;
  color: #cf1322;
  border-radius: 999px;
  padding: 0.35rem 0.95rem;
  font-size: 0.86rem;
  font-weight: 600;
  cursor: pointer;
}
.primary-btn {
  border: none;
  background: var(--brand-gradient);
  color: #ffffff;
  font-weight: 600;
  border-radius: 999px;
  padding: 0.46rem 1.15rem;
  cursor: pointer;
  box-shadow: 0 4px 10px rgba(255, 85, 0, 0.2);
}
@media (max-width: 640px) {
  .mo-kpis {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
.primary-btn.small {
  padding: 0.35rem 1rem;
  font-size: 0.9rem;
}
.orders-empty {
  color: #aaa;
  text-align: center;
  padding: 2rem 0;
}
.order-filters {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  flex-wrap: wrap;
  font-size: 0.85rem;
  color: #666;
}
.order-filters select,
.order-filters input {
  border: 1px solid #eee;
  border-radius: 8px;
  padding: 0.35rem 0.5rem;
  font: inherit;
}
.order-pager {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 0.8rem;
}
.page-btn {
  border: 1px solid #eee;
  background: #fff;
  border-radius: 999px;
  padding: 0.35rem 1rem;
  cursor: pointer;
}
.page-btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
.page-info {
  color: #999;
  font-size: 0.85rem;
}
</style>
