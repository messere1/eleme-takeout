<script setup>
// 管理端 · API 监控告警（契约 docs/api-v2.0.md §6；SRS FR-M01–M03、§7.4）。
// 统计键 = HTTP 方法 + 路由模板；TPS 按 UTC 固定窗口聚合。规则作用在方法+路由+指标上，
// 触发条件是单秒 TPS 严格大于阈值，冷却期内不重复通知。
import { computed, onMounted, ref, watch } from 'vue'
import AdminShell from '@/components/AdminShell.vue'
import { describeError } from '@/api/v2/client'
import {
  createAlertRule,
  listAlertEvents,
  listAlertRules,
  listMetrics,
  updateAlertRule,
} from '@/api/v2/monitor'

const METHODS = ['GET', 'POST', 'PATCH', 'PUT', 'DELETE']
const BUCKETS = [
  { value: 1, label: '1 秒' },
  { value: 10, label: '10 秒' },
  { value: 60, label: '60 秒' },
  { value: 300, label: '300 秒' },
]
// 路由模板只存路径（方法与路径分开，与契约的 route 字段一致）
const ROUTE_SAMPLES = [
  '/api/v2/orders/{orderId}/payments',
  '/api/v2/orders/{orderId}/refunds',
  '/api/v2/wallets/me',
  '/api/v2/points/mall/redemptions',
]

const metrics = ref([])
const metricsLoading = ref(false)
const metricsError = ref('')
const metricFilter = ref({ method: '', route: '', bucketSeconds: 60, windowMinutes: 15 })

const rules = ref([])
const rulesLoading = ref(false)
const rulesError = ref('')
const saving = ref(false)
const formError = ref('')
const formOk = ref('')
const form = ref({ method: 'POST', route: ROUTE_SAMPLES[0], threshold: '100', cooldownSeconds: '300', channels: ['LOG'], enabled: true })
const toggling = ref('')

const events = ref([])
const eventsLoading = ref(false)
const eventsError = ref('')
const eventRuleId = ref('')

const totalRequests = computed(() => metrics.value.reduce((sum, row) => sum + (row.requestCount || 0), 0))

function fmtTime(value) {
  return value ? String(value).replace('T', ' ').replace('Z', ' UTC').slice(0, 19) : '—'
}

function fmtNum(value, digits = 2) {
  return (Number(value) || 0).toFixed(digits)
}

function isoRange(minutes) {
  const to = new Date()
  const from = new Date(to.getTime() - minutes * 60 * 1000)
  return { from: from.toISOString(), to: to.toISOString() }
}

async function loadMetrics() {
  metricsLoading.value = true
  metricsError.value = ''
  try {
    const { from, to } = isoRange(Number(metricFilter.value.windowMinutes) || 15)
    const data = await listMetrics({
      from,
      to,
      method: metricFilter.value.method || undefined,
      route: metricFilter.value.route.trim() || undefined,
      bucketSeconds: metricFilter.value.bucketSeconds,
      page: 1,
      size: 50,
    })
    metrics.value = data?.items || []
  } catch (error) {
    metrics.value = []
    metricsError.value = describeError(error)
  } finally {
    metricsLoading.value = false
  }
}

async function loadRules() {
  rulesLoading.value = true
  rulesError.value = ''
  try {
    const data = await listAlertRules({ page: 1, size: 50 })
    rules.value = data?.items || []
  } catch (error) {
    rules.value = []
    rulesError.value = describeError(error)
  } finally {
    rulesLoading.value = false
  }
}

async function loadEvents() {
  eventsLoading.value = true
  eventsError.value = ''
  try {
    const data = await listAlertEvents({
      ruleId: eventRuleId.value.trim() || undefined,
      page: 1,
      size: 20,
    })
    events.value = data?.items || []
  } catch (error) {
    events.value = []
    eventsError.value = describeError(error)
  } finally {
    eventsLoading.value = false
  }
}

