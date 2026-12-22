<script setup>
import { computed, onMounted, ref } from 'vue'
import { claimOrder, deliverOrder, listRiderAvailable, listRiderOrders } from '@/api/order'
import { formatDateTime, formatMoney } from '@/utils/format'

const available = ref([])
const mine = ref([])
const mineFilter = ref('ALL')
const message = ref('')
const loading = ref(true)

const STATUS_TEXT = {
  CREATED: '待接单',
  ACCEPTED: '待取餐',
  DELIVERING: '配送中',
  DELIVERED: '已送达',
  COMPLETED: '已完成',
  CANCELLED: '已取消',
}

function statusText(status) {
  return STATUS_TEXT[status] || status
}

const deliveringCount = computed(() => mine.value.filter((o) => o.status === 'DELIVERING').length)
const completedCount = computed(() => mine.value.filter((o) => o.status === 'DELIVERED' || o.status === 'COMPLETED').length)
const filteredMine = computed(() => {
  if (mineFilter.value === 'DELIVERING') return mine.value.filter((o) => o.status === 'DELIVERING')
  if (mineFilter.value === 'DONE') return mine.value.filter((o) => o.status === 'DELIVERED' || o.status === 'COMPLETED')
  return mine.value
})

async function load() {
  loading.value = true
  try {
    ;[available.value, mine.value] = await Promise.all([listRiderAvailable(), listRiderOrders()])
  } catch (e) {
    message.value = e?.message || '加载失败，请稍后重试'
  } finally {
    loading.value = false
  }
}

async function claim(order) {
  message.value = ''
  try {
    await claimOrder(order.id)
  } catch (e) {
    message.value = e?.message || '接单失败，请稍后重试'
  } finally {
    await load()
  }
}

async function deliver(order) {
  message.value = ''
  try {
    await deliverOrder(order.id)
  } catch (e) {
    message.value = e?.message || '更新配送状态失败'
  } finally {
    await load()
  }
}

onMounted(load)
</script>

