<script setup>
import { computed, ref, watch } from 'vue'
import { readWallet } from '@/api/wallet'

const props = defineProps({ wallet: { type: Object, required: true }, busy: Boolean })
const emit = defineEmits(['repay'])
const expanded = ref(false)
const debts = ref({})
const loading = ref(false)
const error = ref('')
const selected = ref(null)
const statuses = { CURRENT: '免息期内', OVERDUE: '已逾期', SETTLED: '已结清' }
const positive = (value) => Number(value) > 0
const date = (value) => new Date(value).toLocaleString('zh-CN', { hour12: false })
const usedPercent = computed(() =>
  positive(props.wallet.creditLimit)
    ? Math.min(100, (Number(props.wallet.creditUsed) / Number(props.wallet.creditLimit)) * 100)
    : 0,
)
let generation = 0

async function load(page = 1) {
  const current = ++generation
  loading.value = true
  error.value = ''
  selected.value = null
  try {
    const result = await readWallet('/wallets/me/debts', { page, size: 5 })
    if (generation === current) debts.value = result
  } catch (e) {
    if (generation === current) error.value = e.message
  } finally {
    if (generation === current) loading.value = false
  }
}

async function detail(orderId) {
  if (selected.value?.orderId === orderId) {
    selected.value = null
    return
  }
  const current = ++generation
  error.value = ''
  try {
    const result = await readWallet('/wallets/me/debts/' + orderId)
    if (generation === current) selected.value = result
  } catch (e) {
    if (generation === current) error.value = e.message
  }
}

function toggle() {
  expanded.value = !expanded.value
  if (expanded.value) load()
}
watch(() => props.wallet, () => {
  if (expanded.value) load()
})
</script>

<template>
  <section class="credit">
    <div class="line head">
      <div class="credit-title-wrap">
        <h3>{{ wallet.vip ? 'VIP 授信' : '授信与还款' }}</h3>
        <span v-if="wallet.vip" class="vip-pill">VIP</span>
      </div>
      <button type="button" class="text-link" :aria-expanded="expanded" @click="toggle">
        {{ expanded ? '收起明细' : '透支明细' }} {{ expanded ? '−' : '＋' }}
      </button>
    </div>

    <template v-if="wallet.vip || positive(wallet.totalRepaymentAmount) || positive(wallet.creditLimit)">
      <div class="line">
        <span>可用额度 <strong class="available">¥{{ wallet.availableCredit }}</strong></span>
        <small class="num">已用 ¥{{ wallet.creditUsed }} / 总额 ¥{{ wallet.creditLimit }}</small>
      </div>
      <div class="meter" aria-hidden="true"><div :style="{ width: usedPercent + '%' }"></div></div>
      <div class="line meta-line">
        <small>基础额度 ¥{{ wallet.baseCreditLimit }} · 提前还款提额 ¥{{ wallet.creditReward }}</small>
        <small class="grace-pill">新透支免息 {{ wallet.graceDays }} 天</small>
      </div>
      <p class="note" v-if="wallet.vip && wallet.status === 'ACTIVE'">
        到期前还清整笔债务可增加原透支本金的 5% 作为授信额度，累计最高为基础额度的 20%。
      </p>
      <p v-else class="note">当前无法新增透支，已有欠款可继续偿还。</p>

      <div class="totals">
        <div><small>全部结清金额</small><strong>¥{{ wallet.totalRepaymentAmount }}</strong></div>
        <div :class="{ overdue: positive(wallet.overdueAmount) }">
          <small>已逾期应还</small><strong>¥{{ wallet.overdueAmount }}</strong>
        </div>
        <div><small>未到期本金</small><strong>¥{{ wallet.unexpiredPrincipal }}</strong></div>
      </div>

      <p v-if="wallet.nextDueAt" class="due-line">最早未结清到期时间　{{ date(wallet.nextDueAt) }}</p>
      <p v-if="positive(wallet.totalRepaymentAmount)" class="breakdown-line">
        已逾期本金 ¥{{ wallet.overduePrincipal }} · 待还利息 ¥{{ wallet.interestDue }}
      </p>

      <div v-if="positive(wallet.totalRepaymentAmount)" class="choices">
        <button type="button" class="credit-primary" :disabled="busy" @click="emit('repay', wallet.totalRepaymentAmount)">
          全部结清
        </button>
        <button type="button" :disabled="busy || !positive(wallet.overdueAmount)" @click="emit('repay', wallet.overdueAmount)">
          偿还逾期
        </button>
        <button type="button" :disabled="busy" @click="emit('repay', '')">自定义还款</button>
      </div>
      <small v-else>当前没有待还款项</small>
    </template>
    <p v-else class="note">当前未开通授信。可在透支明细中查看历史记录。</p>

    <div v-if="expanded" class="debts">
      <p v-if="error" role="alert">{{ error }}</p>
      <p v-if="loading" class="note">正在查询透支记录…</p>
      <p v-else-if="debts.total === 0" class="note">暂无透支记录</p>
      <article v-for="row in debts.items" :key="row.orderId" class="debt-row">
        <button
          type="button"
          class="line entry"
          :aria-expanded="selected?.orderId === row.orderId"
          :disabled="loading"
          @click="detail(row.orderId)"
        >
          <span>订单 #{{ row.orderId }} · <em class="debt-state" :class="row.status.toLowerCase()">{{ statuses[row.status] }}</em></span>
          <strong class="num">待还 ¥{{ row.totalRepaymentAmount }} {{ selected?.orderId === row.orderId ? '−' : '＋' }}</strong>
        </button>
        <small class="num">到期 {{ date(row.dueAt) }} · 本金 ¥{{ row.outstandingPrincipal }} · 利息 ¥{{ row.interestDue }}</small>
        <p v-if="selected?.orderId === row.orderId" class="debt-detail-card">
          原透支 ¥{{ selected.originalPrincipal }} · 逾期日利率 {{ selected.dailyInterestBps / 100 }}% · 本单提额 ¥{{ selected.creditIncrease }}
        </p>
      </article>
      <div v-if="(debts.totalPages || 0) > 1" class="wallet-pager">
        <button type="button" class="ghost-sm" v-if="debts.page > 1" :disabled="loading" @click="load(debts.page - 1)">上一页</button>
        <button type="button" class="ghost-sm" v-if="debts.page < debts.totalPages" :disabled="loading" @click="load(debts.page + 1)">下一页</button>
      </div>
    </div>
  </section>