function toggleChannel(channel) {
  const set = new Set(form.value.channels)
  if (set.has(channel)) set.delete(channel)
  else set.add(channel)
  form.value.channels = [...set]
}

function isInt(raw, min, max) {
  const text = String(raw ?? '').trim()
  if (!/^\d+$/.test(text)) return false
  const value = Number(text)
  return value >= min && value <= max
}

async function submitRule() {
  formError.value = ''
  formOk.value = ''
  if (!form.value.route.trim() || !/\{\w+\}/.test(form.value.route)) {
    formError.value = '路由模板需是已注册接口，路径参数写作 {name}'
    return
  }
  if (!isInt(form.value.threshold, 1, 1000000)) {
    formError.value = '阈值需为正整数（首期 metric=TPS）'
    return
  }
  if (!isInt(form.value.cooldownSeconds, 1, 86400)) {
    formError.value = '冷却时间需为 1–86400 秒'
    return
  }
  if (!form.value.channels.length) {
    formError.value = '至少选择一个通知通道'
    return
  }
  saving.value = true
  try {
    const data = await createAlertRule({
      method: form.value.method,
      route: form.value.route.trim(),
      metric: 'TPS',
      threshold: Number(form.value.threshold),
      cooldownSeconds: Number(form.value.cooldownSeconds),
      channels: form.value.channels,
      enabled: form.value.enabled,
    })
    formOk.value = `已创建规则 ${data.ruleId}（${data.method} ${data.route}）`
    await loadRules()
  } catch (error) {
    formError.value = describeError(error)
  } finally {
    saving.value = false
  }
}

async function toggleRule(rule) {
  toggling.value = rule.ruleId
  rulesError.value = ''
  try {
    await updateAlertRule(rule.ruleId, {
      method: rule.method,
      route: rule.route,
      metric: rule.metric,
      threshold: rule.threshold,
      cooldownSeconds: rule.cooldownSeconds,
      channels: rule.channels,
      enabled: !rule.enabled,
      expectedVersion: rule.version,
    })
    await loadRules()
  } catch (error) {
    rulesError.value = describeError(error)
  } finally {
    toggling.value = ''
  }
}

watch(eventRuleId, () => loadEvents())

onMounted(() => {
  loadMetrics()
  loadRules()
  loadEvents()
})
</script>

