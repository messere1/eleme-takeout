<script setup>
import { computed, nextTick, onMounted, onBeforeUnmount, ref } from 'vue'
import { readWallet, writeWallet } from '@/api/wallet'
import WalletCredit from './WalletCredit.vue'
import WalletRefundList from './WalletRefundList.vue'
import './wallet.css'

const actions = { recharges: '充值', withdrawals: '提现', repayments: '还款' }
const types = {
  RECHARGE: '充值',
  BONUS: '赠金',
  WITHDRAWAL: '提现',
  WITHDRAWAL_REVERSAL: '提现退回',
  BONUS_RECOVERY: '退款后赠金收回',
  BONUS_FORFEIT: '注销放弃赠金',
  TRANSFER: '历史转账',
  DELIVERY_FEE: '兑换配送费',
  DELIVERY_REFUND: '配送费退款',
  ORDER_PAYMENT: '支付',
  SETTLEMENT_RELEASE: '解冻',
  REFUND: '退款',
  REPAYMENT: '还款',
  INTEREST: '计息',
}
const incomeTypes = new Set(['RECHARGE', 'BONUS', 'WITHDRAWAL_REVERSAL', 'DELIVERY_REFUND', 'SETTLEMENT_RELEASE', 'REFUND'])
const states = { SUCCEEDED: '成功', FAILED: '失败', PENDING: '处理中' }
const quickAmounts = ['50.00', '100.00', '500.00', '1000.00']

const wallet = ref(null)
const action = ref('recharges')
const amount = ref('')
const busy = ref(false)
const message = ref('')
const list = ref({})
const type = ref('')
const withdrawal = ref(null)
const withdrawalBlocked = computed(() => action.value === 'withdrawals' && !!wallet.value?.pendingWithdrawalId)
const policy = computed(() => (Number(wallet.value?.bonusPolicy?.remaining) > 0 ? wallet.value.bonusPolicy : null))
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
  } catch (error) {
    message.value = error.message
  }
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
  } catch (error) {
    message.value = error.message
  }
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
  } finally {
    busy.value = false
  }
}

onMounted(() => load())
onBeforeUnmount(() => {
  disposed = true
  clearTimeout(timer)
})
</script>