<template>
  <section class="rider-page">
    <header class="rider-head">
      <div>
        <h2>骑手配送台</h2>
        <p class="rider-sub">实时查看附近待配送订单、收货信息与送达进度</p>
      </div>
      <div class="head-actions">
        <button type="button" class="refresh-btn" :disabled="loading" @click="load">刷新列表</button>
        <RouterLink to="/rider/messages" class="rider-msg-link" data-testid="rider-messages-link">
          联系顾客 / 消息
        </RouterLink>
      </div>
    </header>

    <div class="stat-strip">
      <div class="stat-card accent">
        <span class="stat-label">抢单大厅</span>
        <strong class="stat-num num">{{ available.length }}</strong>
      </div>
      <div class="stat-card">
        <span class="stat-label">配送中</span>
        <strong class="stat-num num">{{ deliveringCount }}</strong>
      </div>
      <div class="stat-card">
        <span class="stat-label">已送达 / 完成</span>
        <strong class="stat-num num">{{ completedCount }}</strong>
      </div>
    </div>

    <p v-if="loading" class="state-tip">加载中…</p>
    <p v-if="message" class="error-banner">{{ message }}</p>

    <section class="panel">
      <div class="panel-head">
        <h3>可接订单</h3>
        <span class="panel-count">{{ available.length }} 单</span>
      </div>
      <p v-if="!loading && !available.length" class="empty-tip" data-testid="rider-available-empty">
        暂无可接订单
      </p>
      <div v-else class="task-list">
        <article
          v-for="o in available"
          :key="o.id"
          class="task-card"
          :data-testid="`rider-available-${o.id}`"
        >
          <div class="task-info">
            <div class="task-title">
              <strong class="order-no num">{{ o.orderNo }}</strong>
              <span v-if="o.totalAmount != null" class="amount-chip num">订单 ¥{{ formatMoney(o.totalAmount) }}</span>
            </div>
            <span class="task-meta">送往：{{ o.deliveryAddress || o.address || '待取餐配送' }}</span>
            <span v-if="o.createdAt" class="task-time">下单时间 {{ formatDateTime(o.createdAt) }}</span>
          </div>
          <button
            type="button"
            class="primary-btn"
            :data-testid="`rider-claim-${o.id}`"
            @click="claim(o)"
          >立即接单</button>
        </article>
      </div>
    </section>

    <section class="panel">
      <div class="panel-head">
        <h3>我的配送</h3>
        <div class="filter-pills">
          <button
            v-for="f in [{ k: 'ALL', l: `全部 (${mine.length})` }, { k: 'DELIVERING', l: `配送中 (${deliveringCount})` }, { k: 'DONE', l: `已送达 (${completedCount})` }]"
            :key="f.k"
            type="button"
            class="f-pill"
            :class="{ active: mineFilter === f.k }"
            @click="mineFilter = f.k"
          >{{ f.l }}</button>
        </div>
      </div>
      <p v-if="!loading && !filteredMine.length" class="empty-tip" data-testid="rider-mine-empty">
        暂无配送任务
      </p>
      <div v-else class="task-list">
        <article
          v-for="o in filteredMine"
          :key="o.id"
          class="task-card"
          :data-testid="`rider-mine-${o.id}`"
        >
          <div class="task-info">
            <div class="task-title">
              <strong class="order-no num">{{ o.orderNo }}</strong>
              <span class="status-pill" :class="`st-${(o.status || '').toLowerCase()}`">
                {{ statusText(o.status) }}
              </span>
              <span v-if="o.totalAmount != null" class="amount-chip num">¥{{ formatMoney(o.totalAmount) }}</span>
            </div>
            <span class="task-meta">地址：{{ o.deliveryAddress || o.address || '按订单地址配送' }}</span>
            <div v-if="o.recipientName || o.recipientPhone || o.createdAt" class="task-extra">
              <span v-if="o.recipientName">收货人：{{ o.recipientName }}</span>
              <span v-if="o.recipientPhone" class="num">电话：{{ o.recipientPhone }}</span>
              <span v-if="o.createdAt">{{ formatDateTime(o.createdAt) }}</span>
            </div>
          </div>
          <div class="task-actions">
            <RouterLink
              :to="`/rider/orders/${o.id}/map`"
              class="map-link"
              :data-testid="`rider-map-${o.id}`"
            >配送地图</RouterLink>
            <button
              v-if="o.status === 'DELIVERING'"
              type="button"
              class="deliver-btn"
              :data-testid="`rider-deliver-${o.id}`"
              @click="deliver(o)"
            >确认送达</button>
          </div>
        </article>
      </div>
    </section>
  </section>
</template>

