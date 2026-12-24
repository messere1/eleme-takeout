<script setup>
// 商家端积分兑换订单（契约：GET /api/v2/merchant/points/orders）。
// 顾客在积分商城兑换本店商品后生成配送订单，商家可在此核对消耗积分与订单状态。
import { onMounted, ref } from 'vue'
import { describeError } from '@/api/v2/client'
import { listMerchantRedemptions } from '@/api/v2/points'
import { orderStatusText } from '@/domain/order'
import { formatDateTime, formatInteger } from '@/utils/format'

const PAGE_SIZE = 5
const REFUND_TEXT = { NONE: '未退款', PARTIALLY_REFUNDED: '部分退款', REFUNDED: '已退款' }

const items = ref([])
const page = ref(1)
const totalPages = ref(1)
const loading = ref(false)
const error = ref('')

async function load(target = 1) {
  loading.value = true
  error.value = ''
  try {
    const data = await listMerchantRedemptions({ page: target, size: PAGE_SIZE })
    items.value = data?.items || []
    page.value = data?.page || target
    totalPages.value = data?.totalPages || 1
  } catch (e) {
    items.value = []
    error.value = describeError(e)
  } finally {
    loading.value = false
  }
}

onMounted(() => load(1))
</script>

<template>
  <section class="mall-orders">
    <div class="head">
      <div>
        <strong>积分兑换订单</strong>
        <span class="sub">顾客用积分兑换本店商品后生成的配送订单</span>
      </div>
      <button type="button" class="refresh" :disabled="loading" @click="load(page)">
        {{ loading ? '刷新中…' : '刷新' }}
      </button>
    </div>
    <p v-if="error" class="error-box" role="status">{{ error }}</p>
    <p v-else-if="!loading && !items.length" class="empty">暂无积分兑换订单</p>
    <ul v-else class="list">
      <li v-for="row in items" :key="row.orderId" class="row">
        <div class="main">
          <span class="name">{{ row.itemName }} ×{{ row.quantity }}</span>
          <span class="points">−{{ formatInteger(row.usedPoints) }} 积分</span>
        </div>
        <div class="meta">
          <span>订单 #{{ row.orderId }} · {{ formatDateTime(row.createdAt, '—') }}</span>
          <span class="pills">
            <span class="pill">{{ orderStatusText(row.status) }}</span>
            <span v-if="row.refundStatus && row.refundStatus !== 'NONE'" class="pill warn">
              {{ REFUND_TEXT[row.refundStatus] || row.refundStatus }}
            </span>
          </span>
        </div>
      </li>
    </ul>
    <div v-if="totalPages > 1" class="pager">
      <button type="button" :disabled="loading || page <= 1" @click="load(page - 1)">上一页</button>
      <span>第 {{ page }} / {{ totalPages }} 页</span>
      <button type="button" :disabled="loading || page >= totalPages" @click="load(page + 1)">下一页</button>
    </div>
  </section>
</template>

<style scoped>
.mall-orders {
  padding: 1.15rem 1.3rem;
  background: #ffffff;
  border: 1px solid var(--border-soft);
  border-radius: 16px;
  box-shadow: var(--shadow-card);
  margin-block: 0.25rem;
  display: flex;
  flex-direction: column;
  gap: 0.7rem;
}
.head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  flex-wrap: wrap;
}
.head strong {
  display: block;
  font-size: 1rem;
  color: var(--text-primary);
}
.sub {
  font-size: 0.78rem;
  color: var(--text-muted);
}
.refresh {
  border: 1px solid #e2e6ed;
  background: #f8f9fb;
  color: var(--text-secondary);
  border-radius: 999px;
  padding: 0.34rem 0.85rem;
  font-size: 0.8rem;
  font-weight: 600;
  cursor: pointer;
}
.refresh:hover:not(:disabled) {
  border-color: #ffaa78;
  color: var(--brand-primary-deep);
  background: #fff6f0;
}
.list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
}
.row {
  display: flex;
  flex-direction: column;
  gap: 0.35rem;
  padding: 0.75rem 0;
  border-bottom: 1px dashed var(--border-line);
}
.row:last-child {
  border-bottom: none;
}
.main {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  flex-wrap: wrap;
}
.name {
  font-weight: 600;
  color: var(--text-primary);
}
.points {
  color: #d4380d;
  font-weight: 700;
  font-size: 0.95rem;
}
.meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  flex-wrap: wrap;
  color: var(--text-muted);
  font-size: 0.78rem;
}
.pills {
  display: inline-flex;
  gap: 0.35rem;
  flex-wrap: wrap;
}
.pill {
  padding: 0.12rem 0.5rem;
  border-radius: 999px;
  background: #f3f5f8;
  color: var(--text-secondary);
  font-size: 0.74rem;
}
.pill.warn {
  background: #fff5ed;
  color: #d94600;
}
.empty {
  margin: 0;
  text-align: center;
  color: var(--text-muted);
  padding: 0.8rem 0;
  font-size: 0.86rem;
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
.pager {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 0.6rem;
  font-size: 0.8rem;
  color: var(--text-muted);
}
.pager button {
  border: 1px solid #e2e6ed;
  background: #fff;
  border-radius: 999px;
  padding: 0.25rem 0.75rem;
  font-size: 0.78rem;
  cursor: pointer;
}
.pager button:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}
</style>
