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
const positive = value => Number(value) > 0
const date = value => new Date(value).toLocaleString('zh-CN', { hour12: false })
const usedPercent = computed(() => positive(props.wallet.creditLimit)
  ? Math.min(100, Number(props.wallet.creditUsed) / Number(props.wallet.creditLimit) * 100) : 0)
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
watch(() => props.wallet, () => { if (expanded.value) load() })
</script>

<template>
  <section class="credit">
    <div class="line">
      <h3>{{ wallet.vip ? 'VIP 授信' : '授信与还款' }}</h3>
      <button type="button" class="text-link" :aria-expanded="expanded" @click="toggle">
        {{ expanded ? '收起明细' : '透支明细' }} {{ expanded ? '−' : '＋' }}
      </button>
    </div>
    <template v-if="wallet.vip || positive(wallet.totalRepaymentAmount) || positive(wallet.creditLimit)">
      <div class="line">
        <span>可用额度 <strong class="available">¥{{ wallet.availableCredit }}</strong></span>
        <small>已用 ¥{{ wallet.creditUsed }} / 总额 ¥{{ wallet.creditLimit }}</small>
      </div>
      <div class="meter" aria-hidden="true"><div :style="{ width: usedPercent + '%' }"></div></div>
      <div class="line">
        <small>基础额度 ¥{{ wallet.baseCreditLimit }} · 提前还款提额 ¥{{ wallet.creditReward }}</small>
        <small>新透支免息 {{ wallet.graceDays }} 天</small>
      </div>
      <p class="note" v-if="wallet.vip && wallet.status === 'ACTIVE'">到期前还清整笔债务可增加原透支本金的 5% 作为授信额度，累计最高为基础额度的 20%。</p>
      <p v-else class="note">当前无法新增透支，已有欠款可继续偿还。</p>
      <div class="totals">
        <div><small>全部结清金额</small><strong>¥{{ wallet.totalRepaymentAmount }}</strong></div>
        <div :class="{ overdue: positive(wallet.overdueAmount) }"><small>已逾期应还</small><strong>¥{{ wallet.overdueAmount }}</strong></div>
        <div><small>未到期本金</small><strong>¥{{ wallet.unexpiredPrincipal }}</strong></div>
      </div>
      <p v-if="wallet.nextDueAt">最早未结清到期时间　{{ date(wallet.nextDueAt) }}</p>
      <p v-if="positive(wallet.totalRepaymentAmount)">
        已逾期本金 ¥{{ wallet.overduePrincipal }} · 待还利息 ¥{{ wallet.interestDue }}
      </p>
      <div v-if="positive(wallet.totalRepaymentAmount)" class="choices">
        <button type="button" class="primary" :disabled="busy" @click="emit('repay', wallet.totalRepaymentAmount)">全部结清</button>
        <button type="button" :disabled="busy || !positive(wallet.overdueAmount)" @click="emit('repay', wallet.overdueAmount)">偿还逾期</button>
        <button type="button" :disabled="busy" @click="emit('repay', '')">自定义还款</button>
      </div>
      <small v-else>当前没有待还款项</small>
    </template>
    <p v-else class="note">当前未开通授信。可在透支明细中查看历史记录。</p>
    <div v-if="expanded" class="debts">
      <p v-if="error" role="alert">{{ error }}</p>
      <p v-if="loading">正在查询透支记录…</p>
      <p v-else-if="debts.total === 0">暂无透支记录</p>
      <article v-for="row in debts.items" :key="row.orderId">
        <button type="button" class="line entry" :aria-expanded="selected?.orderId === row.orderId"
          :disabled="loading" @click="detail(row.orderId)">
          <span>订单 #{{ row.orderId }} · {{ statuses[row.status] }}</span>
          <strong>待还 ¥{{ row.totalRepaymentAmount }} {{ selected?.orderId === row.orderId ? '−' : '＋' }}</strong>
        </button>
        <small>到期 {{ date(row.dueAt) }} · 本金 ¥{{ row.outstandingPrincipal }} · 利息 ¥{{ row.interestDue }}</small>
        <p v-if="selected?.orderId === row.orderId" class="note">
          原透支 ¥{{ selected.originalPrincipal }} · 逾期日利率 {{ selected.dailyInterestBps / 100 }}% · 本单提额 ¥{{ selected.creditIncrease }}
        </p>
      </article>
      <button v-if="debts.page > 1" :disabled="loading" @click="load(debts.page - 1)">上一页</button>
      <button v-if="debts.page < debts.totalPages" :disabled="loading" @click="load(debts.page + 1)">下一页</button>
    </div>
  </section>
</template>

<style scoped>
.credit { font-variant-numeric: tabular-nums; }
.line, .choices { display: flex; align-items: center; flex-wrap: wrap; gap: .5rem; }
.line { justify-content: space-between; }
.credit h3 { margin: 0; }
.credit .line:first-child { margin-bottom: .7rem; }
.credit .text-link, .credit .entry { border: 0; padding: .25rem 0; margin-right: 0; }
.credit .entry { width: 100%; margin-bottom: .3rem; }
.available { color: #086e70; font-size: 1.4rem; }
.meter { border-radius: 1rem; background: #e1eeef; height: .45rem; margin: .7rem 0; overflow: hidden; }
.meter div { height: 100%; background: #0c7779; }
.totals { display: grid; grid-template-columns: repeat(3,minmax(0,1fr)); gap: .5rem; margin: 1rem 0; }
.totals div { border-radius: .7rem; padding: .75rem; background: #f0f6f7; }
.totals strong { display: block; font-size: clamp(.95rem,3vw,1.25rem); margin-top: .4rem; }
.totals .overdue { color: #a83816; background: #fff2ea; }
.credit .note { font-size: .86rem; color: #52657a; }
.debts { margin-top: 1rem; }
@media (max-width: 520px) {
  .totals { grid-template-columns: repeat(2,minmax(0,1fr)); }
  .totals div:first-child { grid-column: 1/-1; }
}
</style>