</template>

<style scoped>
.credit {
  font-variant-numeric: tabular-nums;
}
.line,
.choices {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 0.55rem;
}
.line {
  justify-content: space-between;
}
.head {
  margin-bottom: 0.85rem;
}
.credit-title-wrap {
  display: flex;
  align-items: center;
  gap: 0.5rem;
}
.vip-pill {
  padding: 0.14rem 0.52rem;
  border-radius: 999px;
  font-size: 0.72rem;
  font-weight: 700;
  background: linear-gradient(135deg, #ffe066, #f5b400);
  color: #5b3800;
}
.grace-pill {
  padding: 0.14rem 0.55rem;
  border-radius: 999px;
  background: #fff5ed;
  color: #c74700;
  font-weight: 600;
}
.credit .text-link,
.credit .entry {
  border: 0;
  background: transparent;
  padding: 0.25rem 0;
  margin-right: 0;
  color: var(--brand-primary-deep);
}
.credit .entry {
  width: 100%;
  margin-bottom: 0.3rem;
  color: var(--text-primary);
}
.available {
  color: var(--brand-primary);
  font-family: var(--font-num);
  font-size: 1.45rem;
  font-weight: 700;
}
.meter {
  border-radius: 999px;
  background: #f2ebe6;
  height: 0.5rem;
  margin: 0.75rem 0;
  overflow: hidden;
}
.meter div {
  height: 100%;
  border-radius: 999px;
  background: var(--brand-gradient);
  transition: width 0.25s ease;
}
.totals {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 0.6rem;
  margin: 1rem 0 0.8rem;
}
.totals div {
  border-radius: 12px;
  padding: 0.75rem 0.85rem;
  background: var(--surface-subtle);
  border: 1px solid var(--border-line);
}
.totals strong {
  display: block;
  font-family: var(--font-num);
  font-size: clamp(1rem, 3vw, 1.28rem);
  margin-top: 0.32rem;
}
.totals .overdue {
  color: #cf1322;
  background: #fff2f0;
  border-color: #ffccc7;
}
.credit .note {
  font-size: 0.84rem;
  color: var(--text-secondary);
}
.due-line,
.breakdown-line {
  font-size: 0.85rem;
  color: var(--text-secondary);
}
.credit-primary {
  border: none !important;
  background: var(--brand-gradient) !important;
  color: #ffffff !important;
  box-shadow: 0 4px 12px rgba(255, 85, 0, 0.2);
}
.debts {
  margin-top: 1rem;
}
.debt-state {
  font-style: normal;
  font-size: 0.76rem;
  padding: 0.1rem 0.45rem;
  border-radius: 999px;
  background: #f0f2f5;
  color: var(--text-secondary);
}
.debt-state.overdue {
  background: #fff2f0;
  color: #cf1322;
}
.debt-state.current {
  background: #fff5ed;
  color: #d94600;
}
.debt-state.settled {
  background: #edf9f0;
  color: #1f7a3e;
}
.debt-detail-card {
  margin-top: 0.45rem;
  padding: 0.55rem 0.75rem;
  border-radius: 10px;
  background: #fff8f3;
  color: #8c3a0a;
  font-size: 0.82rem;
}
@media (max-width: 520px) {
  .totals {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .totals div:first-child {
    grid-column: 1 / -1;
  }
}
</style>
