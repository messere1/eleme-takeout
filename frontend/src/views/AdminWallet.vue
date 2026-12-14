<script setup>
// 管理端 · 钱包规则与额度（SRS V2.0 FR-W07/FR-A01 / §7.5）。
// 规则按版本生效；额度与账户状态更新要求回传 expectedVersion，冲突即提示刷新重试。
import { onMounted, ref } from 'vue'
import AdminShell from '@/components/AdminShell.vue'
import { describeError } from '@/api/v2/client'
import { createWalletRule, listWalletRules, updateCreditPolicy, updateWalletStatus } from '@/api/v2/admin'
import { isMoneyFormat, isPositiveMoney } from '@/utils/money'

const rules = ref([])
const rulesError = ref('')
const loading = ref(false)

const ruleForm = ref({ minRechargeAmount: '100.00', bonusAmount: '10.00', withdrawFeeBps: '6', effectiveFrom: '' })
const ruleError = ref('')
const ruleOk = ref('')
const savingRule = ref(false)

const creditForm = ref({ walletId: '', vip: false, creditLimit: '0.00', graceDays: '7', dailyInterestBps: '5', expectedVersion: '0' })
const creditError = ref('')
const creditOk = ref('')
const savingCredit = ref(false)

const statusForm = ref({ walletId: '', status: 'ACTIVE', reason: '', expectedVersion: '0' })
const statusError = ref('')
const statusOk = ref('')
const savingStatus = ref(false)

const STATUS_TEXT = { ACTIVE: '正常', RESTRICTED: '受限' }

function fmt(value) {
  return (Number(value) || 0).toFixed(2)
}

function fmtTime(value) {
  return value ? String(value).replace('T', ' ').slice(0, 16) : '—'
}

function isInt(raw, min, max) {
  const text = String(raw).trim()
  if (!/^\d+$/.test(text)) return false
  const value = Number(text)
  return value >= min && value <= max
}

async function loadRules() {
  loading.value = true
  rulesError.value = ''
  try {
    const data = await listWalletRules()
    rules.value = data?.items || (Array.isArray(data) ? data : [])
  } catch (error) {
    rules.value = []
    rulesError.value = describeError(error)
  } finally {
    loading.value = false
  }
}

async function submitRule() {
  ruleError.value = ''
  ruleOk.value = ''
  const form = ruleForm.value
  if (!isPositiveMoney(form.minRechargeAmount)) {
    ruleError.value = '充值门槛需为 0.01～99999999.99'
    return
  }
  if (!isMoneyFormat(form.bonusAmount)) {
    ruleError.value = '奖励金额需为 0.00～99999999.99'
    return
  }
  if (!isInt(form.withdrawFeeBps, 0, 9999)) {
    ruleError.value = '提现费率需为 0–9999 基点'
    return
  }
  if (!form.effectiveFrom) {
    ruleError.value = '请选择生效时间'
    return
  }
  savingRule.value = true
  try {
    const data = await createWalletRule({
      minRechargeAmount: form.minRechargeAmount.trim(),
      bonusAmount: form.bonusAmount.trim(),
      withdrawFeeBps: Number(form.withdrawFeeBps),
      effectiveFrom: new Date(form.effectiveFrom).toISOString(),
    })
    ruleOk.value = `已创建规则 v${data.version}，自 ${fmtTime(data.effectiveFrom)} 生效`
    await loadRules()
  } catch (error) {
    ruleError.value = describeError(error)
  } finally {
    savingRule.value = false
  }
}

async function submitCredit() {
  creditError.value = ''
  creditOk.value = ''
  const form = creditForm.value
  if (!/^[1-9]\d*$/.test(String(form.walletId).trim())) {
    creditError.value = '请填写钱包 ID（正整数）'
    return
  }
  if (form.vip && !isMoneyFormat(form.creditLimit)) {
    creditError.value = '授信额度需为 0.00～99999999.99'
    return
  }
  if (!isInt(form.graceDays, 1, 365)) {
    creditError.value = '宽限期需为 1–365 天'
    return
  }
  if (!isInt(form.dailyInterestBps, 0, 1000)) {
    creditError.value = '日利率需为 0–1000 基点'
    return
  }
  savingCredit.value = true
  try {
    const data = await updateCreditPolicy(Number(String(form.walletId).trim()), {
      vip: form.vip,
      creditLimit: form.vip ? form.creditLimit.trim() : '0.00',
      graceDays: Number(form.graceDays),
      dailyInterestBps: Number(form.dailyInterestBps),
      expectedVersion: Number(form.expectedVersion) || 0,
    })
    creditOk.value = `已更新授信配置（v${data.version}）：额度 ¥${fmt(data.creditLimit)}，宽限 ${data.graceDays} 天，日利率 ${data.dailyInterestBps} 基点`
  } catch (error) {
    creditError.value = describeError(error)
  } finally {
    savingCredit.value = false
  }
}

async function submitStatus() {
  statusError.value = ''
  statusOk.value = ''
  const form = statusForm.value
  if (!/^[1-9]\d*$/.test(String(form.walletId).trim())) {
    statusError.value = '请填写钱包 ID（正整数）'
    return
  }
  if (!form.reason.trim()) {
    statusError.value = '请填写变更原因（写入审计日志）'
    return
  }
  savingStatus.value = true
  try {
    const data = await updateWalletStatus(Number(String(form.walletId).trim()), {
      status: form.status,
      reason: form.reason.trim(),
      expectedVersion: Number(form.expectedVersion) || 0,
    })
    statusOk.value = `钱包 ${data.walletId} 现为 ${STATUS_TEXT[data.status] || data.status}（v${data.version}），可用 ¥${fmt(data.availableAmount)}`
  } catch (error) {
    statusError.value = describeError(error)
  } finally {
    savingStatus.value = false
  }
}