<template>
  <section class="wallet-page">
    <section class="balance" v-if="wallet">
      <div class="wallet-hero-top">
        <h2>
          可用余额
          <span class="wallet-status-pill" :class="{ restricted: wallet.status !== 'ACTIVE' }">
            {{ wallet.status === 'ACTIVE' ? '正常' : '受限' }}
          </span>
        </h2>
        <span class="wallet-id-tag">钱包号 {{ wallet.walletId }}</span>
      </div>

      <b>¥{{ wallet.availableAmount }}</b>

      <p v-if="Number(wallet.principalBalance) < 0" role="alert">
        退款后本金余额 ¥{{ wallet.principalBalance }}，后续营业收入或充值将优先抵扣欠款。结清前无法提现或注销。
      </p>

      <div class="wallet-metrics-grid">
        <div class="wallet-metric-tile">
          <span>含赠金</span>
          <strong>¥{{ wallet.bonusBalance }}</strong>
        </div>
        <div class="wallet-metric-tile">
          <span>可提现</span>
          <strong>¥{{ wallet.withdrawableAmount }}</strong>
        </div>
        <div class="wallet-metric-tile">
          <span>冻结金额</span>
          <strong>¥{{ wallet.frozenAmount }}</strong>
        </div>
      </div>

      <p class="sr-only">含赠金 ¥{{ wallet.bonusBalance }} 可提现 ¥{{ wallet.withdrawableAmount }} 冻结 ¥{{ wallet.frozenAmount }}</p>

      <div v-if="risk" class="wallet-risk-box">
        <p v-if="Number(wallet.refundReserve) > 0">首个 30 天预留可退款金额 ¥{{ wallet.refundReserve }}，已从可提现金额中扣除。</p>
        <p>本期欠款限额 ¥{{ risk.debtLimit }} · 下次更新 {{ new Date(risk.nextCycleAt).toLocaleDateString() }}</p>
        <p v-if="risk.deadline" role="alert">
          已超限 ¥{{ risk.excess }}。
          {{ risk.suspended ? '已暂停接新单，补足至限额内自动恢复。' : '请在 ' + new Date(risk.deadline).toLocaleString() + ' 前补足，逾期暂停接新单。' }}
        </p>
      </div>
      <p v-else class="wallet-hero-hint">赠金足额时自动抵扣应付金额的 45%，不足时保留至下次消费使用。</p>
    </section>

    <WalletCredit v-if="wallet" :wallet="wallet" :busy="busy" @repay="prepareRepayment" />

    <section>
      <div class="wallet-sec-head">
        <h3>资金操作</h3>
        <small v-if="action === 'repayments'">仅使用本金还款，优先还息</small>
        <small v-else>模拟通道实时入账</small>
      </div>

      <form class="wallet-action-form" @submit.prevent="submit">
        <select aria-label="操作" v-model="action" @change="amount = ''; message = ''" :disabled="busy">
          <option v-for="(label, key) in actions" :key="key" :value="key">{{ label }}</option>
        </select>
        <input
          ref="amountInput"
          class="wallet-amount-input"
          :disabled="busy"
          required
          inputmode="decimal"
          v-model="amount"
          placeholder="请输入金额（元）"
          pattern="[0-9]{1,8}([.][0-9]{1,2})?"
        />
        <button class="primary" :disabled="busy || withdrawalBlocked">
          {{ withdrawalBlocked ? '提现处理中' : '确认' + actions[action] }}
        </button>
      </form>

      <div v-if="action === 'recharges'" class="wallet-presets">
        <span style="font-size: 0.78rem; color: var(--text-muted)">快捷金额</span>
        <button
          v-for="preset in quickAmounts"
          :key="preset"
          type="button"
          class="wallet-preset-chip"
          :disabled="busy"
          @click="amount = preset"
        >
          ¥{{ preset }}
        </button>
      </div>

      <p v-if="withdrawalBlocked" class="wallet-info-banner">
        上一笔提现结束后可再次申请。
        <button type="button" class="ghost-sm" @click="load()">刷新状态</button>
      </p>

      <small v-if="action === 'repayments'">仅使用钱包本金还款，先还利息，再按到期顺序偿还本金。</small>
      <template v-else>
        <small>模拟通道 · 提现可能产生手续费。顾客与商家之间仅通过订单支付和退款划转资金。</small>
        <p v-if="policy?.consumed" class="wallet-info-banner">本轮已有消费，提现保留赠金。全额退款后将重新核算。</p>
        <p v-else-if="policy" class="wallet-info-banner">
          本轮尚无消费，累计成功提现 ¥{{ policy.withdrawn }}，达到 ¥{{ policy.threshold }} 将清空本轮赠金。
        </p>
        <p v-if="clearsBonus" role="alert">本次提现将收回赠金 ¥{{ policy.remaining }}。</p>
      </template>

      <p v-if="message" role="status" class="wallet-status-banner">{{ message }}</p>
      <p v-else role="status" class="sr-only"></p>

      <p v-if="withdrawal" class="wallet-info-banner">
        提现{{ states[withdrawal.status] }} · 手续费 ¥{{ withdrawal.feeAmount }} · 扣回赠金 ¥{{ withdrawal.bonusDeducted }} · 核算净额 ¥{{ withdrawal.netAmount }}
      </p>
    </section>

    <section>
      <div class="wallet-sec-head">
        <h3>交易流水</h3>
        <div style="display: flex; gap: 0.5rem; align-items: center; flex-wrap: wrap">
          <select aria-label="流水类型" v-model="type" @change="load()">
            <option value="">全部类型</option>
            <option v-for="(label, key) in types" :key="key" :value="key">{{ label }}</option>
          </select>
          <button type="button" class="ghost-sm" @click="load()">刷新</button>
        </div>
      </div>

      <p v-if="list.total === 0" class="wallet-empty">暂无交易记录</p>
      <div v-else class="wallet-tx-list">
        <details v-for="row in list.items" :key="row.id">
          <summary>
            <span class="tx-left">
              <span class="tx-type-pill" :class="incomeTypes.has(row.type) ? 'in' : 'out'">{{ types[row.type] || row.type }}</span>
              <span class="tx-state-tag">{{ states[row.status] || row.status }}</span>
            </span>
            <span class="tx-right">
              <span class="tx-amount" :class="incomeTypes.has(row.type) ? 'in' : 'out'">
                {{ incomeTypes.has(row.type) ? '+' : '-' }}¥{{ row.amount }}
              </span>
              <small>{{ new Date(row.createdAt).toLocaleString() }}</small>
            </span>
          </summary>
          <div class="tx-detail-box">
            <p>流水号：{{ row.id }}</p>
            <p>流向：{{ row.fromWalletId }} → {{ row.toWalletId }}</p>
            <button v-if="row.type === 'WITHDRAWAL'" type="button" class="ghost-sm" @click="track(row.businessId)">查询提现结果</button>
          </div>
        </details>
      </div>

      <div v-if="(list.totalPages || 0) > 1" class="wallet-pager">
        <span class="wallet-pager-info">第 {{ list.page }} / {{ list.totalPages }} 页</span>
        <button type="button" class="ghost-sm" v-if="list.page > 1" @click="load(list.page - 1)">上一页</button>
        <button type="button" class="ghost-sm" v-if="list.page < list.totalPages" @click="load(list.page + 1)">下一页</button>
      </div>
    </section>

    <WalletRefundList @changed="load()" />
  </section>
</template>
