<script setup>
import { computed, nextTick, onMounted, onBeforeUnmount, ref } from 'vue'
import { readWallet, writeWallet } from '@/api/wallet'
import WalletCredit from './WalletCredit.vue'
import WalletRefundList from './WalletRefundList.vue'
import './wallet.css'

const actions = { recharges: '充值', withdrawals: '提现', repayments: '还款' }
const types = { RECHARGE: '充值', BONUS: '赠金', WITHDRAWAL: '提现', WITHDRAWAL_REVERSAL: '提现退回',
  BONUS_RECOVERY: '退款后赠金收回', BONUS_FORFEIT: '注销放弃赠金', TRANSFER: '历史转账', DELIVERY_FEE: '兑换配送费', DELIVERY_REFUND: '配送费退款', ORDER_PAYMENT: '支付', SETTLEMENT_RELEASE: '解冻', REFUND: '退款', REPAYMENT: '还款', INTEREST: '计息' }
const states = { SUCCEEDED: '成功', FAILED: '失败', PENDING: '处理中' }
const wallet = ref(null)
const action = ref('recharges')
const amount = ref('')
const busy = ref(false)
const message = ref('')
const list = ref({})
const type = ref('')
const withdrawal = ref(null)
const withdrawalBlocked = computed(() => action.value === 'withdrawals' && !!wallet.value?.pendingWithdrawalId)
const policy = computed(() => Number(wallet.value?.bonusPolicy?.remaining) > 0 ? wallet.value.bonusPolicy : null)
const risk = computed(() => wallet.value?.merchantRisk)
const clearsBonus = computed(() => {
  const p = policy.value
  if (!p || p.consumed || action.value !== 'withdrawals') return false
  return Math.round(Number(amount.value) * 100) + Math.round(Number(p.withdrawn) * 100) >= Math.round(Number(p.threshold) * 100)
})
let timer
let disposed = false

async function load(page = 1) {
  try {
    wallet.value = await readWallet()
    clearTimeout(timer)
    if (!disposed && wallet.value.pendingWithdrawalId) {
      const id = wallet.value.pendingWithdrawalId
      timer = setTimeout(() => track(id), 3000)
    }
    list.value = await readWallet('/wallets/me/transactions', { type: type.value || undefined, page, size: 10 })
  } catch (error) { message.value = error.message }
}
async function track(id) {
  try {
    withdrawal.value = await readWallet('/wallets/me/withdrawals/' + id)
    if (disposed || wallet.value?.pendingWithdrawalId !== id) return
    if (withdrawal.value.status !== 'PENDING') await load()
    else {
      clearTimeout(timer)
      timer = setTimeout(() => track(id), 3000)
    }
  } catch (error) { message.value = error.message }
}
const amountInput = ref(null)
async function prepareRepayment(value) {
  action.value = 'repayments'
  amount.value = value
  message.value = ''
  await nextTick()
  amountInput.value?.focus()
  amountInput.value?.scrollIntoView?.({ block: 'center' })
}

async function submit() {
  if (busy.value || withdrawalBlocked.value) return
  if (clearsBonus.value && !window.confirm(`本次提现成功后将清空本轮赠金 ¥${policy.value.remaining}，确认继续吗？`)) return
  const body = { amount: amount.value.trim() }
  if (['recharges', 'withdrawals'].includes(action.value)) body.channel = 'SIMULATED'
  busy.value = true
  try {
    const result = await writeWallet('/wallets/me/' + action.value, body)
    message.value = actions[action.value] + '已提交' + (result.bonusAmount ? '，赠金 ¥' + result.bonusAmount : '')
    if (action.value === 'repayments') {
      message.value = '已还本金 ¥' + result.principalPaid + '，利息 ¥' + result.interestPaid
      if (Number(result.creditIncrease) > 0) message.value += '，额度增加 ¥' + result.creditIncrease
    }
    amount.value = ''
    if (action.value === 'withdrawals') {
      wallet.value = { ...wallet.value, pendingWithdrawalId: result.id }
      withdrawal.value = result
    }
    await load()
    if (action.value === 'withdrawals' && !wallet.value.pendingWithdrawalId) await track(result.id)
  } catch (error) {
    message.value = error.message
    if (action.value === 'withdrawals' && error.httpStatus === 409) await load()
  }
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
      <p v-if="Number(wallet.principalBalance) < 0" role="alert">退款后本金余额 ¥{{ wallet.principalBalance }}，后续营业收入或充值将优先抵扣欠款。结清前无法提现或注销。</p>
      <p>含赠金 ¥{{ wallet.bonusBalance }}　可提现 ¥{{ wallet.withdrawableAmount }}　冻结 ¥{{ wallet.frozenAmount }}</p>
      <template v-if="risk">
        <p v-if="Number(wallet.refundReserve) > 0">首个 30 天预留可退款金额 ¥{{ wallet.refundReserve }}，已从可提现金额中扣除。</p>
        <p>本期欠款限额 ¥{{ risk.debtLimit }} · 下次更新 {{ new Date(risk.nextCycleAt).toLocaleDateString() }}</p>
        <p v-if="risk.deadline" role="alert">
          已超限 ¥{{ risk.excess }}。
          {{ risk.suspended ? '已暂停接新单，补足至限额内自动恢复。' : '请在 ' + new Date(risk.deadline).toLocaleString() + ' 前补足，逾期暂停接新单。' }}
        </p>
      </template>
      <p v-else>赠金足额时抵扣应付金额的 45%，不足时保留到下次。</p>
      <small>钱包号　{{ wallet.walletId }}</small>
    </section>
    <WalletCredit v-if="wallet" :wallet="wallet" :busy="busy" @repay="prepareRepayment" />
    <section>
      <form @submit.prevent="submit">
        <select aria-label="操作" v-model="action" @change="amount = ''; message = ''" :disabled="busy">
          <option v-for="(label, key) in actions" :key="key" :value="key">{{ label }}</option>
        </select>
        <input ref="amountInput" :disabled="busy" required inputmode="decimal" v-model="amount" placeholder="金额（元）" pattern="[0-9]{1,8}([.][0-9]{1,2})?">
        <button class="primary" :disabled="busy || withdrawalBlocked">{{ withdrawalBlocked ? '提现处理中' : '确认' + actions[action] }}</button>
      </form>
      <p v-if="withdrawalBlocked">上一笔提现结束后可再次申请。<button type="button" @click="load()">刷新状态</button></p>
      <small v-if="action === 'repayments'">仅使用钱包本金还款，先还利息，再按到期顺序偿还本金。</small>
      <template v-else>
        <small>模拟通道 · 提现可能产生手续费。顾客与商家之间仅通过订单支付和退款划转资金。</small>
        <p v-if="policy?.consumed">本轮已有消费，提现保留赠金。全额退款后将重新核算。</p>
        <p v-else-if="policy">本轮尚无消费，累计成功提现 ¥{{ policy.withdrawn }}，达到 ¥{{ policy.threshold }} 将清空本轮赠金。</p>
        <p v-if="clearsBonus" role="alert">本次提现将收回赠金 ¥{{ policy.remaining }}。</p>
      </template>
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
