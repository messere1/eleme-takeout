<script setup>
// 管理员维护积分发放与抵扣规则。商城商品由商家管理。
// EARN 规则配置 {fixedPoints,pointsPerYuan,validDays}；
// REDEEM 规则配置 {pointsPerYuan,maxDiscountBps}。修改开关需要 expectedVersion。
import { computed, onMounted, ref } from 'vue'
import AdminShell from '@/components/AdminShell.vue'
import MallSettlement from '@/components/points/MallSettlement.vue'
import { describeError } from '@/api/v2/client'
import {
  createPointRule,
  listPointRules,
  updatePointRule,
} from '@/api/v2/points'
import { formatDateTime } from '@/utils/format'

const CHANNELS = {
  EARN: [
    { value: 'ORDER_COMPLETED', label: '订单完成' },
    { value: 'REVIEW_PUBLISHED', label: '发表评价' },
    { value: 'CAMPAIGN_COMPLETED', label: '活动完成' },
  ],
  REDEEM: [{ value: 'ORDER_CHECKOUT', label: '下单抵扣' }],
}

const rules = ref([])
const rulesLoading = ref(false)
const rulesError = ref('')
const ruleForm = ref({
  kind: 'EARN',
  channel: 'ORDER_COMPLETED',
  priority: '0',
  effectiveFrom: '',
  fixedPoints: '0',
  pointsPerYuan: '100',
  validDays: '365',
  maxDiscountBps: '2000',
  enabled: true,
})
const savingRule = ref(false)
const ruleError = ref('')
const ruleOk = ref('')
const toggling = ref('')

const fmtTime = (value) => formatDateTime(value, '—')

function cfgSummary(rule) {
  const cfg = rule.config || {}
  if (rule.kind === 'EARN') {
    return [`固定 ${cfg.fixedPoints ?? 0}`, `每元 ${cfg.pointsPerYuan ?? 0}`, `有效 ${cfg.validDays ?? 0} 天`].join(' · ')
  }
  return [`${cfg.pointsPerYuan ?? 0} 积分/元`, `抵扣上限 ${((cfg.maxDiscountBps ?? 0) / 100).toFixed(0)}%`].join(' · ')
}

function isInt(raw, min, max) {
  const text = String(raw ?? '').trim()
  if (!/^\d+$/.test(text)) return false
  const value = Number(text)
  return value >= min && value <= max
}

async function loadRules() {
  rulesLoading.value = true
  rulesError.value = ''
  try {
    const data = await listPointRules()
    rules.value = data?.items || []
  } catch (error) {
    rules.value = []
    rulesError.value = describeError(error)
  } finally {
    rulesLoading.value = false
  }
}

function onKindChange() {
  ruleForm.value.channel = CHANNELS[ruleForm.value.kind][0].value
}

async function submitRule() {
  ruleError.value = ''
  ruleOk.value = ''
  const form = ruleForm.value
  if (!form.effectiveFrom) {
    ruleError.value = '请选择生效时间'
    return
  }
  if (!isInt(form.priority, 0, 9999)) {
    ruleError.value = '优先级需为 0–9999 的整数'
    return
  }
  let config
  if (form.kind === 'EARN') {
    if (!isInt(form.fixedPoints, 0, 999999) || !isInt(form.pointsPerYuan, 0, 999999)) {
      ruleError.value = '固定积分与每元积分需为非负整数'
      return
    }
    if (Number(form.fixedPoints) + Number(form.pointsPerYuan) <= 0) {
      ruleError.value = '固定积分与每元积分至少一项大于 0'
      return
    }
    if (!isInt(form.validDays, 1, 3650)) {
      ruleError.value = '有效期需为 1–3650 天'
      return
    }
    config = {
      fixedPoints: Number(form.fixedPoints),
      pointsPerYuan: Number(form.pointsPerYuan),
      validDays: Number(form.validDays),
    }
  } else {
    if (!isInt(form.pointsPerYuan, 1, 999999)) {
      ruleError.value = '每元积分需为正整数'
      return
    }
    if (!isInt(form.maxDiscountBps, 0, 9999)) {
      ruleError.value = '抵扣上限需为 0–9999 基点'
      return
    }
    config = { pointsPerYuan: Number(form.pointsPerYuan), maxDiscountBps: Number(form.maxDiscountBps) }
  }
  savingRule.value = true
  try {
    const data = await createPointRule({
      kind: form.kind,
      channel: form.channel,
      enabled: form.enabled,
      effectiveFrom: new Date(form.effectiveFrom).toISOString(),
      effectiveTo: null,
      priority: Number(form.priority),
      config,
    })
    ruleOk.value = `已创建规则 ${data.ruleId} v${data.version}`
    await loadRules()
  } catch (error) {
    ruleError.value = describeError(error)
  } finally {
    savingRule.value = false
  }
}

