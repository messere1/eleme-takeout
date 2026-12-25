<script setup>
import { chatEnabled } from '@/domain/chat'
import { onMounted, ref } from 'vue'
import { claimOrder, deliverOrder, listRiderAvailable, listRiderOrders } from '@/api/order'

const available = ref([])
const mine = ref([])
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
        <p class="rider-sub">实时查看附近待配送订单并更新送达进度</p>
      </div>
      <div class="head-actions">
        <button type="button" class="refresh-btn" :disabled="loading" @click="load">刷新列表</button>
        <RouterLink v-if="chatEnabled" to="/rider/messages" class="rider-msg-link" data-testid="rider-messages-link">
          联系顾客 / 消息
        </RouterLink>
      </div>
    </header>

    <div class="stat-strip">
      <div class="stat-card">
        <span class="stat-label">可接订单</span>
        <strong class="stat-num">{{ available.length }}</strong>
      </div>
      <div class="stat-card">
        <span class="stat-label">我的配送任务</span>
        <strong class="stat-num">{{ mine.length }}</strong>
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
            <strong class="order-no">{{ o.orderNo }}</strong>
            <span class="task-meta">{{ o.deliveryAddress || o.address || '待取餐配送' }}</span>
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
        <span class="panel-count">{{ mine.length }} 单</span>
      </div>
      <p v-if="!loading && !mine.length" class="empty-tip" data-testid="rider-mine-empty">
        暂无配送任务
      </p>
      <div v-else class="task-list">
        <article
          v-for="o in mine"
          :key="o.id"
          class="task-card"
          :data-testid="`rider-mine-${o.id}`"
        >
          <div class="task-info">
            <div class="task-title">
              <strong class="order-no">{{ o.orderNo }}</strong>
              <span class="status-pill" :class="{ active: o.status === 'DELIVERING' }">
                {{ statusText(o.status) }}
              </span>
            </div>
            <span class="task-meta">{{ o.deliveryAddress || o.address || '按订单地址配送' }}</span>
          </div>
          <button
            v-if="o.status === 'DELIVERING'"
            type="button"
            class="deliver-btn"
            :data-testid="`rider-deliver-${o.id}`"
            @click="deliver(o)"
          >确认送达</button>
        </article>
      </div>
    </section>
  </section>
</template>

<style scoped>
.rider-page {
  max-width: 52rem;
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
  font-weight: 500;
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
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.75rem;
}
.stat-card {
  background: #ffffff;
  border: 1px solid var(--border-soft);
  border-radius: 14px;
  padding: 1rem 1.2rem;
  box-shadow: var(--shadow-card);
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
}
.stat-label {
  font-size: 0.8rem;
  color: var(--text-muted);
}
.stat-num {
  font-family: var(--font-num);
  font-variant-numeric: tabular-nums;
  font-size: 1.6rem;
  font-weight: 700;
  color: var(--brand-primary);
}
.panel {
  background: #ffffff;
  border: 1px solid var(--border-soft);
  border-radius: 16px;
  padding: 1.2rem 1.35rem;
  box-shadow: var(--shadow-card);
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
}
.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.panel-head h3 {
  margin: 0;
  font-size: 1.02rem;
}
.panel-count {
  font-size: 0.8rem;
  color: var(--text-muted);
}
.task-list {
  display: flex;
  flex-direction: column;
  gap: 0.65rem;
}
.task-card {
  border: 1px solid #eff0f4;
  background: #fafbfc;
  border-radius: 12px;
  padding: 0.9rem 1rem;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.85rem;
  flex-wrap: wrap;
}
.task-info {
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
  min-width: 0;
}
.task-title {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  flex-wrap: wrap;
}
.order-no {
  font-family: var(--font-num);
  font-variant-numeric: tabular-nums;
  font-size: 0.94rem;
  font-weight: 600;
}
.task-meta {
  font-size: 0.82rem;
  color: var(--text-muted);
}
.status-pill {
  font-size: 0.74rem;
  padding: 0.12rem 0.5rem;
  border-radius: 999px;
  background: #eef0f4;
  color: var(--text-secondary);
}
.status-pill.active {
  background: #fff2e8;
  color: var(--brand-primary);
  font-weight: 600;
}
.primary-btn,
.deliver-btn {
  border: 0;
  border-radius: 999px;
  padding: 0.45rem 1.15rem;
  font-size: 0.84rem;
  font-weight: 600;
  color: #ffffff;
  cursor: pointer;
}
.primary-btn {
  background: var(--brand-gradient);
}
.deliver-btn {
  background: #169c53;
}
.state-tip,
.empty-tip {
  margin: 0;
  text-align: center;
  color: var(--text-muted);
  padding: 1.25rem 0;
  font-size: 0.88rem;
}
.error-banner {
  margin: 0;
  padding: 0.6rem 0.9rem;
  border-radius: 10px;
  background: #fff3f0;
  border: 1px solid #ffd5cc;
  color: #cf341c;
  font-size: 0.86rem;
}
</style>
