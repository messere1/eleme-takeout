<script setup>
import { computed, onMounted, ref } from 'vue'
import { listUsers } from '@/api/user'
import { listMerchants } from '@/api/merchant'
import { listAdminProducts, listAdminOrders, setAdminStatus, listAdminRefunds, decideRefund } from '@/api/admin'

const props = defineProps({ initialTab: { type: String, default: 'users' } })
const tab = ref(props.initialTab)
const rows = ref([])
const error = ref('')
const loading = ref(false)
const loaders = {
  users: listUsers,
  merchants: listMerchants,
  products: listAdminProducts,
  orders: listAdminOrders,
  refunds: listAdminRefunds,
}
const mask = (v) => (!v ? '' : v.length >= 7 ? `${v.slice(0, 3)}****${v.slice(-4)}` : '***')

const orderStatus = ref('')
const orderStart = ref('')
const orderEnd = ref('')
function orderQuery() {
  const p = { page: 1, size: 20 }
  if (orderStatus.value) p.status = orderStatus.value
  if (orderStart.value) p.startTime = orderStart.value
  if (orderEnd.value) p.endTime = orderEnd.value
  return p
}

async function refresh() {
  error.value = ''
  loading.value = true
  try {
    const data = tab.value === 'orders' ? await listAdminOrders(orderQuery()) : await loaders[tab.value]()
    rows.value = Array.isArray(data) ? data : data?.items ?? []
  } catch (e) {
    error.value = e?.message || '管理数据加载失败'
    rows.value = []
  } finally {
    loading.value = false
  }
}

async function toggle(row, type) {
  try {
    await setAdminStatus(type, row.id, row.enabled === false ? 'ENABLED' : 'DISABLED')
    row.enabled = !row.enabled
  } catch (e) {
    error.value = e?.message || '操作失败'
  }
}

async function decide(row, status) {
  try {
    const r = await decideRefund(row.id, status)
    row.status = r.status
  } catch (e) {
    error.value = e?.message || '处理失败'
  }
}

const ORDER_STATUS = ['CREATED', 'ACCEPTED', 'DELIVERING', 'DELIVERED', 'COMPLETED', 'CANCELLED']
const ORDER_STATUS_TEXT = {
  CREATED: '待处理',
  ACCEPTED: '已接单',
  DELIVERING: '配送中',
  DELIVERED: '已送达',
  COMPLETED: '已完成',
  CANCELLED: '已取消',
}
const PAY_STATUS_TEXT = { PAID: '已支付', UNPAID: '未支付', REFUNDED: '已退款' }
const REFUND_STATUS_TEXT = { PENDING: '待审核', APPROVED: '已批准', REJECTED: '已拒绝' }
const orderDraft = ref({})
const orderSaving = ref({})

const summaryCount = computed(() => rows.value.length)
const activeCount = computed(() => {
  if (tab.value === 'users' || tab.value === 'merchants') return rows.value.filter((r) => r.enabled !== false).length
  if (tab.value === 'products') return rows.value.filter((r) => r.status === 'ON_SALE').length
  if (tab.value === 'orders') return rows.value.filter((r) => r.paymentStatus === 'PAID').length
  return rows.value.filter((r) => r.status === 'PENDING').length
})
const activeLabel = computed(() => {
  if (tab.value === 'users' || tab.value === 'merchants') return '正常启用'
  if (tab.value === 'products') return '在售商品'
  if (tab.value === 'orders') return '已支付订单'
  return '待审核退款'
})

async function changeOrderStatus(row) {
  const next = orderDraft.value[row.id]
  if (!next || next === row.status || orderSaving.value[row.id]) return
  error.value = ''
  orderSaving.value[row.id] = true
  try {
    await setAdminStatus('orders', row.id, next)
    row.status = next
  } catch (e) {
    error.value = e?.message || '订单状态更新失败'
  } finally {
    orderSaving.value[row.id] = false
  }
}
onMounted(refresh)
</script>