<template>
  <AdminShell title="监控告警" subtitle="按方法+路由模板统计 TPS 与错误率；单秒 TPS 严格超阈值触发，冷却期内不重复">
    <section class="admin-card">
      <div class="card-head">
        <h2>接口指标</h2>
        <span class="muted">窗口内共 {{ totalRequests }} 次请求 · 独立看板 127.0.0.1:8888/apistat</span>
      </div>
      <div class="filters">
        <select v-model="metricFilter.method" data-testid="metric-method" @change="loadMetrics">
          <option value="">全部方法</option>
          <option v-for="m in METHODS" :key="m" :value="m">{{ m }}</option>
        </select>
        <input v-model="metricFilter.route" data-testid="metric-route" placeholder="路由模板，如 /api/v2/orders/{orderId}/payments" />
        <select v-model.number="metricFilter.bucketSeconds" data-testid="metric-bucket" @change="loadMetrics">
          <option v-for="b in BUCKETS" :key="b.value" :value="b.value">{{ b.label }}桶</option>
        </select>
        <select v-model.number="metricFilter.windowMinutes" data-testid="metric-window" @change="loadMetrics">
          <option :value="5">最近 5 分钟</option>
          <option :value="15">最近 15 分钟</option>
          <option :value="60">最近 1 小时</option>
          <option :value="1440">最近 24 小时</option>
        </select>
        <button class="ghost" :disabled="metricsLoading" data-testid="metric-refresh" @click="loadMetrics">刷新</button>
      </div>
      <p v-if="metricsLoading" class="muted">加载中…</p>
      <p v-else-if="metricsError" class="error-box" data-testid="metrics-error">{{ metricsError }}</p>
      <p v-else-if="!metrics.length" class="muted" data-testid="metrics-empty">该窗口没有采样数据（空桶按 0 补零）</p>
      <table v-else class="data-table" data-testid="metrics-table">
        <thead>
          <tr><th>时间桶</th><th>方法</th><th>路由</th><th>请求</th><th>4xx</th><th>5xx</th><th>平均 TPS</th><th>峰值 TPS</th></tr>
        </thead>
        <tbody>
          <tr v-for="row in metrics" :key="`${row.method}-${row.route}-${row.bucketStart}`">
            <td data-label="时间桶">{{ fmtTime(row.bucketStart) }}</td>
            <td data-label="方法"><span class="pill">{{ row.method }}</span></td>
            <td data-label="路由" class="mono">{{ row.route }}</td>
            <td data-label="请求">{{ row.requestCount }}</td>
            <td data-label="4xx">{{ row.clientErrorCount }}</td>
            <td data-label="5xx">{{ row.serverErrorCount }}</td>
            <td data-label="平均 TPS">{{ fmtNum(row.avgTps) }}</td>
            <td data-label="峰值 TPS">{{ fmtNum(row.peakTps) }}</td>
          </tr>
        </tbody>
      </table>
    </section>

    <section class="admin-card">
      <h2>告警规则</h2>
      <p v-if="rulesLoading" class="muted">加载中…</p>
      <p v-else-if="rulesError" class="error-box" data-testid="alert-rules-error">{{ rulesError }}</p>
      <p v-else-if="!rules.length" class="muted" data-testid="alert-rules-empty">暂无告警规则</p>
      <table v-else class="data-table" data-testid="alert-rules-table">
        <thead>
          <tr><th>规则</th><th>方法/路由</th><th>指标</th><th>阈值</th><th>冷却</th><th>通道</th><th>状态</th><th>操作</th></tr>
        </thead>
        <tbody>
          <tr v-for="rule in rules" :key="rule.ruleId">
            <td data-label="规则">{{ rule.ruleId }} <small class="muted">v{{ rule.version }}</small></td>
            <td data-label="方法/路由"><span class="pill">{{ rule.method }}</span> <span class="mono">{{ rule.route }}</span></td>
            <td data-label="指标">{{ rule.metric }}</td>
            <td data-label="阈值">{{ rule.threshold }} TPS</td>
            <td data-label="冷却">{{ rule.cooldownSeconds }}s</td>
            <td data-label="通道">{{ (rule.channels || []).join(' / ') }}</td>
            <td data-label="状态"><span class="pill" :class="{ off: !rule.enabled }">{{ rule.enabled ? '启用' : '停用' }}</span></td>
            <td data-label="操作" class="row-actions">
              <button class="ghost" :disabled="toggling === rule.ruleId" @click="toggleRule(rule)">{{ rule.enabled ? '停用' : '启用' }}</button>
            </td>
          </tr>
        </tbody>
      </table>

      <form class="rule-form" @submit.prevent="submitRule">
        <h3>新建规则</h3>
        <div class="grid-3">
          <label class="field">
            <span>方法</span>
            <select v-model="form.method" data-testid="alert-rule-method">
              <option v-for="m in METHODS" :key="m" :value="m">{{ m }}</option>
            </select>
          </label>
          <label class="field wide">
            <span>路由模板</span>
            <input v-model="form.route" data-testid="alert-rule-route" :placeholder="ROUTE_SAMPLES[0]" />
          </label>
        </div>
        <div class="grid-3">
          <label class="field"><span>阈值（TPS，整数）</span><input v-model="form.threshold" data-testid="alert-rule-threshold" inputmode="numeric" /></label>
          <label class="field"><span>冷却（秒）</span><input v-model="form.cooldownSeconds" data-testid="alert-rule-cooldown" inputmode="numeric" /></label>
          <div class="field">
            <span>通道</span>
            <label class="checkbox"><input type="checkbox" :checked="form.channels.includes('LOG')" data-testid="alert-rule-log" @change="toggleChannel('LOG')" />日志 LOG</label>
            <label class="checkbox"><input type="checkbox" :checked="form.channels.includes('EMAIL')" data-testid="alert-rule-email" @change="toggleChannel('EMAIL')" />邮件 EMAIL</label>
          </div>
        </div>
        <p v-if="formError" class="form-error" data-testid="alert-rule-error">{{ formError }}</p>
        <p v-if="formOk" class="ok" data-testid="alert-rule-ok">{{ formOk }}</p>
        <div class="form-foot">
          <button class="primary" type="submit" :disabled="saving" data-testid="alert-rule-submit">{{ saving ? '提交中…' : '创建规则' }}</button>
        </div>
      </form>
    </section>

    <section class="admin-card">
      <div class="card-head">
        <h2>告警事件</h2>
        <div class="filters">
          <input v-model="eventRuleId" data-testid="event-rule-id" placeholder="按规则 ID 过滤" />
          <button class="ghost" :disabled="eventsLoading" data-testid="alert-events-refresh" @click="loadEvents">刷新</button>
        </div>
      </div>
      <p v-if="eventsLoading" class="muted">加载中…</p>
      <p v-else-if="eventsError" class="error-box" data-testid="alert-events-error">{{ eventsError }}</p>
      <p v-else-if="!events.length" class="muted" data-testid="alert-events-empty">暂无告警事件</p>
      <table v-else class="data-table" data-testid="alert-events-table">
        <thead>
          <tr><th>触发时间</th><th>规则</th><th>方法/路由</th><th>观测 / 阈值</th><th>投递</th></tr>
        </thead>
        <tbody>
          <tr v-for="event in events" :key="event.eventId">
            <td data-label="触发时间">{{ fmtTime(event.triggeredAt) }}</td>
            <td data-label="规则">{{ event.ruleId }}</td>
            <td data-label="方法/路由"><span class="pill">{{ event.method }}</span> <span class="mono">{{ event.route }}</span></td>
            <td data-label="观测 / 阈值">{{ fmtNum(event.observedValue) }} / {{ event.threshold }} TPS</td>
            <td data-label="投递">
              <span v-for="d in event.deliveries" :key="d.channel" class="delivery" :class="d.status.toLowerCase()">
                {{ d.channel }}·{{ d.status }}<template v-if="d.attempts">×{{ d.attempts }}</template>
              </span>
            </td>
          </tr>
        </tbody>
      </table>
    </section>
  </AdminShell>
