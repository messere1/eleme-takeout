<script setup>
import { onMounted, onBeforeUnmount, ref } from 'vue'
import { readWallet, writeWallet } from '@/api/wallet'
import WalletRefundList from './WalletRefundList.vue'
import './wallet.css'

const actions = { recharges: '充值', withdrawals: '提现', transfers: '转账', repayments: '还款' }
const types = { RECHARGE: '充值', BONUS: '赠金', WITHDRAWAL: '提现', WITHDRAWAL_REVERSAL: '提现退回',
  TRANSFER: '转账', ORDER_PAYMENT: '支付', SETTLEMENT_RELEASE: '解冻', REFUND: '退款', REPAYMENT: '还款', INTEREST: '计息' }
const states = { SUCCEEDED: '成功', FAILED: '失败', PENDING: '处理中' }
const wallet = ref(null)
const action = ref('recharges')
const amount = ref('')
const recipient = ref('')
const busy = ref(false)
const message = ref('')
const list = ref({})
const type = ref('')
const withdrawal = ref(null)
let timer
let disposed = false

async function load(page = 1) {
  try {
    wallet.value = await readWallet()
    list.value = await readWallet('/wallets/me/transactions', { type: type.value || undefined, page, size: 10 })
  } catch (error) { message.value = error.message }
}
async function track(id) {
  clearTimeout(timer)
  try {
    withdrawal.value = await readWallet('/wallets/me/withdrawals/' + id)
    if (withdrawal.value.status !== 'PENDING') await load()
    else if (!disposed) timer = setTimeout(() => track(id), 3000)
  } catch (error) { message.value = error.message }
}
async function submit() {
  if (busy.value) return
  const body = { amount: amount.value.trim() }
  if (action.value === 'transfers') {
    body.recipientWalletId = recipient.value.trim()
    if (!window.confirm('确认向 ' + body.recipientWalletId + ' 转账 ¥' + body.amount + '？')) return
  }
  if (['recharges', 'withdrawals'].includes(action.value)) body.channel = 'SIMULATED'
  busy.value = true
  try {
    const result = await writeWallet('/wallets/me/' + action.value, body)
    message.value = actions[action.value] + '已提交' + (result.bonusAmount ? '，赠金 ¥' + result.bonusAmount : '')
    amount.value = ''
    if (action.value === 'withdrawals') await track(result.id)
    await load()
  } catch (error) { message.value = error.message }
  finally { busy.value = false }
}
onMounted(() => load())
onBeforeUnmount(() => { disposed = true; clearTimeout(timer) })
</script>
<template>
  <main class="wallet-page">
    <section class="balance" v-if="wallet">
      <h2>可用余额 · {{ wallet.status === 'ACTIVE' ? '正常' : '受限' }}</h2>
      <b>¥{{ wallet.availableAmount }}</b>
      <p>含赠金 ¥{{ wallet.bonusBalance }}　可提现 ¥{{ wallet.withdrawableAmount }}　冻结 ¥{{ wallet.frozenAmount }}</p>
      <p>已用授信 ¥{{ wallet.creditUsed }} / ¥{{ wallet.creditLimit }}　待还利息 ¥{{ wallet.interestDue }}</p>
      <p v-if="wallet.nextDueAt">最近到期日 {{ new Date(wallet.nextDueAt).toLocaleString() }}</p>
      <small>收款钱包号　{{ wallet.walletId }}</small>
    </section>
    <section>
      <form @submit.prevent="submit">
        <select aria-label="操作" v-model="action" :disabled="busy">
          <option v-for="(label, key) in actions" :key="key" :value="key">{{ label }}</option>
        </select>
        <input v-if="action === 'transfers'" required v-model="recipient" placeholder="收款钱包号">
        <input required inputmode="decimal" v-model="amount" placeholder="金额（元）" pattern="[0-9]{1,8}([.][0-9]{1,2})?">
        <button class="primary" :disabled="busy">确认{{ actions[action] }}</button>
      </form>
      <small>模拟通道 · 提现按充值批次扣回赠金，可能产生手续费。转账仅限本金。</small>
      <p role="status">{{ message }}</p>
      <p v-if="withdrawal">提现{{ states[withdrawal.status] }} · 手续费 ¥{{ withdrawal.feeAmount }} · 扣回赠金 ¥{{ withdrawal.bonusDeducted }} · 核算净额 ¥{{ withdrawal.netAmount }}</p>
    </section>
    <section>
      <h3>交易流水 <button @click="load()">刷新</button></h3>
      <select aria-label="流水类型" v-model="type" @change="load()">
        <option value="">全部类型</option>
        <option v-for="(label, key) in types" :key="key" :value="key">{{ label }}</option>
      </select>
      <p v-if="list.total === 0">暂无交易</p>
      <details v-for="row in list.items" :key="row.id">
        <summary>{{ types[row.type] }} · {{ states[row.status] }} · ¥{{ row.amount }}　<small>{{ new Date(row.createdAt).toLocaleString() }}</small></summary>
        <p>流水号 {{ row.id }}</p><p>{{ row.fromWalletId }} → {{ row.toWalletId }}</p>
        <button v-if="row.type === 'WITHDRAWAL'" @click="track(row.businessId)">查询提现结果</button>
      </details>
      <button v-if="list.page > 1" @click="load(list.page - 1)">上一页</button>
      <button v-if="list.page < list.totalPages" @click="load(list.page + 1)">下一页</button>
    </section>
    <WalletRefundList @changed="load()" />
  </main>
</template>