<template>
  <section class="admin">
    <header class="admin-header">
      <div>
        <h2>系统管理</h2>
        <p class="admin-tip">管理员独立工作区 · 所有写操作均自动记录审计日志</p>
      </div>
      <nav class="v2-admin-nav">
        <RouterLink to="/admin" class="nav-active">基础管理</RouterLink>
        <RouterLink to="/admin/wallet" data-testid="admin-nav-wallet">钱包规则</RouterLink>
        <RouterLink to="/admin/points" data-testid="admin-nav-points">积分规则</RouterLink>
        <RouterLink to="/admin/refunds" data-testid="admin-nav-refunds">退款审批</RouterLink>
        <RouterLink to="/admin/monitor" data-testid="admin-nav-monitor">监控告警</RouterLink>
      </nav>
    </header>

    <div class="admin-kpi-bar">
      <div class="kpi-box">
        <span>当前视图记录</span>
        <strong class="num">{{ summaryCount }}</strong>
      </div>
      <div class="kpi-box accent">
        <span>{{ activeLabel }}</span>
        <strong class="num">{{ activeCount }}</strong>
      </div>
      <div class="kpi-box">
        <span>异常 / 禁用</span>
        <strong class="num">{{ Math.max(0, summaryCount - activeCount) }}</strong>
      </div>
    </div>

    <!-- 保持 5 个 tab 按钮为组件内前 5 个 button，兼容既有契约测试索引 -->
    <nav class="tabs">
      <button
        v-for="item in [{k:'users',t:'用户'},{k:'merchants',t:'商家'},{k:'products',t:'商品'},{k:'orders',t:'订单'},{k:'refunds',t:'退款'}]"
        :key="item.k"
        class="tab"
        :class="{ active: tab === item.k }"
        @click="tab = item.k; refresh()"
      >{{ item.t }}</button>
    </nav>

    <p v-if="loading" data-testid="admin-loading" class="admin-loading">加载中…</p>
    <p v-if="error" data-testid="admin-error" class="admin-error">{{ error }}</p>
    <p v-if="!loading && !error && !rows.length" data-testid="admin-empty" class="admin-empty">暂无数据</p>

    <div v-if="tab === 'orders'" class="admin-filters">
      <label for="admin-order-status-filter">状态</label>
      <select
        id="admin-order-status-filter"
        v-model="orderStatus"
        data-testid="admin-order-status-filter"
        class="status-select"
        @change="refresh"
      >
        <option value="">全部</option>
        <option v-for="s in ORDER_STATUS" :key="s" :value="s">{{ ORDER_STATUS_TEXT[s] }}</option>
      </select>
      <label for="admin-order-start">起</label>
      <input id="admin-order-start" v-model="orderStart" data-testid="admin-order-start" type="datetime-local" @change="refresh" />
      <label for="admin-order-end">止</label>
      <input id="admin-order-end" v-model="orderEnd" data-testid="admin-order-end" type="datetime-local" @change="refresh" />
    </div>

    <div class="table-wrap">
      <table v-if="tab === 'users' && rows.length" class="admin-table">
        <thead><tr><th>ID</th><th>用户名</th><th>手机号</th><th>昵称</th><th>操作</th></tr></thead>
        <tbody>
          <tr v-for="u in rows" :key="u.id">
            <td data-label="ID" class="num">#{{ u.id }}</td>
            <td data-label="用户名">
              <span class="cell-strong">{{ u.username }}</span>
              <span class="badge" :class="u.enabled === false ? 'off' : 'on'">{{ u.enabled === false ? '已禁用' : '正常' }}</span>
            </td>
            <td data-label="手机号" class="num">{{ mask(u.phone) }}</td>
            <td data-label="昵称">{{ u.nickname }}</td>
            <td data-label="操作">
              <button class="act-btn" :class="u.enabled === false ? 'enable' : 'disable'" @click="toggle(u, 'users')">
                {{ u.enabled === false ? '启用' : '禁用' }}
              </button>
            </td>
          </tr>
        </tbody>
      </table>

      <table v-else-if="tab === 'merchants' && rows.length" class="admin-table">
        <thead><tr><th>ID</th><th>商家名称</th><th>手机号</th><th>经营范围</th><th>操作</th></tr></thead>
        <tbody>
          <tr v-for="m in rows" :key="m.id">
            <td data-label="ID" class="num">#{{ m.id }}</td>
            <td data-label="商家名称">
              <span class="cell-strong">{{ m.merchantName }}</span>
              <span class="badge" :class="m.enabled === false ? 'off' : 'on'">{{ m.enabled === false ? '已禁用' : '正常' }}</span>
            </td>
            <td data-label="手机号" class="num">{{ mask(m.phone) }}</td>
            <td data-label="经营范围">{{ m.businessScope }}</td>
            <td data-label="操作">
              <button class="act-btn" :class="m.enabled === false ? 'enable' : 'disable'" @click="toggle(m, 'merchants')">
                {{ m.enabled === false ? '启用' : '禁用' }}
              </button>
            </td>
          </tr>
        </tbody>
      </table>

      <table v-else-if="tab === 'products' && rows.length" class="admin-table">
        <thead><tr><th>ID</th><th>商品名称</th><th>销售状态</th><th>操作</th></tr></thead>
        <tbody>
          <tr v-for="p in rows" :key="p.id">
            <td data-label="ID" class="num">#{{ p.id }}</td>
            <td data-label="商品" class="cell-strong">{{ p.name }}</td>
            <td data-label="状态">
              <span class="badge" :class="p.status === 'ON_SALE' ? 'on' : 'off'">
                {{ p.status === 'ON_SALE' ? '在售' : '已下架' }}
              </span>
            </td>
            <td data-label="操作">
              <button class="act-btn" @click="setAdminStatus('products', p.id, p.status === 'ON_SALE' ? 'OFF_SALE' : 'ON_SALE').then(refresh)">
                切换上下架
              </button>
            </td>
          </tr>
        </tbody>
      </table>

      <table v-else-if="tab === 'orders' && rows.length" class="admin-table">
        <thead><tr><th>订单号</th><th>订单状态</th><th>支付状态</th><th>联系号码</th><th>改为</th><th>操作</th></tr></thead>
        <tbody>
          <tr v-for="o in rows" :key="o.id">
            <td data-label="订单号" class="num cell-strong">{{ o.orderNo }}</td>
            <td data-label="订单状态" :data-testid="`admin-order-status-${o.id}`">
              <span class="badge" :class="o.status === 'COMPLETED' ? 'on' : o.status === 'CANCELLED' ? 'off' : 'warn'">
                {{ ORDER_STATUS_TEXT[o.status] || o.status }}
              </span>
            </td>
            <td data-label="支付状态">
              <span class="badge" :class="o.paymentStatus === 'PAID' ? 'on' : 'off'">
                {{ PAY_STATUS_TEXT[o.paymentStatus] || o.paymentStatus }}
              </span>
            </td>
            <td data-label="联系号码" class="num">{{ o.recipientPhoneMasked || '—' }}</td>
            <td data-label="改为">
              <select
                class="status-select"
                :data-testid="`admin-order-target-${o.id}`"
                :value="orderDraft[o.id] || o.status"
                @change="orderDraft[o.id] = $event.target.value"
              >
                <option v-for="s in ORDER_STATUS" :key="s" :value="s">{{ ORDER_STATUS_TEXT[s] }}</option>
              </select>
            </td>
            <td data-label="操作">
              <button
                class="act-btn primary"
                :data-testid="`admin-order-set-${o.id}`"
                :disabled="(orderDraft[o.id] || o.status) === o.status || orderSaving[o.id]"
                @click="changeOrderStatus(o)"
              >{{ orderSaving[o.id] ? '提交中…' : '更新状态' }}</button>
            </td>
          </tr>
        </tbody>
      </table>

      <table v-else-if="tab === 'refunds' && rows.length" class="admin-table">
        <thead><tr><th>订单 ID</th><th>退款金额</th><th>申请原因</th><th>状态</th><th>操作</th></tr></thead>
        <tbody>
          <tr v-for="r in rows" :key="r.id">
            <td data-label="订单ID" class="num">#{{ r.orderId }}</td>
            <td data-label="金额" class="num cell-strong">¥{{ r.amount }}</td>
            <td data-label="原因">{{ r.reason }}</td>
            <td data-label="状态">
              <span class="badge" :class="r.status === 'APPROVED' ? 'on' : r.status === 'REJECTED' ? 'off' : 'warn'">
                {{ REFUND_STATUS_TEXT[r.status] || r.status }}
              </span>
            </td>
            <td data-label="操作" class="btn-group">
              <button v-if="r.status === 'PENDING'" class="act-btn enable" @click="decide(r, 'APPROVED')">批准</button>
              <button v-if="r.status === 'PENDING'" class="act-btn disable" @click="decide(r, 'REJECTED')">拒绝</button>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </section>