</template>

<style scoped src="@/styles/admin.css"></style>

<style scoped>
h2 {
  margin: 0;
  font-size: 1.05rem;
}
h3 {
  margin: 1.25rem 0 0.6rem;
  font-size: 0.95rem;
}
.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  flex-wrap: wrap;
  margin-bottom: 0.75rem;
}
.filters {
  display: flex;
  gap: 0.5rem;
  flex-wrap: wrap;
  align-items: center;
}
.filters input,
.filters select {
  padding: 0.4rem 0.5rem;
  border: 1px solid #e5e5e5;
  border-radius: 6px;
  font-size: 0.85rem;
}
.filters input {
  min-width: 16rem;
}
.rule-form {
  border-top: 1px solid #f2f2f2;
  margin-top: 1rem;
  padding-top: 0.25rem;
}
.form-foot {
  display: flex;
  justify-content: flex-end;
}
.mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.8rem;
}
.checkbox {
  display: flex;
  align-items: center;
  gap: 0.35rem;
  font-size: 0.85rem;
  margin-top: 0.3rem;
}
.delivery {
  display: inline-block;
  margin: 0 0.25rem 0.25rem 0;
  padding: 0.05rem 0.4rem;
  border-radius: 999px;
  font-size: 0.72rem;
  background: #f5f5f5;
  color: #666;
}
.delivery.sent {
  background: #e8f8ee;
  color: #1c8a45;
}
.delivery.failed {
  background: #fdecec;
  color: #c93a3a;
}
.delivery.pending {
  background: #fff6e6;
  color: #b8801d;
}
</style>
