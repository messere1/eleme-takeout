<script setup>
import { onMounted, ref } from 'vue'
import { readWallet, writeWallet } from '@/api/wallet'
import WalletRefundList from './WalletRefundList.vue'
import './wallet.css'

const list = ref({})
const rules = ref([])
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
onMounted(() => load())
</script>
<template>
  <main class="wallet-page">
    <h2>钱包管理</h2>
    <p role="status">{{ message }}</p>
    <section>
      <h3>充值与提现规则</h3>
      <form @submit.prevent="save('rule')">
        <label>充值门槛（元） <input required v-model="rule.minRechargeAmount"></label>
        <label>赠金（元） <input required v-model="rule.bonusAmount"></label>
        <label>手续费（基点） <input required type="number" min="0" max="9999" v-model.number="rule.withdrawFeeBps"></label>
        <label>生效时间 <input type="datetime-local" required v-model="effective"></label>
        <button class="primary" :disabled="busy">发布规则</button>
      </form>
      <p v-for="r in rules" :key="r.version">第 {{ r.version }} 版 · {{ new Date(r.effectiveFrom).toLocaleString() }} 起，满 {{ r.minRechargeAmount }} 赠 {{ r.bonusAmount }}，手续费 {{ r.withdrawFeeBps / 100 }}%</p>
    </section>
    <section>
      <h3>账户 <button @click="selected = null; load()">刷新</button></h3>
      <article v-for="row in list.items" :key="row.walletId">
        <button @click="select(row)">管理</button>
        {{ row.ownerType === 'CUSTOMER' ? '顾客' : '商家' }} #{{ row.ownerId }} · {{ row.status === 'ACTIVE' ? '正常' : '受限' }}
        <small>{{ row.walletId }}</small>
        <template v-if="selected?.walletId === row.walletId">
          <form @submit.prevent="save('credit-policy')">
            <label><input type="checkbox" v-model="policy.vip"> VIP</label>
            <label>额度（元） <input required v-model="policy.creditLimit"></label>
            <label>宽限天数 <input required type="number" min="1" max="365" v-model.number="policy.graceDays"></label>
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
