<script setup>
import { onMounted, ref } from 'vue'
import { readWallet, writeWallet } from '@/api/wallet'
import AdminShell from '@/components/AdminShell.vue'
import WalletRefundList from './WalletRefundList.vue'
import './wallet.css'

const list = ref({})
const rules = ref([])
const alerts = ref({})
const filterType = ref('')
const filterStatus = ref('')
const filterOwnerId = ref('')
const selected = ref(null)
const reason = ref('')
const policy = ref({})
const rule = ref({ minRechargeAmount: '1000', bonusAmount: '100', withdrawFeeBps: 0 })
const effective = ref('')
const busy = ref(false)
const message = ref('')

async function loadAlerts(page = 1) {
  try {
    alerts.value = await readWallet('/admin/wallet-alerts', { page, size: 8 })
  } catch (error) {
    message.value = error.message
  }
}

async function load(page = 1) {
  try {
    const params = { page, size: 8 }
    if (filterType.value) params.ownerType = filterType.value
    if (filterStatus.value) params.status = filterStatus.value
    if (filterType.value && filterOwnerId.value.trim()) params.ownerId = Number(filterOwnerId.value.trim())
    list.value = await readWallet('/admin/wallets', params)
    rules.value = (await readWallet('/admin/wallet-rules', { size: 6 })).items || []
  } catch (error) {
    message.value = error.message
  }
}

function select(row) {
  if (selected.value?.walletId === row.walletId) {
    selected.value = null
    return
  }
  selected.value = row
  reason.value = ''
  const { vip, creditLimit, graceDays, dailyInterestBps } = row.creditPolicy
  policy.value = { vip, creditLimit, graceDays, dailyInterestBps }
}

async function save(action) {
  if (busy.value) return
  busy.value = true
  message.value = ''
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
    message.value = '已保存并记录审计日志'
    await load(list.value.page || 1)
  } catch (error) {
    message.value = error.message
  } finally {
    busy.value = false
  }
}

onMounted(() => {
  load()
  loadAlerts()
})
</script>

