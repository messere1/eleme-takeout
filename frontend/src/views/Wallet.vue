<script setup>
// 虚拟钱包（SRS V2.0 §7.5 / FR-W）：五个余额维度 + 四类资金操作 + 流水筛选分页。
// 所有金额都是后端返回的定点字符串，前端只做展示与格式校验，不自行做除法。
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { describeError, fieldErrorsOf } from '@/api/v2/client'
import { getMyWallet, listTransactions, recharge, repay, transfer, withdraw } from '@/api/v2/wallet'
import { isPositiveMoney } from '@/utils/money'

const PAGE_SIZE = 10
const router = useRouter()

// 从个人中心进来的页面保留“返回我的”；直接打开链接时退回个人中心。
function goBack() {
  router.push('/profile')
}

const wallet = ref(null)
const walletError = ref('')
const walletLoading = ref(false)

const transactions = ref([])
const page = ref(1)
const totalPages = ref(1)
const total = ref(0)
const type = ref('')
const txnError = ref('')
const txnLoading = ref(false)

const panel = ref('') // recharge | withdraw | transfer | repay
const amount = ref('')
const recipientWalletId = ref('')
const submitting = ref(false)
const formError = ref('')
const fieldErrors = ref({})
const result = ref(null)
const resultTitle = ref('')

const TXN_TYPES = [
  ['', '全部类型'],
  ['RECHARGE', '充值'],
  ['BONUS', '充值返利'],
  ['WITHDRAWAL', '提现'],
  ['WITHDRAWAL_REVERSAL', '提现退回'],
  ['TRANSFER', '转账'],
  ['ORDER_PAYMENT', '订单支付'],
  ['SETTLEMENT_RELEASE', '结算解冻'],
  ['REFUND', '退款'],
  ['REPAYMENT', '还款'],
  ['INTEREST', '利息'],
]
const TXN_TEXT = Object.fromEntries(TXN_TYPES.filter(([key]) => key))
const STATUS_TEXT = { PENDING: '处理中', SUCCEEDED: '成功', FAILED: '失败' }
const PANEL_TITLE = { recharge: '充值', withdraw: '提现', transfer: '转账', repay: '还款' }

const restricted = computed(() => wallet.value?.status === 'RESTRICTED')
const hasDebt = computed(
  () => Number(wallet.value?.creditUsed || 0) > 0 || Number(wallet.value?.interestDue || 0) > 0,
)

function fmt(value) {
  return (Number(value) || 0).toFixed(2)
}

function fmtTime(value) {
  return value ? String(value).replace('T', ' ').slice(0, 16) : '—'
}

function fmtInt(value) {
  return String(Number(value) || 0)
}

// 流入/流出按钱包两侧判断：本钱包是 from 即支出。
function isOutflow(txn) {
  return Boolean(wallet.value && txn.fromWalletId === wallet.value.walletId)
}

async function loadWallet() {
  walletLoading.value = true
  walletError.value = ''
  try {
    wallet.value = await getMyWallet()
  } catch (error) {
    wallet.value = null
    walletError.value = describeError(error)
  } finally {
    walletLoading.value = false
  }
}

async function loadTransactions(nextPage = page.value) {
  txnLoading.value = true
  txnError.value = ''
  try {
    const data = await listTransactions({ type: type.value || undefined, page: nextPage, size: PAGE_SIZE })
    transactions.value = data?.items || []
    page.value = data?.page || nextPage
    totalPages.value = Math.max(1, data?.totalPages || 1)
    total.value = data?.total || transactions.value.length
  } catch (error) {
    transactions.value = []
    txnError.value = describeError(error)
  } finally {
    txnLoading.value = false
  }
}

async function refreshAll() {
  await Promise.all([loadWallet(), loadTransactions(1)])
}

function openPanel(name) {
  panel.value = panel.value === name ? '' : name
  amount.value = ''
  recipientWalletId.value = ''
  formError.value = ''
  fieldErrors.value = {}
  result.value = null
}