onMounted(loadRules)
</script>

<template>
  <AdminShell title="钱包规则与额度" subtitle="规则按版本生效；额度与状态变更写入审计日志">
    <section class="admin-card">
      <div class="card-head">
        <h3>钱包规则版本</h3>
        <button class="ghost" :disabled="loading" @click="loadRules">刷新</button>
      </div>
      <p v-if="loading" class="muted">加载中…</p>
      <p v-else-if="rulesError" class="error-box" data-testid="wallet-rules-error">{{ rulesError }}</p>
      <p v-else-if="!rules.length" class="muted" data-testid="wallet-rules-empty">暂无规则版本</p>
      <table v-else class="data-table" data-testid="wallet-rules-table">
        <thead><tr><th>版本</th><th>充值门槛</th><th>返利</th><th>提现费率</th><th>生效时间</th><th>创建时间</th></tr></thead>
        <tbody>
          <tr v-for="rule in rules" :key="rule.version">
            <td data-label="版本">v{{ rule.version }}</td>
            <td data-label="充值门槛">¥{{ fmt(rule.minRechargeAmount) }}</td>
            <td data-label="返利">¥{{ fmt(rule.bonusAmount) }}</td>
            <td data-label="提现费率">{{ rule.withdrawFeeBps }} 基点</td>
            <td data-label="生效时间">{{ fmtTime(rule.effectiveFrom) }}</td>
            <td data-label="创建时间">{{ fmtTime(rule.createdAt) }}</td>
          </tr>
        </tbody>
      </table>
    </section>

    <section class="admin-card">
      <h3>新建规则版本</h3>
      <div class="grid-2">
        <label class="field"><span>充值门槛（元）</span><input v-model="ruleForm.minRechargeAmount" data-testid="rule-min" inputmode="decimal" /></label>
        <label class="field"><span>固定返利（元）</span><input v-model="ruleForm.bonusAmount" data-testid="rule-bonus" inputmode="decimal" /></label>
        <label class="field"><span>提现费率（基点）</span><input v-model="ruleForm.withdrawFeeBps" data-testid="rule-fee" inputmode="numeric" /></label>
        <label class="field"><span>生效时间</span><input v-model="ruleForm.effectiveFrom" data-testid="rule-effective" type="datetime-local" /></label>
      </div>
      <p v-if="ruleError" class="form-error" data-testid="rule-error">{{ ruleError }}</p>
      <p v-if="ruleOk" class="ok" data-testid="rule-ok">{{ ruleOk }}</p>
      <div class="row-actions">
        <button class="primary" :disabled="savingRule" data-testid="rule-submit" @click="submitRule">{{ savingRule ? '提交中…' : '创建版本' }}</button>
      </div>
    </section>

    <div class="grid-2">
      <section class="admin-card">
        <h3>授信与利率</h3>
        <label class="field"><span>钱包 ID</span><input v-model="creditForm.walletId" data-testid="credit-wallet-id" inputmode="numeric" /></label>
        <label class="checkbox"><input v-model="creditForm.vip" data-testid="credit-vip" type="checkbox" />VIP 开通透支</label>
        <label class="field"><span>授信额度（元）</span><input v-model="creditForm.creditLimit" data-testid="credit-limit" inputmode="decimal" :disabled="!creditForm.vip" /></label>
        <div class="grid-2">
          <label class="field"><span>宽限期（天）</span><input v-model="creditForm.graceDays" inputmode="numeric" /></label>
          <label class="field"><span>日利率（基点）</span><input v-model="creditForm.dailyInterestBps" inputmode="numeric" /></label>
        </div>
        <label class="field"><span>当前版本号 expectedVersion</span><input v-model="creditForm.expectedVersion" inputmode="numeric" /></label>
        <p v-if="creditError" class="form-error" data-testid="credit-error">{{ creditError }}</p>
        <p v-if="creditOk" class="ok" data-testid="credit-ok">{{ creditOk }}</p>
        <div class="row-actions">
          <button class="primary" :disabled="savingCredit" data-testid="credit-submit" @click="submitCredit">{{ savingCredit ? '提交中…' : '更新授信' }}</button>
        </div>
      </section>

      <section class="admin-card">
        <h3>账户状态</h3>
        <label class="field"><span>钱包 ID</span><input v-model="statusForm.walletId" data-testid="status-wallet-id" inputmode="numeric" /></label>
        <label class="field">
          <span>状态</span>
          <select v-model="statusForm.status" data-testid="status-value">
            <option value="ACTIVE">正常</option>
            <option value="RESTRICTED">受限</option>
          </select>
        </label>
        <label class="field"><span>变更原因（审计）</span><input v-model="statusForm.reason" data-testid="status-reason" maxlength="255" /></label>
        <label class="field"><span>当前版本号 expectedVersion</span><input v-model="statusForm.expectedVersion" inputmode="numeric" /></label>
        <p v-if="statusError" class="form-error" data-testid="status-error">{{ statusError }}</p>
        <p v-if="statusOk" class="ok" data-testid="status-ok">{{ statusOk }}</p>
        <div class="row-actions">
          <button class="primary" :disabled="savingStatus" data-testid="status-submit" @click="submitStatus">{{ savingStatus ? '提交中…' : '更新状态' }}</button>
        </div>
      </section>
    </div>
  </AdminShell>
</template>

<style scoped src="@/styles/admin.css"></style>
