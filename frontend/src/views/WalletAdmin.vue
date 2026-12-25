<script setup>
import { onMounted, ref } from 'vue'
import { readWallet, writeWallet } from '@/api/wallet'
import WalletRefundList from './WalletRefundList.vue'
import './wallet.css'

const list = ref({})
const rules = ref([])
const alerts = ref({})
async function loadAlerts(page = 1) {
  try {
    alerts.value = await readWallet('/admin/wallet-alerts', { page, size: 8 })
  } catch (error) { message.value = error.message }
}
const selected = ref(null)
const reason = ref('')
const policy = ref({})
const rule = ref({ minRechargeAmount: '1000', bonusAmount: '100', withdrawFeeBps: 0 })
const effective = ref('')
const busy = ref(false)
const message = ref('')

async function load(page = 1) {
  try {
    list.value = await readWallet('/admin/wallets', { page, size: 8 })
    rules.value = (await readWallet('/admin/wallet-rules', { size: 5 })).items
  } catch (error) { message.value = error.message }
}
function select(row) {
  selected.value = row
  reason.value = ''
  const { vip, creditLimit, graceDays, dailyInterestBps } = row.creditPolicy
  policy.value = { vip, creditLimit, graceDays, dailyInterestBps }
}
async function save(action) {
  if (busy.value) return
  busy.value = true
  try {
    if (action === 'rule') {
      await writeWallet('/admin/wallet-rules', { ...rule.value, effectiveFrom: new Date(effective.value).toISOString() })
    } else {
      const row = selected.value
      const status = row.status === 'ACTIVE' ? 'RESTRICTED' : 'ACTIVE'
      const data = action === 'status' ? { status, reason: reason.value } : policy.value
      await writeWallet('/admin/wallets/' + row.walletId + '/' + action, { ...data, expectedVersion: row.version }, 'patch')
      selected.value = null
    }
    message.value = '已保存'
    await load(list.value.page)
  } catch (error) { message.value = error.message }
  finally { busy.value = false }
}
onMounted(() => { load(); loadAlerts() })
</script>
<template>
  <main class="wallet-page">
    <h2>钱包管理</h2>
    <p role="status">{{ message }}</p>
    <section>
      <h3>欠款与对账告警 <button @click="loadAlerts()">刷新</button></h3>
      <p v-if="alerts.total === 0">暂无告警</p>
      <article v-for="row in alerts.items" :key="row.walletId">
        {{ row.role === 'MERCHANT' ? '商家' : '顾客' }} #{{ row.ownerId }}
        <strong v-if="row.deadline">{{ row.suspended ? '已暂停新单' : '欠款超限' }}</strong>
        <p v-if="row.deadline">本金 ¥{{ row.principal }} · 欠款限额 ¥{{ row.debtLimit }} · 补足期限 {{ new Date(row.deadline).toLocaleString() }}</p>
        <p v-if="row.issues">{{ row.issues }}</p>
      </article>
      <button v-if="alerts.page > 1" @click="loadAlerts(alerts.page - 1)">上一页</button>
      <button v-if="alerts.page < alerts.totalPages" @click="loadAlerts(alerts.page + 1)">下一页</button>
    </section>
    <section>
      <h3>充值与提现规则</h3>
      <form @submit.prevent="save('rule')">
        <label>充值门槛（元） <input required v-model="rule.minRechargeAmount"></label>
        <label>每满一次赠金（元） <input required v-model="rule.bonusAmount"></label>
        <label>手续费（基点） <input required type="number" min="0" max="9999" v-model.number="rule.withdrawFeeBps"></label>
        <label>生效时间 <input type="datetime-local" required v-model="effective"></label>
        <button class="primary" :disabled="busy">发布规则</button>
      </form>
      <p v-for="r in rules" :key="r.version">第 {{ r.version }} 版 · {{ new Date(r.effectiveFrom).toLocaleString() }} 起，单笔每满 {{ r.minRechargeAmount }} 赠 {{ r.bonusAmount }}，手续费 {{ r.withdrawFeeBps / 100 }}%</p>
    </section>
    <section>
      <h3>账户 <button @click="selected = null; load()">刷新</button></h3>
      <article v-for="row in list.items" :key="row.walletId">
        <button @click="select(row)">管理</button>
        {{ row.ownerType === 'CUSTOMER' ? '顾客' : '商家' }} #{{ row.ownerId }} · {{ row.status === 'ACTIVE' ? '正常' : '受限' }}
        <small>{{ row.walletId }}</small>
        <template v-if="selected?.walletId === row.walletId">
          <p>奖励额度 ¥{{ row.creditPolicy.creditReward }} · 总额度 ¥{{ row.creditPolicy.totalCreditLimit }}</p>
          <form @submit.prevent="save('credit-policy')">
            <label><input type="checkbox" v-model="policy.vip"> VIP</label>
            <label>基础额度（元） <input required v-model="policy.creditLimit"></label>
            <label>免息天数 <input required type="number" min="1" max="365" v-model.number="policy.graceDays"></label>
            <label>日利率（基点） <input required type="number" min="0" max="1000" v-model.number="policy.dailyInterestBps"></label>
            <button :disabled="busy">保存授信</button>
          </form>
          <form @submit.prevent="save('status')">
            <input required v-model="reason" placeholder="变更原因">
            <button :disabled="busy">{{ row.status === 'ACTIVE' ? '限制钱包' : '恢复正常' }}</button>
          </form>
        </template>
      </article>
      <button v-if="list.page > 1" @click="load(list.page - 1)">上一页</button>
      <button v-if="list.page < list.totalPages" @click="load(list.page + 1)">下一页</button>
    </section>
    <WalletRefundList />
  </main>
</template>
