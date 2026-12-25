<script setup>
import { onMounted, ref } from 'vue'
import { session } from '@/utils/session'
import { readWallet, writeWallet } from '@/api/wallet'

const role = session.load().role
const review = role !== 'CUSTOMER'
const path = (review ? '/' + role.toLowerCase() : '') + '/refunds'
const emit = defineEmits(['changed'])
const list = ref({})
const message = ref('')
const busy = ref(false)
const labels = { PENDING: '待审核', APPROVED: '已退款', REJECTED: '已拒绝' }

async function load(page = 1) {
  message.value = ''
  try {
    list.value = await readWallet(path, { page, size: 5 })
  } catch (error) {
    message.value = error.message
  }
}

async function decide(row, status) {
  if (busy.value) return
  busy.value = true
  try {
    await writeWallet(path + '/' + row.refundId, { status }, 'patch')
    await load(list.value.page)
    emit('changed')
  } catch (error) {
    message.value = error.message
  } finally {
    busy.value = false
  }
}

onMounted(() => load())
</script>

<template>
  <section>
    <div class="wallet-sec-head">
      <h3>钱包退款</h3>
      <button type="button" class="ghost-sm" @click="load()">刷新</button>
    </div>
    <p v-if="message" role="alert">{{ message }}</p>
    <p v-if="list.total === 0" class="wallet-empty">暂无退款记录</p>
    <article v-for="row in list.items" :key="row.refundId" class="wr-item">
      <div class="wr-head">
        <strong class="num">订单 #{{ row.orderId }} · ¥{{ row.amount }}</strong>
        <span class="wr-pill" :class="row.status.toLowerCase()">{{ labels[row.status] || row.status }}</span>
      </div>
      <p class="wr-reason">{{ row.reason }} <span v-if="row.failureReason" class="wr-fail">{{ row.failureReason }}</span></p>
      <div v-if="row.evidenceUrls?.length" class="wr-evidence">
        <a v-for="url in row.evidenceUrls" :key="url" :href="url" target="_blank" rel="noopener noreferrer">{{ url }}</a>
      </div>
      <div v-if="row.status === 'APPROVED'" class="wr-summary num">
        <span>退回 ¥{{ row.walletRefundedAmount }}</span>
        <span>返还 {{ row.pointsReturned }} 积分</span>
        <span>撤销 {{ row.pointsRevoked }} 积分</span>
        <span v-if="Number(row.rewardRecoveredAmount) > 0">已消费积分优惠扣回 ¥{{ row.rewardRecoveredAmount }}</span>
        <span v-if="Number(row.recoveryCredit) > 0">关联退款另补 ¥{{ row.recoveryCredit }}</span>
      </div>
      <div v-if="review && row.status === 'PENDING'" class="wr-actions">
        <button type="button" class="primary" :disabled="busy" @click="decide(row, 'APPROVED')">同意退款</button>
        <button type="button" :disabled="busy" @click="decide(row, 'REJECTED')">拒绝</button>
      </div>
    </article>
    <div v-if="(list.totalPages || 0) > 1" class="wallet-pager">
      <button type="button" class="ghost-sm" v-if="list.page > 1" @click="load(list.page - 1)">上一页</button>
      <button type="button" class="ghost-sm" v-if="list.page < list.totalPages" @click="load(list.page + 1)">下一页</button>
    </div>
  </section>
</template>

<style scoped>
.wr-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.6rem;
}
.wr-pill {
  padding: 0.16rem 0.6rem;
  border-radius: 999px;
  font-size: 0.76rem;
  font-weight: 600;
}
.wr-pill.pending {
  background: #fff5ed;
  color: #d94600;
}
.wr-pill.approved {
  background: #edf9f0;
  color: #1f7a3e;
}
.wr-pill.rejected {
  background: #f3f4f6;
  color: #6b7280;
}
.wr-reason {
  color: var(--text-secondary);
  font-size: 0.88rem;
}
.wr-fail {
  color: #cf1322;
}
.wr-evidence {
  display: flex;
  flex-wrap: wrap;
  gap: 0.4rem;
  margin: 0.4rem 0;
}
.wr-evidence a {
  font-size: 0.78rem;
  color: var(--brand-primary-deep);
  background: #fff6f0;
  padding: 0.2rem 0.55rem;
  border-radius: 8px;
  text-decoration: none;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
}
.wr-summary {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem 0.9rem;
  padding: 0.55rem 0.75rem;
  border-radius: 10px;
  background: var(--surface-subtle);
  font-size: 0.82rem;
  color: var(--text-secondary);
}
.wr-actions {
  display: flex;
  gap: 0.5rem;
  margin-top: 0.65rem;
}
</style>