<template>
  <AdminShell title="钱包与资金管理" subtitle="全站欠款风控告警、充提规则版本发布与账户授信/状态管控">
    <div class="wa-kpi-strip">
      <div class="wa-kpi" :class="{ warn: (alerts.total || 0) > 0 }">
        <span>待处理告警</span>
        <strong class="num">{{ alerts.total ?? 0 }}</strong>
      </div>
      <div class="wa-kpi">
        <span>活跃钱包数</span>
        <strong class="num">{{ list.total ?? 0 }}</strong>
      </div>
      <div class="wa-kpi">
        <span>规则版本数</span>
        <strong class="num">{{ rules.length }}</strong>
      </div>
    </div>

    <p v-if="message" role="status" class="wa-toast">{{ message }}</p>

    <div class="wallet-page wa-wide">
      <section>
        <div class="wallet-sec-head">
          <h3>欠款与对账告警</h3>
          <button type="button" class="ghost-sm" @click="loadAlerts()">刷新</button>
        </div>
        <p v-if="alerts.total === 0" class="wallet-empty">当前无欠款超限或对账异常告警</p>
        <article v-for="row in alerts.items" :key="row.walletId" class="wa-alert-row">
          <div class="wa-row-top">
            <strong class="num">{{ row.role === 'MERCHANT' ? '商家' : '顾客' }} #{{ row.ownerId }}</strong>
            <span v-if="row.deadline" class="wa-pill" :class="row.suspended ? 'danger' : 'warn'">
              {{ row.suspended ? '已暂停新单' : '欠款超限' }}
            </span>
          </div>
          <p v-if="row.deadline" class="num">
            本金 ¥{{ row.principal }} · 欠款限额 ¥{{ row.debtLimit }} · 补足期限 {{ new Date(row.deadline).toLocaleString() }}
          </p>
          <p v-if="row.issues" class="wa-issue-text">{{ row.issues }}</p>
        </article>
        <div v-if="(alerts.totalPages || 0) > 1" class="wallet-pager">
          <button type="button" class="ghost-sm" v-if="alerts.page > 1" @click="loadAlerts(alerts.page - 1)">上一页</button>
          <button type="button" class="ghost-sm" v-if="alerts.page < alerts.totalPages" @click="loadAlerts(alerts.page + 1)">下一页</button>
        </div>
      </section>

      <section>
        <div class="wallet-sec-head">
          <h3>充值与提现规则</h3>
          <small>按生效时间自动切换最新规则</small>
        </div>
        <form class="wa-rule-form" @submit.prevent="save('rule')">
          <label class="wa-field">
            <span>充值门槛（元）</span>
            <input required v-model="rule.minRechargeAmount" />
          </label>
          <label class="wa-field">
            <span>每满一次赠金（元）</span>
            <input required v-model="rule.bonusAmount" />
          </label>
          <label class="wa-field">
            <span>提现手续费（基点 = {{ (rule.withdrawFeeBps / 100).toFixed(2) }}%）</span>
            <input required type="number" min="0" max="9999" v-model.number="rule.withdrawFeeBps" />
          </label>
          <label class="wa-field">
            <span>生效时间</span>
            <input type="datetime-local" required v-model="effective" />
          </label>
          <div class="wa-form-submit">
            <button class="primary" :disabled="busy">发布规则</button>
          </div>
        </form>

        <div v-if="rules.length" class="wa-table-wrap">
          <table class="wa-table">
            <thead>
              <tr>
                <th>版本</th>
                <th>生效时间</th>
                <th>满额赠金</th>
                <th>提现费率</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="r in rules" :key="r.version">
                <td class="num">v{{ r.version }}</td>
                <td class="num">{{ new Date(r.effectiveFrom).toLocaleString() }}</td>
                <td class="num">单笔每满 ¥{{ r.minRechargeAmount }} 赠 ¥{{ r.bonusAmount }}</td>
                <td class="num">{{ (r.withdrawFeeBps / 100).toFixed(2) }}%</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <section>
        <div class="wallet-sec-head">
          <h3>钱包账户管理</h3>
          <div class="wa-filters">
            <select v-model="filterType" aria-label="角色筛选" @change="load(1)">
              <option value="">全部角色</option>
              <option value="CUSTOMER">顾客</option>
              <option value="MERCHANT">商家</option>
            </select>
            <select v-model="filterStatus" aria-label="状态筛选" @change="load(1)">
              <option value="">全部状态</option>
              <option value="ACTIVE">正常</option>
              <option value="RESTRICTED">受限</option>
            </select>
            <input
              v-if="filterType"
              v-model="filterOwnerId"
              type="number"
              min="1"
              placeholder="用户/商家 ID"
              class="wa-id-input"
              @keyup.enter="load(1)"
            />
            <button type="button" class="ghost-sm" @click="selected = null; load(1)">查询</button>
          </div>
        </div>

        <p v-if="!list.items?.length" class="wallet-empty">暂无匹配的钱包账户</p>
        <article v-for="row in list.items" :key="row.walletId" class="wa-account-row">
          <div class="wa-row-top">
            <div class="wa-acc-title">
              <span class="wa-role-tag" :class="row.ownerType.toLowerCase()">
                {{ row.ownerType === 'CUSTOMER' ? '顾客' : '商家' }}
              </span>
              <strong class="num">#{{ row.ownerId }}</strong>
              <span class="wa-pill" :class="row.status === 'ACTIVE' ? 'ok' : 'danger'">
                {{ row.status === 'ACTIVE' ? '正常' : '受限' }}
              </span>
              <span v-if="row.creditPolicy?.vip" class="wa-vip-badge">VIP</span>
              <code class="wa-code">{{ row.walletId }}</code>
            </div>
            <button type="button" class="ghost-sm" @click="select(row)">
              {{ selected?.walletId === row.walletId ? '收起' : '管理' }}
            </button>
          </div>

          <div v-if="selected?.walletId === row.walletId" class="wa-manage-panel">
            <p class="wa-credit-meta num" v-if="row.ownerType === 'CUSTOMER'">
              奖励额度 ¥{{ row.creditPolicy.creditReward }} · 总额度 ¥{{ row.creditPolicy.totalCreditLimit }} · 版本 v{{ row.version }}
            </p>
            <form v-if="row.ownerType === 'CUSTOMER'" class="wa-sub-form" @submit.prevent="save('credit-policy')">
              <label class="wa-check"><input type="checkbox" v-model="policy.vip" /> 开通 VIP</label>
              <label class="wa-field">
                <span>基础额度（元）</span>
                <input required v-model="policy.creditLimit" />
              </label>
              <label class="wa-field">
                <span>免息天数</span>
                <input required type="number" min="1" max="365" v-model.number="policy.graceDays" />
              </label>
              <label class="wa-field">
                <span>日利率（基点）</span>
                <input required type="number" min="0" max="1000" v-model.number="policy.dailyInterestBps" />
              </label>
              <button class="primary" :disabled="busy">保存授信</button>
            </form>
            <form class="wa-sub-form" @submit.prevent="save('status')">
              <input required v-model="reason" placeholder="请输入限制/恢复原因（记入审计日志）" style="flex: 1 1 14rem" />
              <button :disabled="busy">{{ row.status === 'ACTIVE' ? '限制钱包' : '恢复正常' }}</button>
            </form>
          </div>
        </article>

        <div v-if="(list.totalPages || 0) > 1" class="wallet-pager">
          <span class="wallet-pager-info">第 {{ list.page }} / {{ list.totalPages }} 页</span>
          <button type="button" class="ghost-sm" v-if="list.page > 1" @click="load(list.page - 1)">上一页</button>
          <button type="button" class="ghost-sm" v-if="list.page < list.totalPages" @click="load(list.page + 1)">下一页</button>
        </div>
      </section>

      <WalletRefundList @changed="load(list.page || 1)" />
    </div>
  </AdminShell>
