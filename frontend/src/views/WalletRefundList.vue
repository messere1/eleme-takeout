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
  } catch (error) { message.value = error.message }
}
async function decide(row, status) {
  if (busy.value) return
  busy.value = true
  try {
    await writeWallet(path + '/' + row.refundId, { status }, 'patch')
    await load(list.value.page)
    emit('changed')
  } catch (error) { message.value = error.message }
  finally { busy.value = false }
}
onMounted(() => load())
</script>
<template>
  <section>
    <h3>钱包退款 <button @click="load()">刷新</button></h3>
    <p role="alert">{{ message }}</p>
    <p v-if="list.total === 0">暂无退款记录</p>
    <article v-for="row in list.items" :key="row.refundId">
      <strong>订单 #{{ row.orderId }} · ¥{{ row.amount }} · {{ labels[row.status] }}</strong>
      <p>{{ row.reason }} {{ row.failureReason }}</p>
      <p v-for="url in row.evidenceUrls" :key="url">{{ url }}</p>
      <p v-if="row.status === 'APPROVED'">退回 ¥{{ row.walletRefundedAmount }} · 返还 {{ row.pointsReturned }} 积分 · 撤销 {{ row.pointsRevoked }} 积分</p>
      <p v-if="Number(row.rewardRecoveredAmount) > 0">已消费积分对应优惠扣回 ¥{{ row.rewardRecoveredAmount }}</p>
      <p v-if="Number(row.recoveryCredit) > 0">关联退款另补 ¥{{ row.recoveryCredit }}</p>
      <template v-if="review && row.status === 'PENDING'">
        <button :disabled="busy" @click="decide(row, 'APPROVED')">同意退款</button>
        <button :disabled="busy" @click="decide(row, 'REJECTED')">拒绝</button>
      </template>
    </article>
    <button v-if="list.page > 1" @click="load(list.page - 1)">上一页</button>
    <button v-if="list.page < list.totalPages" @click="load(list.page + 1)">下一页</button>
  </section>
</template>
