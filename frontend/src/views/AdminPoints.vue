<script setup>
// 管理端 · 积分规则与商城（契约 docs/api-v2.0.md §5；SRS FR-P01–P04、FR-A03）。
// EARN 规则配置 {fixedPoints,pointsPerYuan,validDays}；
// REDEEM 规则配置 {pointsPerYuan,maxDiscountBps}。修改开关需要 expectedVersion。
import { onMounted, ref } from 'vue'
import AdminShell from '@/components/AdminShell.vue'
import { describeError } from '@/api/v2/client'
import {
  createMallItem,
  createPointRule,
  listMallItems,
  listPointRules,
  updateMallItem,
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

const items = ref([])
const itemsLoading = ref(false)
const itemsError = ref('')
const itemForm = ref({ name: '', pointsPrice: '100', stock: '10' })
const savingItem = ref(false)
const itemError = ref('')
const itemOk = ref('')
const editing = ref({})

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

async function loadItems() {
  itemsLoading.value = true
  itemsError.value = ''
  try {
    const data = await listMallItems({ page: 1, size: 50 })
    items.value = data?.items || []
  } catch (error) {
    items.value = []
    itemsError.value = describeError(error)
  } finally {
    itemsLoading.value = false
  }
}

async function submitItem() {
  itemError.value = ''
  itemOk.value = ''
  const form = itemForm.value
  if (!form.name.trim() || form.name.trim().length > 80) {
    itemError.value = '商品名称需为 1–80 个字符'
    return
  }
  if (!isInt(form.pointsPrice, 1, 99999999)) {
    itemError.value = '积分单价需为正整数'
    return
  }
  if (!isInt(form.stock, 0, 99999999)) {
    itemError.value = '库存需为非负整数'
    return
  }
  savingItem.value = true
  try {
    const data = await createMallItem({
      name: form.name.trim(),
      pointsPrice: Number(form.pointsPrice),
      stock: Number(form.stock),
      enabled: true,
    })
    itemOk.value = `已上架「${data.name}」，库存 ${data.stock}`
    itemForm.value = { name: '', pointsPrice: '100', stock: '10' }
    await loadItems()
  } catch (error) {
    itemError.value = describeError(error)
  } finally {
    savingItem.value = false
  }
}

function patchOf(item) {
  return editing.value[item.itemId] || {}
}

function setPatch(item, key, value) {
  editing.value = { ...editing.value, [item.itemId]: { ...patchOf(item), [key]: value } }
}

async function saveItem(item) {
  const patch = patchOf(item)
  const stock = patch.stock ?? item.stock
  const pointsPrice = patch.pointsPrice ?? item.pointsPrice
  if (!isInt(pointsPrice, 1, 99999999)) {
    itemError.value = '积分单价需为正整数'
    return
  }
  if (!isInt(stock, 0, 99999999)) {
    itemError.value = '库存需为非负整数'
    return
  }
  itemError.value = ''
  try {
    await updateMallItem(item.itemId, {
      name: item.name,
      pointsPrice: Number(pointsPrice),
      stock: Number(stock),
      enabled: patch.enabled ?? item.enabled,
      expectedVersion: item.version,
    })
    editing.value = { ...editing.value, [item.itemId]: {} }
    itemOk.value = '商品已更新'
    await loadItems()
  } catch (error) {
    itemError.value = describeError(error)
  }
}

onMounted(() => {
  loadRules()
  loadItems()
})
</script>

<template>
  <AdminShell title="积分规则与商城" subtitle="规则可配置多渠道发放与抵扣比例；修改即时生效并保留历史版本">
    <section class="admin-card">
      <h2>积分规则</h2>
      <p v-if="rulesLoading" class="muted">加载中…</p>
      <p v-else-if="rulesError" class="error-box" data-testid="point-rules-error">{{ rulesError }}</p>
      <p v-else-if="!rules.length" class="muted" data-testid="point-rules-empty">暂无规则版本</p>
      <table v-else class="data-table" data-testid="point-rules-table">
        <thead>
          <tr><th>规则</th><th>类型/渠道</th><th>优先级</th><th>配置</th><th>生效</th><th>状态</th><th>操作</th></tr>
        </thead>
        <tbody>
          <tr v-for="rule in rules" :key="`${rule.ruleId}-${rule.version}`">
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
            <label class="field"><span>抵扣上限（基点）</span><input v-model="ruleForm.maxDiscountBps" data-testid="point-rule-max-bps" inputmode="numeric" /></label>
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

    <section class="admin-card">
      <h2>商城商品</h2>
      <p v-if="itemsLoading" class="muted">加载中…</p>
      <p v-else-if="itemsError" class="error-box" data-testid="mall-error">{{ itemsError }}</p>
      <p v-else-if="!items.length" class="muted" data-testid="mall-empty">暂无商品</p>
      <table v-else class="data-table" data-testid="mall-table">
        <thead>
          <tr><th>名称</th><th>积分价</th><th>库存</th><th>版本</th><th>状态</th><th>操作</th></tr>
        </thead>
        <tbody>
          <tr v-for="item in items" :key="item.itemId">
            <td data-label="名称">{{ item.name }}</td>
            <td data-label="积分价">
              <input
                class="mini-input"
                inputmode="numeric"
                :value="patchOf(item).pointsPrice ?? item.pointsPrice"
                :data-testid="`mall-price-${item.itemId}`"
                @input="setPatch(item, 'pointsPrice', $event.target.value)"
              />
            </td>
            <td data-label="库存">
              <input
                class="mini-input"
                inputmode="numeric"
                :value="patchOf(item).stock ?? item.stock"
                :data-testid="`mall-stock-${item.itemId}`"
                @input="setPatch(item, 'stock', $event.target.value)"
              />
            </td>
            <td data-label="版本">v{{ item.version }}</td>
            <td data-label="状态">
              <span class="pill" :class="{ off: !item.enabled }">{{ item.enabled ? '上架' : '下架' }}</span>
            </td>
            <td data-label="操作" class="row-actions">
              <button class="ghost" :data-testid="`mall-toggle-${item.itemId}`" @click="setPatch(item, 'enabled', !item.enabled)">切换</button>
              <button class="primary" :data-testid="`mall-save-${item.itemId}`" @click="saveItem(item)">保存</button>
            </td>
          </tr>
        </tbody>
      </table>

      <form class="item-form" @submit.prevent="submitItem">
        <h3>新建商品</h3>
        <div class="grid-3">
          <label class="field"><span>名称</span><input v-model="itemForm.name" data-testid="mall-name" maxlength="80" /></label>
          <label class="field"><span>积分单价</span><input v-model="itemForm.pointsPrice" data-testid="mall-price-new" inputmode="numeric" /></label>
          <label class="field"><span>初始库存</span><input v-model="itemForm.stock" data-testid="mall-stock-new" inputmode="numeric" /></label>
        </div>
        <p v-if="itemError" class="form-error" data-testid="mall-form-error">{{ itemError }}</p>
        <p v-if="itemOk" class="ok" data-testid="mall-form-ok">{{ itemOk }}</p>
        <div class="form-foot">
          <button class="primary" type="submit" :disabled="savingItem" data-testid="mall-submit">
            {{ savingItem ? '提交中…' : '新建商品' }}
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
.rule-form,
.item-form {
  border-top: 1px solid #f2f2f2;
  margin-top: 1rem;
  padding-top: 0.25rem;
}
.form-foot {
  display: flex;
  justify-content: flex-end;
}
.mini-input {
  width: 6.5rem;
  padding: 0.3rem 0.45rem;
  border: 1px solid #e5e5e5;
  border-radius: 6px;
  font-size: 0.85rem;
}
</style>