</template>

<style scoped>
.wa-wide {
  max-width: none;
  margin: 0;
}
.wa-kpi-strip {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 0.75rem;
}
.wa-kpi {
  background: #ffffff;
  border: 1px solid var(--border-soft);
  border-radius: 14px;
  padding: 0.9rem 1.1rem;
  box-shadow: var(--shadow-card);
}
.wa-kpi.warn {
  background: #fff7f5;
  border-color: #ffd5cc;
}
.wa-kpi span {
  display: block;
  font-size: 0.78rem;
  color: var(--text-muted);
}
.wa-kpi strong {
  display: block;
  margin-top: 0.25rem;
  font-size: 1.5rem;
  color: var(--text-primary);
}
.wa-kpi.warn strong {
  color: #cf1322;
}
.wa-toast {
  margin: 0;
  padding: 0.6rem 0.9rem;
  border-radius: 10px;
  background: #fff5ed;
  border: 1px solid #ffd8be;
  color: #b53f00;
  font-size: 0.86rem;
  font-weight: 500;
}
.wa-rule-form {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 0.65rem;
  align-items: end;
}
.wa-form-submit {
  grid-column: 1 / -1;
  display: flex;
  justify-content: flex-end;
}
.wa-field {
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
  font-size: 0.78rem;
  color: var(--text-secondary);
}
.wa-table-wrap {
  margin-top: 0.9rem;
  overflow-x: auto;
}
.wa-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 0.85rem;
}
.wa-table th,
.wa-table td {
  padding: 0.58rem 0.75rem;
  text-align: left;
  border-bottom: 1px solid var(--border-line);
}
.wa-table th {
  background: var(--surface-subtle);
  color: var(--text-secondary);
  font-weight: 600;
  font-size: 0.78rem;
}
.wa-filters {
  display: flex;
  align-items: center;
  gap: 0.45rem;
  flex-wrap: wrap;
}
.wa-id-input {
  width: 7.5rem;
}
.wa-row-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.65rem;
  flex-wrap: wrap;
}
.wa-acc-title {
  display: flex;
  align-items: center;
  gap: 0.45rem;
  flex-wrap: wrap;
}
.wa-role-tag {
  font-size: 0.73rem;
  font-weight: 600;
  padding: 0.14rem 0.5rem;
  border-radius: 6px;
  background: #eff4ff;
  color: #1d5bd6;
}
.wa-role-tag.merchant {
  background: #fff3eb;
  color: #d94600;
}
.wa-pill {
  padding: 0.14rem 0.55rem;
  border-radius: 999px;
  font-size: 0.74rem;
  font-weight: 600;
}
.wa-pill.ok {
  background: #edf9f0;
  color: #1f7a3e;
}
.wa-pill.warn {
  background: #fff5ed;
  color: #d94600;
}
.wa-pill.danger {
  background: #fff2f0;
  color: #cf1322;
}
.wa-vip-badge {
  padding: 0.12rem 0.46rem;
  border-radius: 999px;
  font-size: 0.72rem;
  font-weight: 700;
  background: linear-gradient(135deg, #ffe066, #f5b400);
  color: #5b3800;
}
.wa-code {
  font-family: var(--font-mono);
  font-size: 0.76rem;
  color: var(--text-muted);
}
.wa-issue-text {
  color: #cf1322;
  font-size: 0.84rem;
}
.wa-manage-panel {
  margin-top: 0.75rem;
  padding: 0.9rem 1rem;
  border-radius: 12px;
  background: var(--surface-subtle);
  border: 1px solid var(--border-line);
  display: flex;
  flex-direction: column;
  gap: 0.7rem;
}
.wa-credit-meta {
  margin: 0;
  font-size: 0.82rem;
  color: var(--text-secondary);
}
.wa-sub-form {
  display: flex;
  align-items: flex-end;
  gap: 0.6rem;
  flex-wrap: wrap;
}
.wa-check {
  display: inline-flex;
  align-items: center;
  gap: 0.35rem;
  font-size: 0.86rem;
  font-weight: 600;
  padding-bottom: 0.55rem;
}
@media (max-width: 720px) {
  .wa-rule-form {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .wa-kpi-strip {
    grid-template-columns: 1fr;
  }
}
</style>