const formBlockedReason = computed(() => {
  if (!panel.value) return ''
  if (!isPositiveMoney(amount.value)) return '金额需为 0.01～99999999.99 且最多两位小数'
  if (panel.value === 'transfer') {
    const id = String(recipientWalletId.value).trim()
    if (!/^[1-9]\d*$/.test(id)) return '请填写收款钱包 ID（正整数）'
  }
  if (panel.value === 'withdraw' && Number(amount.value) > Number(wallet.value?.withdrawableAmount || 0)) {
    return '提现金额超过可提现余额'
  }
  return ''
})
const canSubmit = computed(() => !formBlockedReason.value && !submitting.value)

async function submit() {
  if (submitting.value) return
  if (formBlockedReason.value) {
    formError.value = formBlockedReason.value
    return
  }
  submitting.value = true
  formError.value = ''
  fieldErrors.value = {}
  result.value = null
  const payloadAmount = amount.value.trim()
  try {
    let data
    if (panel.value === 'recharge') {
      data = await recharge({ amount: payloadAmount })
      resultTitle.value = '充值结果'
    } else if (panel.value === 'withdraw') {
      data = await withdraw({ amount: payloadAmount })
      resultTitle.value = '提现受理结果'
    } else if (panel.value === 'transfer') {
      data = await transfer({ recipientWalletId: Number(recipientWalletId.value.trim()), amount: payloadAmount })
      resultTitle.value = '转账结果'
    } else {
      data = await repay({ amount: payloadAmount })
      resultTitle.value = '还款结果'
    }
    result.value = data
    amount.value = ''
    recipientWalletId.value = ''
    await refreshAll()
  } catch (error) {
    formError.value = describeError(error)
    fieldErrors.value = fieldErrorsOf(error)
  } finally {
    submitting.value = false
  }
}

onMounted(refreshAll)
</script>