async function toggleRule(rule, enabled) {
  toggling.value = rule.ruleId
  ruleError.value = ''
  try {
    await updatePointRule(rule.ruleId, { enabled, expectedVersion: rule.version })
    await loadRules()
  } catch (error) {
    ruleError.value = describeError(error)
  } finally {
    toggling.value = ''
  }
}


const filterKind = ref('')
const filteredRules = computed(() =>
  filterKind.value ? rules.value.filter((r) => r.kind === filterKind.value) : rules.value,
)
const activeEarnCount = computed(() => rules.value.filter((r) => r.enabled && r.kind === 'EARN').length)
const activeRedeemCount = computed(() => rules.value.filter((r) => r.enabled && r.kind === 'REDEEM').length)

onMounted(() => {
  loadRules()
})
</script>

<template>
  <AdminShell title="积分规则" subtitle="配置积分发放和抵扣规则，兑换商品由各商家维护">
    <MallSettlement admin />

    <div class="ap-kpis">
      <div class="ap-kpi">
        <span>规则版本总数</span>
        <strong class="num">{{ rules.length }}</strong>
      </div>
      <div class="ap-kpi accent">
        <span>启用中 · 发放</span>
        <strong class="num">{{ activeEarnCount }}</strong>
      </div>
      <div class="ap-kpi">
        <span>启用中 · 抵扣</span>
        <strong class="num">{{ activeRedeemCount }}</strong>
      </div>
    </div>

    <section class="admin-card">
      <div class="card-head">
        <h2>积分规则</h2>
        <div class="ap-filters">
          <button
            v-for="item in [{ k: '', l: '全部' }, { k: 'EARN', l: '发放 (EARN)' }, { k: 'REDEEM', l: '抵扣 (REDEEM)' }]"
            :key="item.k"
            type="button"
            class="ap-chip"
            :class="{ active: filterKind === item.k }"
            @click="filterKind = item.k"
          >{{ item.l }}</button>
        </div>
      </div>
      <p v-if="rulesLoading" class="muted">加载中…</p>
      <p v-else-if="rulesError" class="error-box" data-testid="point-rules-error">{{ rulesError }}</p>
      <p v-else-if="!filteredRules.length" class="muted" data-testid="point-rules-empty">暂无规则版本</p>
      <table v-else class="data-table" data-testid="point-rules-table">
        <thead>
          <tr><th>规则</th><th>类型/渠道</th><th>优先级</th><th>配置</th><th>生效</th><th>状态</th><th>操作</th></tr>
        </thead>
        <tbody>
          <tr v-for="rule in filteredRules" :key="`${rule.ruleId}-${rule.version}`">
            <td data-label="规则">{{ rule.ruleId }} <small class="muted">v{{ rule.version }}</small></td>
            <td data-label="类型/渠道">
              <span class="pill">{{ rule.kind }}</span>
              {{ CHANNELS[rule.kind]?.find((c) => c.value === rule.channel)?.label || rule.channel }}
            </td>
            <td data-label="优先级">{{ rule.priority }}</td>
            <td data-label="配置">{{ cfgSummary(rule) }}</td>
            <td data-label="生效">{{ fmtTime(rule.effectiveFrom) }}</td>
            <td data-label="状态">
              <span class="pill" :class="{ off: !rule.enabled }">{{ rule.enabled ? '启用' : '停用' }}</span>
            </td>
            <td data-label="操作" class="row-actions">
              <button class="ghost" :disabled="toggling === rule.ruleId" @click="toggleRule(rule, !rule.enabled)">
                {{ rule.enabled ? '停用' : '启用' }}
              </button>
            </td>
          </tr>
        </tbody>
      </table>

      <form class="rule-form" @submit.prevent="submitRule">
        <h3>新建规则版本</h3>
        <div class="grid-2">
          <label class="field">
            <span>类型</span>
            <select v-model="ruleForm.kind" data-testid="point-rule-kind" @change="onKindChange">
              <option value="EARN">发放（EARN）</option>
              <option value="REDEEM">抵扣（REDEEM）</option>
            </select>
          </label>
          <label class="field">
            <span>渠道</span>
            <select v-model="ruleForm.channel" data-testid="point-rule-channel">
              <option v-for="c in CHANNELS[ruleForm.kind]" :key="c.value" :value="c.value">{{ c.label }}</option>
            </select>
          </label>
        </div>
        <div class="grid-3">
          <template v-if="ruleForm.kind === 'EARN'">
            <label class="field"><span>固定积分</span><input v-model="ruleForm.fixedPoints" data-testid="point-rule-fixed" inputmode="numeric" /></label>
            <label class="field"><span>每元积分</span><input v-model="ruleForm.pointsPerYuan" data-testid="point-rule-rate" inputmode="numeric" /></label>
            <label class="field"><span>有效期（天）</span><input v-model="ruleForm.validDays" data-testid="point-rule-valid-days" inputmode="numeric" /></label>
          </template>
          <template v-else>
            <label class="field"><span>每元积分</span><input v-model="ruleForm.pointsPerYuan" data-testid="point-rule-rate" inputmode="numeric" /></label>
            <label class="field">
              <span>抵扣上限（基点 = {{ ((Number(ruleForm.maxDiscountBps) || 0) / 100).toFixed(2) }}%）</span>
              <input v-model="ruleForm.maxDiscountBps" data-testid="point-rule-max-bps" inputmode="numeric" />
            </label>
          </template>
        </div>
        <div class="grid-2">
          <label class="field"><span>优先级</span><input v-model="ruleForm.priority" data-testid="point-rule-priority" inputmode="numeric" /></label>
          <label class="field"><span>生效时间</span><input v-model="ruleForm.effectiveFrom" data-testid="point-rule-effective" type="datetime-local" /></label>
        </div>
        <p v-if="ruleError" class="form-error" data-testid="point-rule-error">{{ ruleError }}</p>
        <p v-if="ruleOk" class="ok" data-testid="point-rule-ok">{{ ruleOk }}</p>
        <div class="form-foot">
          <button class="primary" type="submit" :disabled="savingRule" data-testid="point-rule-submit">
            {{ savingRule ? '提交中…' : '创建规则' }}
          </button>
        </div>
      </form>
    </section>

  </AdminShell>
