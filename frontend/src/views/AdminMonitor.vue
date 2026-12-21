<script setup>
import MallSettlement from '@/components/points/MallSettlement.vue'
// 管理端 · API 监控告警（契约 docs/api-v2.0.md §6；SRS FR-M01–M03、§7.4）。
// 统计键 = HTTP 方法 + 路由模板；TPS 按 UTC 固定窗口聚合。规则作用在方法+路由+指标上，
// 触发条件是单秒 TPS 严格大于阈值，冷却期内不重复通知。
import { computed, onMounted, ref, onUnmounted } from 'vue'
import AdminShell from '@/components/AdminShell.vue'
import { describeError, newIdempotencyKey } from '@/api/v2/client'
import {
  alertOptions, liveMetrics, createAlertRule,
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
const options = ref({ routes: [], channels: [] })
const routesFor = method => options.value.routes.filter(r => !method || r.method === method)
const editing = ref(null)
const ruleForm = ref(null)
const optionsError = ref('')
const live = ref(null)
const liveError = ref('')
const autoRefresh = ref(true)
const peak = computed(() => Math.max(0, ...(live.value?.tps || [])))
const trend = computed(() => live.value?.tps.map((v, i) => i * 10 + ',' + (92 - 84 * v / (peak.value || 1))).join(' '))
const metricPage = ref(1), metricPages = ref(0)
const rulePage = ref(1), rulePages = ref(0)
const eventPage = ref(1), eventPages = ref(0)
const eventMinutes = ref(15)
let metricWindow, eventWindow, timer, lastPayload, lastKey
let metricSeq = 0, eventSeq = 0, ruleSeq = 0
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
const newRule = () => ({ method: 'GET', route: '/api/v1/shops', threshold: '100', cooldownSeconds: '300', channels: ['LOG'], enabled: true })
const form = ref(newRule())
const toggling = ref('')

const events = ref([])
const eventsLoading = ref(false)
const eventsError = ref('')
const eventRuleId = ref('')

async function refreshLive() {
  try {
    live.value = await liveMetrics()
    liveError.value = ''
  } catch (error) {
    liveError.value = describeError(error)
  }
}

async function loadOptions() {
  try {
    options.value = await alertOptions()
    optionsError.value = ''
  } catch (error) {
    optionsError.value = describeError(error)
  }
}

function editRule(rule) {
  editing.value = rule || null
  form.value = rule ? { ...rule, channels: [...rule.channels] } : newRule()
  formError.value = formOk.value = ''
  ruleForm.value?.scrollIntoView?.({ block: 'center' })
}

function fmtTime(value) {
  return value ? new Date(value).toLocaleString('zh-CN', { hour12: false }) : '—'
}

function fmtNum(value, digits = 2) {
  return (Number(value) || 0).toFixed(digits)
}

function isoRange(minutes) {
  const to = new Date()
  const from = new Date(to.getTime() - minutes * 60 * 1000)
  return { from: from.toISOString(), to: to.toISOString() }
}

async function loadMetrics(page = 1) {
  const seq = ++metricSeq
  metricsLoading.value = true
  metricsError.value = ''
  if (page === 1) metricWindow = isoRange(metricFilter.value.windowMinutes)
  try {
    const data = await listMetrics({
      ...metricWindow, method: metricFilter.value.method || undefined,
      route: metricFilter.value.route.trim() || undefined,
      bucketSeconds: metricFilter.value.bucketSeconds, page, size: 50,
    })
    if (seq !== metricSeq) return
    metrics.value = data.items
    metricPages.value = data.totalPages
    metricPage.value = page
  } catch (error) {
    if (seq === metricSeq) metricsError.value = describeError(error)
  } finally {
    if (seq === metricSeq) metricsLoading.value = false
  }
}

async function loadRules(page = 1) {
  const seq = ++ruleSeq
  rulesLoading.value = true
  rulesError.value = ''
  try {
    const data = await listAlertRules({ page, size: 20 })
    if (seq !== ruleSeq) return
    rules.value = data.items
    rulePage.value = page
    rulePages.value = data.totalPages
  } catch (error) {
    if (seq === ruleSeq) rulesError.value = describeError(error)
  } finally {
    if (seq === ruleSeq) rulesLoading.value = false
  }
}

async function loadEvents(page = 1) {
  const seq = ++eventSeq
  eventsLoading.value = true
  eventsError.value = ''
  if (page === 1) eventWindow = isoRange(eventMinutes.value)
  try {
    const data = await listAlertEvents({
      ...eventWindow, ruleId: eventRuleId.value.trim() || undefined, page, size: 20,
    })
    if (seq !== eventSeq) return
    events.value = data.items
    eventPages.value = data.totalPages
    eventPage.value = page
  } catch (error) {
    if (seq === eventSeq) eventsError.value = describeError(error)
  } finally {
    if (seq === eventSeq) eventsLoading.value = false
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
  if (!routesFor(form.value.method).some(r => r.route === form.value.route.trim())) {
    formError.value = '请从当前方法对应的已注册接口中选择路由'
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
    const payload = {
      method: form.value.method,
      route: form.value.route.trim(),
      metric: 'TPS',
      threshold: Number(form.value.threshold),
      cooldownSeconds: Number(form.value.cooldownSeconds),
      channels: form.value.channels,
      enabled: form.value.enabled,
    }
    const current = editing.value
    const fingerprint = JSON.stringify(payload)
    if (lastPayload !== fingerprint) {
      lastPayload = fingerprint
      lastKey = newIdempotencyKey()
    }
    const data = current
      ? await updateAlertRule(current.ruleId, { ...payload, expectedVersion: current.version })
      : await createAlertRule(payload, lastKey)
    lastPayload = null
    editRule()
    formOk.value = (current ? '已更新 ' : '已创建 ') + data.method + ' ' + data.route
    await loadRules(current ? rulePage.value : 1)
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
    await loadRules(rulePage.value)
  } catch (error) {
    rulesError.value = describeError(error)
  } finally {
    toggling.value = ''
  }
}

onMounted(() => {
  loadOptions()
  refreshLive()
  loadMetrics()
  loadRules()
  loadEvents()
  timer = setInterval(() => {
    if (!autoRefresh.value || document.hidden) return
    refreshLive()
    if (eventPage.value === 1 && !eventsLoading.value) loadEvents()
  }, 5000)
})
onUnmounted(() => clearInterval(timer))
</script>

<template>
  <AdminShell title="监控告警" subtitle="按方法+路由模板统计 TPS 与错误率；单秒 TPS 严格超阈值触发，冷却期内不重复">
    <MallSettlement admin />
    <section class="admin-card">
      <div class="card-head">
        <h2>全站 TPS · 最近 60 秒</h2>
        <label><input v-model="autoRefresh" type="checkbox" /> 每 5 秒刷新趋势及最新事件</label>
        <button class="ghost" @click="refreshLive()">刷新趋势</button>
      </div>
      <p v-if="liveError" class="error-box">{{ liveError }}</p>
      <template v-else-if="live">
        <div class="live-kpis stats">
          <div class="live-kpi"><span>请求</span><b class="num">{{ live.requests }}</b></div>
          <div class="live-kpi accent"><span>峰值</span><b class="num">{{ peak }} TPS</b></div>
          <div class="live-kpi"><span>4xx</span><b class="num">{{ live.clientErrors }}</b></div>
          <div class="live-kpi" :class="{ err: live.serverErrors > 0 }"><span>5xx</span><b class="num">{{ live.serverErrors }}</b></div>
          <div class="live-kpi"><span>错误率</span><b class="num">{{ live.requests ? fmtNum(100 * (live.clientErrors + live.serverErrors) / live.requests) + '%' : '—' }}</b></div>
        </div>
        <svg viewBox="0 0 590 100" preserveAspectRatio="none" role="img" aria-label="全站每秒请求数趋势" class="trend">
          <defs>
            <linearGradient id="tpsAreaGrad" x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" stop-color="#ff5500" stop-opacity="0.24" />
              <stop offset="100%" stop-color="#ff5500" stop-opacity="0.02" />
            </linearGradient>
          </defs>
          <path d="M0 8H590 M0 50H590 M0 92H590" stroke="#f0e6df" stroke-dasharray="4 4"/>
          <polygon v-if="trend" :points="`0,96 ${trend} 590,96`" fill="url(#tpsAreaGrad)"/>
          <polyline :points="trend" fill="none" stroke="#ff5500" stroke-width="2.2" vector-effect="non-scaling-stroke"/>
        </svg>
        <div class="card-head muted"><span>60 秒前</span><span>截至 {{ fmtTime(live.end) }}（本地时间）</span></div>
      </template>
      <p v-if="eventPage === 1 && events.length && !eventsError" role="status" class="latest">
        最近匹配告警 · {{ fmtTime(events[0].triggeredAt) }} · {{ events[0].method }} {{ events[0].route }}
        · {{ events[0].observedValue }} TPS 超过阈值 {{ events[0].threshold }}
      </p>
    </section>
    <section class="admin-card">
      <div class="card-head">
        <h2>接口指标</h2>
        <span class="muted">按时间倒序 · 每页 50 条 · 无请求的时间桶显示为零</span>
      </div>
      <div class="filters">
        <select v-model="metricFilter.method" data-testid="metric-method" @change="metricFilter.route = ''; loadMetrics()">
          <option value="">全部方法</option>
          <option v-for="m in METHODS" :key="m" :value="m">{{ m }}</option>
        </select>
        <select v-model="metricFilter.route" data-testid="metric-route" @change="loadMetrics()">
          <option value="">全部接口</option>
          <option v-for="path in new Set(routesFor(metricFilter.method).map(r => r.route))" :key="path">{{ path }}</option>
        </select>
        <select v-model.number="metricFilter.bucketSeconds" data-testid="metric-bucket" @change="loadMetrics()">
          <option v-for="b in BUCKETS" :key="b.value" :value="b.value">{{ b.label }}桶</option>
        </select>
        <select v-model.number="metricFilter.windowMinutes" data-testid="metric-window" @change="loadMetrics()">
          <option :value="5">最近 5 分钟</option>
          <option :value="15">最近 15 分钟</option>
          <option :value="60">最近 1 小时</option>
          <option :value="1440">最近 24 小时</option>
        </select>
        <button class="ghost" :disabled="metricsLoading" data-testid="metric-refresh" @click="loadMetrics()">刷新</button>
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
            <td data-label="方法"><span class="pill" :class="`m-${(row.method || '').toLowerCase()}`">{{ row.method }}</span></td>
            <td data-label="路由" class="mono">{{ row.route }}</td>
            <td data-label="请求" class="num">{{ row.requestCount }}</td>
            <td data-label="4xx" class="num">{{ row.clientErrorCount }}</td>
            <td data-label="5xx" class="num" :class="{ 'err-cell': row.serverErrorCount > 0 }">{{ row.serverErrorCount }}</td>
            <td data-label="平均 TPS" class="num">{{ fmtNum(row.avgTps) }}</td>
            <td data-label="峰值 TPS" class="num">{{ fmtNum(row.peakTps) }}</td>
          </tr>
        </tbody>
      </table>
      <div v-if="metricPages > 1" class="filters pager">
        <button class="ghost" :disabled="metricPage <= 1" @click="loadMetrics(metricPage - 1)">上一页</button>
        <span>{{ metricPage }} / {{ metricPages }}</span>
        <button class="ghost" :disabled="metricPage >= metricPages" @click="loadMetrics(metricPage + 1)">下一页</button>
      </div>
    </section>

    <section class="admin-card">
      <div class="card-head"><h2>告警规则</h2><button class="ghost" @click="loadRules(rulePage)">刷新规则</button></div>
      <p v-if="rulesLoading" class="muted">加载中…</p>
      <p v-if="rulesError" class="error-box" data-testid="alert-rules-error">{{ rulesError }}</p>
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
              <button class="ghost" :disabled="saving" @click="editRule(rule)">编辑</button>
              <button class="ghost" @click="eventRuleId = rule.ruleId; loadEvents()">查看事件</button>
              <button class="ghost" :disabled="!!toggling || editing?.ruleId === rule.ruleId" @click="toggleRule(rule)">{{ rule.enabled ? '停用' : '启用' }}</button>
            </td>
          </tr>
        </tbody>
      </table>
      <div v-if="rulePages > 1" class="filters pager">
        <button class="ghost" :disabled="rulePage <= 1" @click="loadRules(rulePage - 1)">上一页</button>
        <span>{{ rulePage }} / {{ rulePages }}</span>
        <button class="ghost" :disabled="rulePage >= rulePages" @click="loadRules(rulePage + 1)">下一页</button>
      </div>

      <form ref="ruleForm" class="rule-form" @submit.prevent="submitRule">
        <h3>{{ editing ? '编辑规则 · v' + editing.version : '新建规则' }}</h3>
        <p v-if="optionsError" class="error-box">{{ optionsError }} <button type="button" @click="loadOptions()">重试</button></p>
        <div class="grid-3">
          <label class="field">
            <span>方法</span>
            <select v-model="form.method" data-testid="alert-rule-method" @change="form.route = routesFor(form.method)[0]?.route || ''">
              <option v-for="m in METHODS" :key="m" :value="m">{{ m }}</option>
            </select>
          </label>
          <label class="field wide">
            <span>路由模板</span>
            <select v-model="form.route" data-testid="alert-rule-route">
              <option v-for="r in routesFor(form.method)" :key="r.route">{{ r.route }}</option>
            </select>
          </label>
        </div>
        <div class="grid-3">
          <label class="field"><span>阈值（TPS，整数）</span><input v-model="form.threshold" data-testid="alert-rule-threshold" inputmode="numeric" /></label>
          <label class="field"><span>冷却（秒）</span><input v-model="form.cooldownSeconds" data-testid="alert-rule-cooldown" inputmode="numeric" /></label>
          <div class="field">
            <span>通道</span>
            <label v-for="channel in options.channels" :key="channel" class="checkbox">
              <input type="checkbox" :checked="form.channels.includes(channel)" :data-testid="'alert-rule-' + channel.toLowerCase()" @change="toggleChannel(channel)" />
              {{ channel === 'LOG' ? '日志 LOG' : channel }}
            </label>
          </div>
        </div>
        <p v-if="formError" class="form-error" data-testid="alert-rule-error">{{ formError }}</p>
        <p v-if="formOk" class="ok" data-testid="alert-rule-ok">{{ formOk }}</p>
        <div class="form-foot">
          <button v-if="editing" class="ghost" type="button" :disabled="saving" @click="editRule()">取消编辑</button>
          <button class="primary" type="submit" :disabled="saving || !options.routes.length" data-testid="alert-rule-submit">{{ saving ? '提交中…' : editing ? '保存修改' : '创建规则' }}</button>
        </div>
      </form>
    </section>

    <section class="admin-card">
      <div class="card-head">
        <h2>告警事件</h2>
        <div class="filters">
          <select v-model.number="eventMinutes" @change="loadEvents()">
            <option :value="15">最近 15 分钟</option><option :value="60">最近 1 小时</option><option :value="1440">最近 24 小时</option>
          </select>
          <input v-model="eventRuleId" data-testid="event-rule-id" placeholder="按规则 ID 过滤" @keyup.enter="loadEvents()" />
          <button v-if="eventRuleId" class="ghost" @click="eventRuleId = ''; loadEvents()">清除筛选</button>
          <button class="ghost" :disabled="eventsLoading" data-testid="alert-events-refresh" @click="loadEvents()">刷新</button>
        </div>
      </div>
      <p v-if="eventsLoading && !events.length" class="muted">加载中…</p>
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
              <span v-for="d in event.deliveries" :key="d.channel" class="delivery"
                    :class="{ sent: d.status === 'SENT', failed: d.status === 'FAILED', pending: d.status === 'PENDING' }">
                {{ d.channel }}·{{ d.status === 'SENT' ? '已发送' : d.status === 'PENDING' ? '待发送' : d.attempts >= 3 ? '投递失败' : '等待重试' }}<template v-if="d.attempts">×{{ d.attempts }}</template>
              </span>
            </td>
          </tr>
        </tbody>
      </table>
      <div v-if="eventPages > 1" class="filters pager">
        <button class="ghost" :disabled="eventPage <= 1" @click="loadEvents(eventPage - 1)">上一页</button>
        <span>{{ eventPage }} / {{ eventPages }}</span>
        <button class="ghost" :disabled="eventPage >= eventPages" @click="loadEvents(eventPage + 1)">下一页</button>
      </div>
    </section>
  </AdminShell>
</template>

<style scoped src="@/styles/admin.css"></style>

<style scoped>
.live-kpis {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 0.6rem;
}
.live-kpi {
  padding: 0.7rem 0.85rem;
  border-radius: 12px;
  background: var(--surface-subtle);
  border: 1px solid var(--border-line);
}
.live-kpi.accent {
  background: #fff7f2;
  border-color: #ffe0cc;
}
.live-kpi.err {
  background: #fff2f0;
  border-color: #ffccc7;
}
.live-kpi span {
  display: block;
  font-size: 0.74rem;
  color: var(--text-muted);
}
.live-kpi b {
  display: block;
  margin-top: 0.2rem;
  font-size: 1.2rem;
  color: var(--text-primary);
}
.live-kpi.accent b {
  color: var(--brand-primary);
}
.live-kpi.err b {
  color: #cf1322;
}
.pill.m-get { background: #edf5ff; color: #1664d6; }
.pill.m-post { background: #edf9f0; color: #1f7a3e; }
.pill.m-patch, .pill.m-put { background: #fff5ed; color: #d94600; }
.pill.m-delete { background: #fff2f0; color: #cf1322; }
.err-cell { color: #cf1322; font-weight: 700; }
@media (max-width: 680px) {
  .live-kpis {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
.trend { width: 100%; height: 130px; background: #f6fbfa; margin: 12px 0; }
.stats { gap: 1.4rem; color: #455865; }
.stats b { color: #096a63; font-size: 1.15rem; }
.latest { background: #fff5df; color: #854309; padding: 12px; border-radius: 8px; overflow-wrap: anywhere; }
.pager { justify-content: flex-end; margin-top: 12px; }
.admin-card { overflow-x: auto; }
.filters select, .field select { max-width: 100%; min-width: 0; }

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