<template>
  <section class="wallet-page">
    <button class="page-back" data-testid="wallet-back" @click="goBack">← 返回我的</button>
    <header class="wallet-head">
      <div>
        <p class="eyebrow">我的钱包</p>
        <p v-if="wallet" data-testid="wallet-balance" class="balance">¥{{ fmt(wallet.availableAmount) }}</p>
        <p v-else class="balance">—</p>
        <p class="balance-tip">
          可用余额<span v-if="wallet">（含奖励金 ¥{{ fmt(wallet.bonusBalance) }}）</span>
        </p>
      </div>
      <span
        v-if="wallet"
        data-testid="wallet-status"
        class="wallet-status"
        :class="{ restricted }"
      >{{ restricted ? '受限' : '正常' }}</span>
    </header>

    <p v-if="walletLoading" class="muted" data-testid="wallet-loading">钱包加载中…</p>
    <div v-else-if="walletError" class="error-box" data-testid="wallet-error">
      <p>{{ walletError }}</p>
      <button class="ghost" @click="refreshAll">重试</button>
    </div>

    <template v-if="wallet">
      <dl class="stat-grid">
        <div class="stat"><dt>可提现</dt><dd data-testid="wallet-withdrawable">¥{{ fmt(wallet.withdrawableAmount) }}</dd></div>
        <div class="stat"><dt>冻结</dt><dd data-testid="wallet-frozen">¥{{ fmt(wallet.frozenAmount) }}</dd></div>
        <div class="stat"><dt>奖励金</dt><dd data-testid="wallet-bonus">¥{{ fmt(wallet.bonusBalance) }}</dd></div>
        <div class="stat">
          <dt>授信额度</dt>
          <dd data-testid="wallet-credit">¥{{ fmt(wallet.creditUsed) }} / ¥{{ fmt(wallet.creditLimit) }}</dd>
        </div>
      </dl>

      <p v-if="hasDebt" class="debt" data-testid="wallet-debt">
        待还本金 ¥{{ fmt(wallet.creditUsed) }} · 待还利息 ¥{{ fmt(wallet.interestDue) }} ·
        {{ wallet.nextDueAt ? `到期 ${fmtTime(wallet.nextDueAt)}` : '暂无到期时间' }}
      </p>
      <p v-if="restricted" class="restricted-tip" data-testid="wallet-restricted-tip">
        钱包已被限制：可查询、还款与接收退款，暂不可充值、提现、转账或下单支付。
      </p>

      <div class="actions">
        <button data-testid="action-recharge" :disabled="restricted" @click="openPanel('recharge')">充值</button>
        <button data-testid="action-withdraw" :disabled="restricted" @click="openPanel('withdraw')">提现</button>
        <button data-testid="action-transfer" :disabled="restricted" @click="openPanel('transfer')">转账</button>
        <button data-testid="action-repay" :disabled="!hasDebt" @click="openPanel('repay')">还款</button>
      </div>

      <form v-if="panel" class="panel" data-testid="wallet-panel" @submit.prevent="submit">
        <h3>{{ PANEL_TITLE[panel] }}</h3>

        <label class="field">
          <span>金额（元）</span>
          <input
            v-model="amount"
            data-testid="wallet-amount"
            inputmode="decimal"
            autocomplete="off"
            placeholder="如 100.00"
          />
          <small v-if="fieldErrors.amount" class="field-error">{{ fieldErrors.amount }}</small>
        </label>
        <div class="chips">
          <button v-for="v in ['50', '100', '200', '500']" :key="v" type="button" class="chip" @click="amount = v">{{ v }}</button>
        </div>

        <label v-if="panel === 'transfer'" class="field">
          <span>收款钱包 ID</span>
          <input v-model="recipientWalletId" data-testid="wallet-recipient" inputmode="numeric" placeholder="如 1002" />
          <small v-if="fieldErrors.recipientWalletId" class="field-error">{{ fieldErrors.recipientWalletId }}</small>
        </label>

        <p v-if="panel === 'withdraw'" class="hint">手续费与奖励扣回以受理结果为准，净额 = 申请额 − 手续费 − 已消费奖励扣回。</p>
        <p v-if="panel === 'recharge'" class="hint">模拟通道：充值达到门槛时一次性发放固定奖励。</p>

        <p v-if="formError" class="form-error" data-testid="wallet-form-error">{{ formError }}</p>

        <div class="panel-actions">
          <button type="button" class="ghost" @click="openPanel('')">取消</button>
          <button type="submit" class="primary" :disabled="!canSubmit" data-testid="wallet-submit">
            {{ submitting ? '提交中…' : `${PANEL_TITLE[panel]}确认` }}
          </button>
        </div>
      </form>

      <section v-if="result" class="result" data-testid="wallet-result">
        <h3>{{ resultTitle }}</h3>
        <dl>
          <template v-if="panel === 'recharge'">
            <dt>充值金额</dt><dd>¥{{ fmt(result.amount) }}</dd>
            <dt>返利金额</dt><dd data-testid="result-bonus">¥{{ fmt(result.bonusAmount) }}</dd>
            <dt>实际入账</dt><dd>¥{{ fmt(result.creditedAmount) }}</dd>
            <dt>规则版本</dt><dd>v{{ result.ruleVersion }}</dd>
          </template>
          <template v-else-if="panel === 'withdraw'">
            <dt>申请金额</dt><dd>¥{{ fmt(result.amount) }}</dd>
            <dt>手续费</dt><dd>¥{{ fmt(result.feeAmount) }}</dd>
            <dt>奖励扣回</dt><dd>¥{{ fmt(result.bonusDeducted) }}</dd>
            <dt>到账净额</dt><dd data-testid="result-net">¥{{ fmt(result.netAmount) }}</dd>
            <dt>状态</dt><dd>{{ STATUS_TEXT[result.status] || result.status }}</dd>
          </template>
          <template v-else-if="panel === 'repay'">
            <dt>冲抵利息</dt><dd>¥{{ fmt(result.interestPaid) }}</dd>
            <dt>偿还本金</dt><dd>¥{{ fmt(result.principalPaid) }}</dd>
            <dt>流水号</dt><dd>{{ result.transactionId }}</dd>
          </template>
          <template v-else>
            <dt>金额</dt><dd>¥{{ fmt(result.amount) }}</dd>
            <dt>收款钱包</dt><dd>{{ result.toWalletId }}</dd>
            <dt>状态</dt><dd>{{ STATUS_TEXT[result.status] || result.status }}</dd>
          </template>
        </dl>
      </section>
    </template>

    <section class="txns">
      <div class="txns-head">
        <h3>资金流水</h3>
        <select v-model="type" data-testid="txn-type-filter" @change="loadTransactions(1)">
          <option v-for="[key, label] in TXN_TYPES" :key="key || 'all'" :value="key">{{ label }}</option>
        </select>
      </div>

      <p v-if="txnLoading" class="muted">流水加载中…</p>
      <p v-else-if="txnError" class="error-box" data-testid="txn-error">{{ txnError }}</p>
      <p v-else-if="!transactions.length" class="muted" data-testid="txn-empty">暂无资金流水</p>

      <ul v-else class="txn-list">
        <li v-for="txn in transactions" :key="txn.id" :data-testid="`txn-${txn.id}`" class="txn-row">
          <div class="txn-main">
            <span class="txn-type">{{ TXN_TEXT[txn.type] || txn.type }}</span>
            <span class="txn-amount" :class="{ out: isOutflow(txn) }">
              {{ isOutflow(txn) ? '−' : '+' }}¥{{ fmt(txn.amount) }}
            </span>
          </div>
          <div class="txn-meta">
            <span>{{ fmtTime(txn.createdAt) }}</span>
            <span class="txn-status" :class="txn.status.toLowerCase()">{{ STATUS_TEXT[txn.status] || txn.status }}</span>
          </div>
        </li>
      </ul>

      <div v-if="totalPages > 1" class="pager">
        <button :disabled="page <= 1 || txnLoading" data-testid="txn-prev" @click="loadTransactions(page - 1)">上一页</button>
        <span data-testid="txn-page">第 {{ page }} / {{ totalPages }} 页（{{ total }} 笔）</span>
        <button :disabled="page >= totalPages || txnLoading" data-testid="txn-next" @click="loadTransactions(page + 1)">下一页</button>
      </div>
    </section>

    <p v-if="!wallet && !walletLoading" class="muted">
      钱包接口未就绪时，这里只展示空态；后端部署后自动恢复。
    </p>
  </section>