<style scoped>
.rider-page {
  max-width: 54rem;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 1rem;
}
.rider-head {
  background: #ffffff;
  border: 1px solid var(--border-soft);
  border-radius: 16px;
  padding: 1.25rem 1.4rem;
  box-shadow: var(--shadow-card);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 1rem;
  flex-wrap: wrap;
}
.rider-head h2 {
  margin: 0;
  font-size: 1.25rem;
  font-weight: 700;
}
.rider-sub {
  margin: 0.25rem 0 0;
  color: var(--text-muted);
  font-size: 0.84rem;
}
.head-actions {
  display: flex;
  align-items: center;
  gap: 0.55rem;
}
.refresh-btn {
  border: 1px solid var(--border-line);
  background: #f7f8fa;
  color: var(--text-secondary);
  border-radius: 999px;
  padding: 0.42rem 0.95rem;
  font-size: 0.84rem;
  font-weight: 600;
  cursor: pointer;
}
.rider-msg-link {
  display: inline-flex;
  align-items: center;
  padding: 0.42rem 0.95rem;
  border-radius: 999px;
  background: #fff3eb;
  color: var(--brand-primary);
  text-decoration: none;
  font-size: 0.84rem;
  font-weight: 600;
}
.stat-strip {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 0.75rem;
}
.stat-card {
  background: #ffffff;
  border: 1px solid var(--border-soft);
  border-radius: 14px;
  padding: 0.95rem 1.15rem;
  box-shadow: var(--shadow-card);
  display: flex;
  flex-direction: column;
  gap: 0.2rem;
}
.stat-card.accent {
  background: linear-gradient(135deg, #fff8f2, #ffefe4);
  border-color: #ffd8be;
}
.stat-label {
  font-size: 0.8rem;
  color: var(--text-muted);
}
.stat-num {
  font-size: 1.65rem;
  font-weight: 700;
  color: var(--text-primary);
}
.stat-card.accent .stat-num {
  color: var(--brand-primary);
}
.state-tip {
  margin: 0;
  text-align: center;
  color: var(--text-muted);
}
.error-banner {
  margin: 0;
  padding: 0.65rem 0.9rem;
  border-radius: 10px;
  background: #fff2f0;
  border: 1px solid #ffccc7;
  color: #cf1322;
  font-size: 0.86rem;
}
.panel {
  background: #ffffff;
  border: 1px solid var(--border-soft);
  border-radius: 16px;
  padding: 1.15rem 1.35rem;
  box-shadow: var(--shadow-card);
  display: flex;
  flex-direction: column;
  gap: 0.8rem;
}
.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.65rem;
  flex-wrap: wrap;
}
.panel-head h3 {
  margin: 0;
  font-size: 1.02rem;
  font-weight: 600;
}
.panel-count {
  font-size: 0.8rem;
  color: var(--text-muted);
}
.filter-pills {
  display: flex;
  gap: 0.4rem;
  flex-wrap: wrap;
}
.f-pill {
  border: 1px solid var(--border-line);
  background: #ffffff;
  color: var(--text-secondary);
  border-radius: 999px;
  padding: 0.24rem 0.72rem;
  font-size: 0.78rem;
  font-weight: 600;
  cursor: pointer;
}
.f-pill.active {
  background: var(--brand-gradient);
  border-color: transparent;
  color: #ffffff;
}
.empty-tip {
  margin: 0;
  padding: 1.4rem 0;
  text-align: center;
  color: var(--text-muted);
}
.task-list {
  display: flex;
  flex-direction: column;
  gap: 0.65rem;
}
.task-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.85rem;
  padding: 0.9rem 1rem;
  border-radius: 13px;
  border: 1px solid var(--border-line);
  background: #ffffff;
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}
.task-card:hover {
  border-color: #ffd5bc;
  box-shadow: var(--shadow-card);
}
.task-info {
  display: flex;
  flex-direction: column;
  gap: 0.3rem;
  min-width: 0;
}
.task-title {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  flex-wrap: wrap;
}
.order-no {
  font-size: 0.95rem;
  color: var(--text-primary);
}
.amount-chip {
  font-size: 0.78rem;
  font-weight: 600;
  padding: 0.12rem 0.5rem;
  border-radius: 6px;
  background: #fff5ed;
  color: #d94600;
}
.status-pill {
  font-size: 0.74rem;
  font-weight: 600;
  padding: 0.14rem 0.55rem;
  border-radius: 999px;
  background: #f2f4f7;
  color: #5c6674;
}
.status-pill.st-delivering {
  background: #edf5ff;
  color: #1664d6;
}
.status-pill.st-delivered,
.status-pill.st-completed {
  background: #edf9f0;
  color: #1f7a3e;
}
.task-meta {
  font-size: 0.86rem;
  color: var(--text-secondary);
}
.task-time,
.task-extra {
  display: flex;
  gap: 0.85rem;
  flex-wrap: wrap;
  font-size: 0.78rem;
  color: var(--text-muted);
}
.primary-btn,
.deliver-btn {
  border: none;
  border-radius: 999px;
  padding: 0.52rem 1.15rem;
  font-size: 0.86rem;
  font-weight: 600;
  cursor: pointer;
  white-space: nowrap;
  flex-shrink: 0;
}
.primary-btn {
  background: var(--brand-gradient);
  color: #ffffff;
  box-shadow: 0 4px 12px rgba(255, 85, 0, 0.22);
}
.deliver-btn {
  background: #1f7a3e;
  color: #ffffff;
}
.task-actions {
  display: flex;
  flex-direction: column;
  align-items: stretch;
  gap: 0.4rem;
  flex-shrink: 0;
}
.map-link {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border: 1px solid #cfe3ff;
  border-radius: 999px;
  padding: 0.45rem 1rem;
  background: #f3f9ff;
  color: #1a6fd6;
  font-size: 0.82rem;
  font-weight: 600;
  text-decoration: none;
  white-space: nowrap;
}
@media (max-width: 600px) {
  .stat-strip {
    grid-template-columns: 1fr;
  }
  .task-card {
    flex-direction: column;
    align-items: stretch;
  }
  .primary-btn,
  .deliver-btn {
    width: 100%;
  }
}
</style>
