<script setup>
// 虚拟钱包（SRS V2.0 §7.5 / FR-W）：五个余额维度 + 四类资金操作 + 流水筛选分页。
// 所有金额都是后端返回的定点字符串，前端只做展示与格式校验，不自行做除法。
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { describeError, fieldErrorsOf } from '@/api/v2/client'
import { getMyWallet, listTransactions, recharge, repay, transfer, withdraw } from '@/api/v2/wallet'
import { isPositiveMoney } from '@/utils/money'
import { formatDateTime, formatMoney } from '@/utils/format'
import { WALLET_PANEL_CONFIG } from '@/domain/wallet'
import { usePagedList } from '@/composables/usePagedList'
import WalletActionPanel from '@/components/wallet/WalletActionPanel.vue'
import WalletResult from '@/components/wallet/WalletResult.vue'
import WalletTransactionList from '@/components/wallet/WalletTransactionList.vue'

const PAGE_SIZE = 10
const router = useRouter()

// 从个人中心进来的页面保留“返回我的”；直接打开链接时退回个人中心。
function goBack() {
  router.push('/profile')
}

const wallet = ref(null)
const walletError = ref('')
const walletLoading = ref(false)

const type = ref('')
const {
  items: transactions,
  page,
  totalPages,
  total,
  loading: txnLoading,
  error: txnError,
  load: loadTransactions,
} = usePagedList(
  ({ page: nextPage, size, filter }) => listTransactions({ type: filter || undefined, page: nextPage, size }),
  { pageSize: PAGE_SIZE, errorText: describeError, getFilter: () => type.value },
)

const panel = ref('') // recharge | withdraw | transfer | repay
const amount = ref('')
const recipientWalletId = ref('')
const submitting = ref(false)
const formError = ref('')
const fieldErrors = ref({})
const result = ref(null)
const resultTitle = ref('')

// 资金操作策略表：面板 key -> 提交函数（新增操作只需登记一条）。
const SUBMIT_ACTIONS = {
  recharge: (amountText) => recharge({ amount: amountText }),
  withdraw: (amountText) => withdraw({ amount: amountText }),
  transfer: (amountText, walletId) => transfer({ recipientWalletId: Number(walletId), amount: amountText }),
  repay: (amountText) => repay({ amount: amountText }),
}

const restricted = computed(() => wallet.value?.status === 'RESTRICTED')
const hasDebt = computed(
  () => Number(wallet.value?.creditUsed || 0) > 0 || Number(wallet.value?.interestDue || 0) > 0,
)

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
  const action = SUBMIT_ACTIONS[panel.value]
  if (!action) return
  submitting.value = true
  formError.value = ''
  fieldErrors.value = {}
  result.value = null
  const payloadAmount = amount.value.trim()
  try {
    const data = await action(payloadAmount, recipientWalletId.value.trim())
    resultTitle.value = WALLET_PANEL_CONFIG[panel.value]?.resultTitle || ''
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
        <p v-if="wallet" data-testid="wallet-balance" class="balance">¥{{ formatMoney(wallet.availableAmount) }}</p>
        <p v-else class="balance">—</p>
        <p class="balance-tip">
          可用余额<span v-if="wallet">（含奖励金 ¥{{ formatMoney(wallet.bonusBalance) }}）</span>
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
        <div class="stat"><dt>可提现</dt><dd data-testid="wallet-withdrawable">¥{{ formatMoney(wallet.withdrawableAmount) }}</dd></div>
        <div class="stat"><dt>冻结</dt><dd data-testid="wallet-frozen">¥{{ formatMoney(wallet.frozenAmount) }}</dd></div>
        <div class="stat"><dt>奖励金</dt><dd data-testid="wallet-bonus">¥{{ formatMoney(wallet.bonusBalance) }}</dd></div>
        <div class="stat">
          <dt>授信额度</dt>
          <dd data-testid="wallet-credit">¥{{ formatMoney(wallet.creditUsed) }} / ¥{{ formatMoney(wallet.creditLimit) }}</dd>
        </div>
      </dl>

      <p v-if="hasDebt" class="debt" data-testid="wallet-debt">
        待还本金 ¥{{ formatMoney(wallet.creditUsed) }} · 待还利息 ¥{{ formatMoney(wallet.interestDue) }} ·
        {{ wallet.nextDueAt ? `到期 ${formatDateTime(wallet.nextDueAt, '—')}` : '暂无到期时间' }}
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

      <WalletActionPanel
        v-if="panel"
        v-model:amount="amount"
        v-model:wallet-id="recipientWalletId"
        :panel="panel"
        :submitting="submitting"
        :form-error="formError"
        :field-errors="fieldErrors"
        :can-submit="canSubmit"
        @close="openPanel('')"
        @submit="submit"
      />

      <WalletResult v-if="result" :panel="panel" :result="result" :title="resultTitle" />
    </template>

    <WalletTransactionList
      v-model:type="type"
      :items="transactions"
      :loading="txnLoading"
      :error="txnError"
      :page="page"
      :total-pages="totalPages"
      :total="total"
      :wallet="wallet"
      @filter-change="loadTransactions(1)"
      @prev="loadTransactions(page - 1)"
      @next="loadTransactions(page + 1)"
    />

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