</template>

<style scoped>
.wallet-page {
  max-width: 46rem;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 1rem;
}
.wallet-head {
  background: var(--brand-gradient);
  color: #fff;
  border-radius: var(--card-radius);
  padding: 1.2rem 1.4rem;
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 1rem;
}
.eyebrow {
  margin: 0;
  font-size: 0.85rem;
  opacity: 0.85;
}
.balance {
  margin: 0.2rem 0 0;
  font-size: 2.2rem;
  font-weight: 800;
  line-height: 1.1;
  word-break: break-all;
}
.balance-tip {
  margin: 0.2rem 0 0;
  font-size: 0.85rem;
  opacity: 0.9;
}
.wallet-status {
  background: rgba(255, 255, 255, 0.22);
  border-radius: 999px;
  padding: 0.2rem 0.8rem;
  font-size: 0.8rem;
  white-space: nowrap;
}
.wallet-status.restricted {
  background: #5c1b00;
}
.stat-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 0.6rem;
  margin: 0;
}
.stat {
  background: #fff;
  border-radius: 12px;
  padding: 0.8rem 0.9rem;
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.05);
  min-width: 0;
}
.stat dt {
  color: #999;
  font-size: 0.78rem;
}
.stat dd {
  margin: 0.25rem 0 0;
  font-weight: 700;
  color: #333;
  word-break: break-all;
}
.debt,
.restricted-tip {
  margin: 0;
  font-size: 0.85rem;
  border-radius: 10px;
  padding: 0.6rem 0.9rem;
}
.debt {
  background: #fff7f0;
  border: 1px solid #ffe3cf;
  color: #8a4b00;
}
.restricted-tip {
  background: #fff0f0;
  border: 1px solid #ffd9d9;
  color: #b3261e;
}
.actions {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 0.6rem;
}
.actions button {
  border: none;
  border-radius: 12px;
  background: #fff;
  color: #ff5000;
  font-weight: 700;
  padding: 0.75rem 0.4rem;
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.05);
  cursor: pointer;
}
.actions button:disabled {
  color: #c9c9c9;
  cursor: not-allowed;
}
.panel {
  background: #fff;
  border-radius: var(--card-radius);
  padding: 1rem 1.2rem;
  display: flex;
  flex-direction: column;
  gap: 0.7rem;
  box-shadow: 0 6px 24px rgba(0, 0, 0, 0.06);
}
.panel h3,
.txns h3,
.result h3 {
  margin: 0;
  font-size: 1rem;
}
.field {
  display: flex;
  flex-direction: column;
  gap: 0.3rem;
  font-size: 0.85rem;
  color: #666;
}
.field input,
.txns-head select {
  border: 1px solid #eee;
  border-radius: 10px;
  padding: 0.55rem 0.7rem;
  font: inherit;
  color: #333;
  background: #fff;
}
.field-error {
  color: #d4380d;
}
.chips {
  display: flex;
  gap: 0.4rem;
  flex-wrap: wrap;
}
.chip {
  border: 1px solid #ffd9c2;
  background: #fff6f0;
  color: #ff5000;
  border-radius: 999px;
  padding: 0.25rem 0.8rem;
  cursor: pointer;
  font-size: 0.82rem;
}
.hint {
  margin: 0;
  font-size: 0.8rem;
  color: #a07a55;
}
.form-error {
  margin: 0;
  color: #d4380d;
  font-size: 0.85rem;
}
.panel-actions {
  display: flex;
  justify-content: flex-end;
  gap: 0.6rem;
}
.panel-actions button {
  border-radius: 999px;
  padding: 0.5rem 1.4rem;
  font-weight: 700;
  cursor: pointer;
  border: none;
}
.primary {
  background: var(--brand-gradient);
  color: #fff;
}
.primary:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
.ghost {
  background: #f5f5f5;
  color: #666;
}
.result {
  background: #f6fff8;
  border: 1px solid #d6efdc;
  border-radius: var(--card-radius);
  padding: 1rem 1.2rem;
}
.result dl {
  display: grid;
  grid-template-columns: 7rem minmax(0, 1fr);
  gap: 0.35rem 0.8rem;
  margin: 0.6rem 0 0;
  font-size: 0.88rem;
}
.result dt {
  color: #7d8c82;
}
.result dd {
  margin: 0;
  color: #23582f;
  font-weight: 600;
  word-break: break-all;
}
.txns {
  background: #fff;
  border-radius: var(--card-radius);
  padding: 1rem 1.2rem;
  box-shadow: 0 6px 24px rgba(0, 0, 0, 0.06);
  display: flex;
  flex-direction: column;
  gap: 0.6rem;
}
.txns-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.6rem;
  flex-wrap: wrap;
}
.txn-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
}
.txn-row {
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
  padding: 0.7rem 0;
  border-bottom: 1px dashed #f0f0f0;
}
.txn-row:last-child {
  border-bottom: none;
}
.txn-main,
.txn-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.8rem;
}
.txn-type {
  font-weight: 600;
}
.txn-amount {
  color: #2f9e44;
  font-weight: 700;
}
.txn-amount.out {
  color: #333;
}
.txn-meta {
  color: #aaa;
  font-size: 0.8rem;
}
.txn-status {
  border-radius: 999px;
  padding: 0.05rem 0.5rem;
  background: #f2f2f2;
  color: #777;
}
.txn-status.succeeded {
  background: #eaf7ee;
  color: #2f9e44;
}
.txn-status.failed {
  background: #fdecea;
  color: #c62828;
}
.pager {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.6rem;
  font-size: 0.85rem;
  color: #888;
}
.pager button {
  border: 1px solid #eee;
  background: #fff;
  border-radius: 999px;
  padding: 0.3rem 0.9rem;
  cursor: pointer;
}
.pager button:disabled {
  color: #ccc;
  cursor: not-allowed;
}
.muted {
  color: #aaa;
  text-align: center;
  margin: 0;
}
.error-box {
  background: #fff7f5;
  border: 1px solid #ffd9cc;
  border-radius: 12px;
  padding: 0.8rem 1rem;
  color: #b3261e;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.8rem;
}
.error-box p {
  margin: 0;
  font-size: 0.88rem;
}
.error-box button {
  border: 1px solid #ffbfae;
  background: #fff;
  color: #b3261e;
  border-radius: 999px;
  padding: 0.3rem 0.9rem;
  cursor: pointer;
}
@media (max-width: 520px) {
  .stat-grid,
  .actions {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .balance {
    font-size: 1.8rem;
  }
  .wallet-page {
    gap: 0.7rem;
  }
}

.page-back {
  align-self: flex-start;
  border: none;
  background: transparent;
  color: #888;
  font-size: 0.85rem;
  cursor: pointer;
  padding: 0.1rem 0;
}
.page-back:hover {
  color: #ff5a1f;
}
</style>