</template>

<style scoped>
.admin {
  max-width: 64rem;
  margin: 0 auto;
  background: #ffffff;
  border: 1px solid var(--border-soft);
  border-radius: 18px;
  padding: 1.45rem 1.6rem;
  box-shadow: var(--shadow-card);
  display: flex;
  flex-direction: column;
  gap: 0.95rem;
}
.admin-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 0.85rem;
  flex-wrap: wrap;
  padding-bottom: 0.85rem;
  border-bottom: 1px solid var(--border-line);
}
.admin h2 {
  margin: 0;
  font-size: 1.3rem;
  font-weight: 700;
}
.admin-tip {
  margin: 0.25rem 0 0;
  color: var(--text-muted);
  font-size: 0.83rem;
}
.v2-admin-nav {
  display: flex;
  gap: 0.45rem;
  flex-wrap: wrap;
}
.v2-admin-nav a {
  text-decoration: none;
  border: 1px solid var(--border-line);
  border-radius: 999px;
  padding: 0.34rem 0.9rem;
  color: var(--text-secondary);
  background: #ffffff;
  font-size: 0.83rem;
  font-weight: 600;
  transition: all 0.15s ease;
}
.v2-admin-nav a:hover {
  border-color: var(--brand-primary);
  color: var(--brand-primary);
}
.v2-admin-nav a.nav-active {
  background: var(--brand-gradient);
  border-color: transparent;
  color: #ffffff;
}
.admin-kpi-bar {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 0.65rem;
}
.kpi-box {
  background: var(--surface-subtle);
  border: 1px solid var(--border-line);
  border-radius: 12px;
  padding: 0.72rem 0.95rem;
}
.kpi-box.accent {
  background: #fff7f2;
  border-color: #ffe0cc;
}
.kpi-box span {
  display: block;
  font-size: 0.76rem;
  color: var(--text-muted);
}
.kpi-box strong {
  display: block;
  margin-top: 0.2rem;
  font-size: 1.35rem;
  color: var(--text-primary);
}
.kpi-box.accent strong {
  color: var(--brand-primary);
}
.tabs {
  display: flex;
  gap: 0.45rem;
  flex-wrap: wrap;
}
.tab {
  border: 1px solid var(--border-line);
  background: #ffffff;
  color: var(--text-secondary);
  padding: 0.42rem 1.15rem;
  border-radius: 999px;
  font-size: 0.86rem;
  font-weight: 600;
  cursor: pointer;
}
.tab.active {
  background: var(--brand-gradient);
  color: #ffffff;
  border-color: transparent;
  box-shadow: 0 4px 10px rgba(255, 85, 0, 0.2);
}
.admin-loading,
.admin-empty {
  margin: 0;
  padding: 1.4rem;
  text-align: center;
  color: var(--text-muted);
}
.admin-error {
  margin: 0;
  padding: 0.6rem 0.9rem;
  border-radius: 10px;
  background: #fff2f0;
  border: 1px solid #ffccc7;
  color: #cf1322;
  font-size: 0.86rem;
}
.admin-filters {
  display: flex;
  align-items: center;
  gap: 0.55rem;
  flex-wrap: wrap;
  font-size: 0.84rem;
  color: var(--text-secondary);
  padding: 0.65rem 0.85rem;
  background: var(--surface-subtle);
  border-radius: 12px;
}
.admin-filters select,
.admin-filters input {
  border: 1px solid #dfe4ec;
  border-radius: 9px;
  padding: 0.4rem 0.6rem;
  background: #ffffff;
  font: inherit;
}
.table-wrap {
  overflow-x: auto;
}
.admin-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 0.88rem;
}
.admin-table th,
.admin-table td {
  border-bottom: 1px solid var(--border-line);
  padding: 0.7rem 0.8rem;
  text-align: left;
  vertical-align: middle;
}
.admin-table th {
  background: var(--surface-subtle);
  color: var(--text-secondary);
  font-weight: 600;
  font-size: 0.8rem;
}
.admin-table tbody tr:hover {
  background: #fffaf6;
}
.cell-strong {
  font-weight: 600;
  color: var(--text-primary);
}
.badge {
  display: inline-flex;
  align-items: center;
  padding: 0.14rem 0.52rem;
  border-radius: 999px;
  font-size: 0.74rem;
  font-weight: 600;
  margin-left: 0.4rem;
}
td > .badge:first-child {
  margin-left: 0;
}
.badge.on {
  background: #edf9f0;
  color: #1f7a3e;
}
.badge.warn {
  background: #fff5ed;
  color: #d94600;
}
.badge.off {
  background: #f2f4f7;
  color: #6b7280;
}
.act-btn {
  border: 1px solid #dfe4ec;
  background: #ffffff;
  color: var(--text-primary);
  border-radius: 999px;
  padding: 0.3rem 0.8rem;
  font-size: 0.8rem;
  font-weight: 600;
  cursor: pointer;
}
.act-btn.primary {
  border: none;
  background: var(--brand-gradient);
  color: #ffffff;
}
.act-btn.enable {
  border-color: #bfe8ca;
  background: #edf9f0;
  color: #1f7a3e;
}
.act-btn.disable {
  border-color: #ffd5cc;
  background: #fff3f0;
  color: #cf1322;
}
.act-btn:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}
.btn-group {
  display: flex;
  gap: 0.4rem;
  flex-wrap: wrap;
}
.status-select {
  border: 1px solid #dfe4ec;
  border-radius: 8px;
  padding: 0.34rem 0.55rem;
  background: #ffffff;
  color: var(--text-primary);
}
@media (max-width: 640px) {
  .admin {
    padding: 1rem;
  }
  .admin-kpi-bar {
    grid-template-columns: 1fr;
  }
  .admin-table,
  .admin-table tbody {
    display: block;
    width: 100%;
  }
  .admin-table thead {
    position: absolute;
    width: 1px;
    height: 1px;
    overflow: hidden;
    clip-path: inset(50%);
    white-space: nowrap;
  }
  .admin-table tr {
    display: block;
    border: 1px solid var(--border-line);
    border-radius: 12px;
    margin-bottom: 0.75rem;
    padding: 0.25rem 0;
  }
  .admin-table td {
    display: grid;
    grid-template-columns: 5.5rem minmax(0, 1fr);
    gap: 0.5rem;
    border: 0;
    border-bottom: 1px solid var(--border-line);
    min-width: 0;
    overflow-wrap: anywhere;
  }
  .admin-table td:last-child {
    border-bottom: 0;
  }
  .admin-table td::before {
    content: attr(data-label);
    color: var(--text-muted);
    font-weight: 600;
    font-size: 0.78rem;
  }
  .admin-table td button,
  .status-select {
    max-width: 100%;
  }
}
</style>