</template>

<style scoped src="@/styles/admin.css"></style>

<style scoped>
h2 {
  margin: 0 0 0.75rem;
  font-size: 1.05rem;
}
h3 {
  margin: 1.25rem 0 0.6rem;
  font-size: 0.95rem;
}
.rule-form {
  border-top: 1px solid #f2f2f2;
  margin-top: 1rem;
  padding-top: 0.25rem;
}
.ap-kpis {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 0.7rem;
}
.ap-kpi {
  background: #ffffff;
  border: 1px solid var(--border-soft);
  border-radius: 14px;
  padding: 0.85rem 1.05rem;
  box-shadow: var(--shadow-card);
}
.ap-kpi.accent {
  background: #fff7f2;
  border-color: #ffe0cc;
}
.ap-kpi span {
  display: block;
  font-size: 0.76rem;
  color: var(--text-muted);
}
.ap-kpi strong {
  display: block;
  margin-top: 0.22rem;
  font-size: 1.4rem;
}
.ap-kpi.accent strong {
  color: var(--brand-primary);
}
.ap-filters {
  display: flex;
  gap: 0.4rem;
  flex-wrap: wrap;
}
.ap-chip {
  border: 1px solid var(--border-line);
  background: #ffffff;
  color: var(--text-secondary);
  border-radius: 999px;
  padding: 0.26rem 0.8rem;
  font-size: 0.8rem;
  font-weight: 600;
  cursor: pointer;
}
.ap-chip.active {
  background: var(--brand-gradient);
  border-color: transparent;
  color: #ffffff;
}
.form-foot {
  display: flex;
  justify-content: flex-end;
}
</style>
