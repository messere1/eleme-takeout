<script setup>
// 积分中心（SRS V2.0 §7.5 / FR-P）：概览 + 明细 + 批次 + 商城兑换 + 兑换记录。
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { describeError } from '@/api/v2/client'
import {
  getMyPoints,
  listMallItems,
  listEntries,
  listLots,
  listRedemptions,
  redeem as postRedemption,
} from '@/api/v2/points'

const PAGE_SIZE = 10
const router = useRouter()

// 从个人中心进来的页面保留“返回我的”；直接打开链接时退回个人中心。
function goBack() {
  router.push('/profile')
}

const overview = ref(null)
const overviewError = ref('')
const tab = ref('entries')

const entries = ref([])
const entryType = ref('')
const entryPage = ref(1)
const entryTotalPages = ref(1)
const entryError = ref('')
const entryLoading = ref(false)

const lots = ref([])
const lotsError = ref('')

const mall = ref([])
const mallError = ref('')
const mallLoading = ref(false)

const redemptions = ref([])
const redemptionError = ref('')

const redeemQty = ref({})
const redeeming = ref(0)
const message = ref('')
const messageError = ref(false)
const issuedCoupon = ref(false)

const ENTRY_TYPES = [
  ['', '全部类型'],
  ['EARN', '获取'],
  ['SPEND', '消费'],
  ['EXPIRE', '过期'],
  ['RETURN', '退回'],
  ['REVOKE', '扣回'],
  ['OFFSET', '抵扣冲抵'],
]
const ENTRY_TEXT = Object.fromEntries(ENTRY_TYPES.filter(([key]) => key))

function fmtTime(value) {
  return value ? String(value).replace('T', ' ').slice(0, 16) : '—'
}

function fmtInt(value) {
  return String(Number(value) || 0)
}

const tabs = [
  { key: 'entries', label: '积分明细' },
  { key: 'lots', label: '积分批次' },
  { key: 'mall', label: '积分商城' },
  { key: 'redemptions', label: '兑换记录' },
]

async function loadOverview() {
  overviewError.value = ''
  try {
    overview.value = await getMyPoints()
  } catch (error) {
    overview.value = null
    overviewError.value = describeError(error)
  }
}

async function loadEntries(nextPage = entryPage.value) {
  entryLoading.value = true
  entryError.value = ''
  try {
    const data = await listEntries({
      type: entryType.value || undefined,
      page: nextPage,
      size: PAGE_SIZE,
    })
    entries.value = data?.items || []
    entryPage.value = data?.page || nextPage
    entryTotalPages.value = Math.max(1, data?.totalPages || 1)
  } catch (error) {
    entries.value = []
    entryError.value = describeError(error)
  } finally {
    entryLoading.value = false
  }
}

async function loadLots() {
  lotsError.value = ''
  try {
    lots.value = (await listLots())?.items || []
  } catch (error) {
    lots.value = []
    lotsError.value = describeError(error)
  }
}

async function loadMall() {
  mallLoading.value = true
  mallError.value = ''
  try {
    mall.value = (await listMallItems())?.items || []
  } catch (error) {
    mall.value = []
    mallError.value = describeError(error)
  } finally {
    mallLoading.value = false
  }
}

async function loadRedemptions() {
  redemptionError.value = ''
  try {
    redemptions.value = (await listRedemptions())?.items || []
  } catch (error) {
    redemptions.value = []
    redemptionError.value = describeError(error)
  }
}

async function loadTab() {
  message.value = ''
  if (tab.value === 'entries') await loadEntries(1)
  else if (tab.value === 'lots') await loadLots()
  else if (tab.value === 'mall') await loadMall()
  else await loadRedemptions()
}

function qtyOf(item) {
  const raw = Number(redeemQty.value[item.itemId] || 1)
  return Number.isInteger(raw) && raw > 0 ? raw : 1
}

function setQty(item, value) {
  const max = Math.max(1, Number(item.stock) || 1)
  const next = Math.min(max, Math.max(1, Number(value) || 1))
  redeemQty.value = { ...redeemQty.value, [item.itemId]: next }
}

const canRedeem = (item) => item.enabled && Number(item.stock) > 0 && !redeeming.value

async function redeem(item) {
  if (!canRedeem(item)) return
  redeeming.value = item.itemId
  message.value = ''
  try {
    const data = await postRedemption({ itemId: item.itemId, quantity: qtyOf(item) })
    issuedCoupon.value = Boolean(data.coupon)
    message.value = `已兑换「${data.itemName || item.name}」×${data.quantity}，消耗 ${fmtInt(data.usedPoints)} 积分`
      + (data.coupon ? '，红包已放入「红包卡券」' : '')
    messageError.value = false
    await Promise.all([loadOverview(), loadMall()])
    if (tab.value === 'redemptions') await loadRedemptions()
  } catch (error) {
    message.value = describeError(error)
    messageError.value = true
  } finally {
    redeeming.value = 0
  }
}

function lotExpired(lot) {
  return lot.expiresAt ? new Date(lot.expiresAt).getTime() <= Date.now() : false
}

const expiringHint = computed(() => {
  const value = Number(overview.value?.expiringPoints || 0)
  return value > 0 ? `未来 30 天将过期 ${value} 积分` : '未来 30 天没有即将到期的积分'
})

onMounted(async () => {
  await loadOverview()
  await loadEntries(1)
})
</script>

<template>
  <section class="points-page">
    <button class="page-back" data-testid="points-back" @click="goBack">← 返回我的</button>
    <header class="points-head">
      <div>
        <p class="eyebrow">我的积分</p>
        <p v-if="overview" data-testid="points-available" class="points-available">{{ fmtInt(overview.availablePoints) }}</p>
        <p v-else class="points-available">—</p>
        <p class="balance-tip">可用积分 · 100 积分 ≈ ¥1（以结算报价为准）</p>
      </div>
      <span v-if="overview" class="expiring" data-testid="points-expiring">{{ expiringHint }}</span>
    </header>

    <p v-if="overviewError" class="error-box" data-testid="points-error">{{ overviewError }}</p>

    <dl v-if="overview" class="stat-grid">
      <div class="stat"><dt>待冲抵</dt><dd data-testid="points-pending">{{ fmtInt(overview.pendingOffsetPoints) }}</dd></div>
      <div class="stat"><dt>即将到期</dt><dd data-testid="points-expiring-count">{{ fmtInt(overview.expiringPoints) }}</dd></div>
      <div class="stat"><dt>最近到期</dt><dd data-testid="points-next-expiry">{{ fmtTime(overview.nextExpiryAt) }}</dd></div>
    </dl>

    <nav class="tabs">
      <button
        v-for="item in tabs"
        :key="item.key"
        class="tab"
        :class="{ active: tab === item.key }"
        :data-testid="`points-tab-${item.key}`"
        @click="tab = item.key; loadTab()"
      >{{ item.label }}</button>
    </nav>

    <p v-if="message" class="feedback" :class="{ bad: messageError }" data-testid="points-message">
      {{ message }}
      <RouterLink v-if="issuedCoupon" to="/coupons" class="feedback-link" data-testid="points-goto-coupons">查看红包 ›</RouterLink>
    </p>

    <!-- 明细 -->
    <section v-if="tab === 'entries'" class="card">
      <div class="card-head">
        <h3>积分明细</h3>
        <select v-model="entryType" data-testid="points-type-filter" @change="loadEntries(1)">
          <option v-for="[key, label] in ENTRY_TYPES" :key="key || 'all'" :value="key">{{ label }}</option>
        </select>
      </div>
      <p v-if="entryLoading" class="muted">加载中…</p>
      <p v-else-if="entryError" class="error-box" data-testid="entries-error">{{ entryError }}</p>
      <p v-else-if="!entries.length" class="muted" data-testid="entries-empty">暂无积分明细</p>
      <ul v-else class="entry-list">
        <li v-for="entry in entries" :key="entry.id" :data-testid="`entry-${entry.id}`" class="entry-row">
          <div class="entry-main">
            <span class="entry-type">{{ ENTRY_TEXT[entry.type] || entry.type }}</span>
            <span class="entry-delta" :class="{ minus: Number(entry.delta) < 0 }">
              {{ Number(entry.delta) > 0 ? '+' : '' }}{{ fmtInt(entry.delta) }}
            </span>
          </div>
          <div class="entry-meta">
            <span>{{ fmtTime(entry.createdAt) }}</span>
            <span>余额 {{ fmtInt(entry.balanceAfter) }}</span>
            <span v-if="entry.ruleVersion">规则 v{{ entry.ruleVersion }}</span>
          </div>
        </li>
      </ul>
      <div v-if="entryTotalPages > 1" class="pager">
        <button :disabled="entryPage <= 1 || entryLoading" data-testid="entries-prev" @click="loadEntries(entryPage - 1)">上一页</button>
        <span>第 {{ entryPage }} / {{ entryTotalPages }} 页</span>
        <button :disabled="entryPage >= entryTotalPages || entryLoading" data-testid="entries-next" @click="loadEntries(entryPage + 1)">下一页</button>
      </div>
    </section>

    <!-- 批次 -->
    <section v-else-if="tab === 'lots'" class="card">
      <h3>积分批次</h3>
      <p class="hint">按到期时间升序；已用或已过期的批次不计入可用积分。</p>
      <p v-if="lotsError" class="error-box" data-testid="lots-error">{{ lotsError }}</p>
      <p v-else-if="!lots.length" class="muted" data-testid="lots-empty">暂无积分批次</p>
      <ul v-else class="lot-list">
        <li v-for="lot in lots" :key="lot.id" :data-testid="`lot-${lot.id}`" class="lot-row" :class="{ expired: lotExpired(lot) }">
          <span class="lot-remaining">{{ fmtInt(lot.remainingPoints) }}<small> / {{ fmtInt(lot.grantedPoints) }}</small></span>
          <span class="lot-expiry">{{ lotExpired(lot) ? '已过期' : `到期 ${fmtTime(lot.expiresAt)}` }}</span>
        </li>
      </ul>
    </section>

    <!-- 商城 -->
    <section v-else-if="tab === 'mall'" class="card">
      <h3>积分商城</h3>
      <p v-if="mallLoading" class="muted">加载中…</p>
      <p v-else-if="mallError" class="error-box" data-testid="mall-error">{{ mallError }}</p>
      <p v-else-if="!mall.length" class="muted" data-testid="mall-empty">暂无可兑换商品</p>
      <div v-else class="mall-grid">
        <article v-for="item in mall" :key="item.itemId" :data-testid="`mall-${item.itemId}`" class="mall-card" :class="{ off: !item.enabled || Number(item.stock) <= 0 }">
          <div class="mall-emoji">🎁</div>
          <h4>{{ item.name }}</h4>
          <p class="mall-price">{{ fmtInt(item.pointsPrice) }} 积分</p>
          <p v-if="item.couponAmount" class="mall-coupon">
            红包 ¥{{ Number(item.couponAmount).toFixed(0) }}<span v-if="Number(item.minSpend) > 0"> · 满 {{ Number(item.minSpend).toFixed(0) }} 可用</span>
          </p>
          <p class="mall-stock">库存 {{ fmtInt(item.stock) }}<span v-if="!item.enabled"> · 已下架</span></p>
          <div class="mall-actions">
            <input
              type="number"
              min="1"
              :max="Math.max(1, Number(item.stock) || 1)"
              :value="qtyOf(item)"
              :data-testid="`mall-qty-${item.itemId}`"
              :disabled="!canRedeem(item)"
              @change="setQty(item, $event.target.value)"
            />
            <button
              :data-testid="`mall-redeem-${item.itemId}`"
              :disabled="!canRedeem(item)"
              @click="redeem(item)"
            >{{ redeeming === item.itemId ? '兑换中…' : '兑换' }}</button>
          </div>
        </article>
      </div>
    </section>

    <!-- 兑换记录 -->
    <section v-else class="card">
      <h3>兑换记录</h3>
      <p v-if="redemptionError" class="error-box" data-testid="redemptions-error">{{ redemptionError }}</p>
      <p v-else-if="!redemptions.length" class="muted" data-testid="redemptions-empty">暂无兑换记录</p>
      <ul v-else class="entry-list">
        <li v-for="record in redemptions" :key="record.id" :data-testid="`redemption-${record.id}`" class="entry-row">
          <div class="entry-main">
            <span class="entry-type">{{ record.itemName }} ×{{ record.quantity }}</span>
            <span class="entry-delta minus">−{{ fmtInt(record.usedPoints) }}</span>
          </div>
          <div class="entry-meta">
            <span>{{ fmtTime(record.createdAt) }}</span>
            <span>{{ record.status === 'SUCCEEDED' ? '已完成' : record.status }}</span>
          </div>
        </li>
      </ul>
    </section>
  </section>
</template>

<style scoped>
.points-page {
  max-width: 46rem;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 1rem;
}
.points-head {
  background: linear-gradient(120deg, #ffb020, #ff7a18);
  color: #fff;
  border-radius: var(--card-radius);
  padding: 1.2rem 1.4rem;
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 1rem;
  flex-wrap: wrap;
}
.eyebrow {
  margin: 0;
  font-size: 0.85rem;
  opacity: 0.9;
}
.points-available {
  margin: 0.2rem 0 0;
  font-size: 2.2rem;
  font-weight: 800;
  line-height: 1.1;
}
.balance-tip {
  margin: 0.2rem 0 0;
  font-size: 0.82rem;
  opacity: 0.9;
}
.expiring {
  background: rgba(255, 255, 255, 0.22);
  border-radius: 999px;
  padding: 0.25rem 0.8rem;
  font-size: 0.8rem;
}
.stat-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 0.6rem;
  margin: 0;
}
.stat {
  background: #fff;
  border-radius: 12px;
  padding: 0.8rem 0.9rem;
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.05);
  min-width: 0;
}
.stat dt {
  color: #999;
  font-size: 0.78rem;
}
.stat dd {
  margin: 0.25rem 0 0;
  font-weight: 700;
  word-break: break-all;
}
.tabs {
  display: flex;
  gap: 0.5rem;
  flex-wrap: wrap;
}
.tab {
  border: 1px solid #eee;
  background: #fff;
  padding: 0.45rem 1.1rem;
  border-radius: 999px;
  cursor: pointer;
  color: #666;
}
.tab.active {
  background: var(--brand-gradient);
  color: #fff;
  border-color: transparent;
}
.card {
  background: #fff;
  border-radius: var(--card-radius);
  padding: 1rem 1.2rem;
  box-shadow: 0 6px 24px rgba(0, 0, 0, 0.06);
  display: flex;
  flex-direction: column;
  gap: 0.6rem;
}
.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.6rem;
  flex-wrap: wrap;
}
.card-head h3,
.card h3 {
  margin: 0;
  font-size: 1rem;
}
.card-head select {
  border: 1px solid #eee;
  border-radius: 10px;
  padding: 0.45rem 0.7rem;
  font: inherit;
  background: #fff;
}
.entry-list,
.lot-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
}
.entry-row,
.lot-row {
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
  padding: 0.7rem 0;
  border-bottom: 1px dashed #f0f0f0;
}
.entry-row:last-child,
.lot-row:last-child {
  border-bottom: none;
}
.entry-main,
.lot-row {
  flex-direction: row;
  align-items: center;
  justify-content: space-between;
  gap: 0.8rem;
}
.entry-meta {
  display: flex;
  gap: 0.8rem;
  color: #aaa;
  font-size: 0.78rem;
  flex-wrap: wrap;
}
.entry-type {
  font-weight: 600;
}
.entry-delta {
  color: #2f9e44;
  font-weight: 700;
}
.entry-delta.minus {
  color: #d4380d;
}
.lot-remaining small {
  color: #aaa;
  font-weight: 400;
}
.lot-expiry {
  color: #888;
  font-size: 0.82rem;
}
.lot-row.expired .lot-remaining {
  color: #bbb;
  text-decoration: line-through;
}
.mall-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(9.5rem, 1fr));
  gap: 0.7rem;
}
.mall-card {
  border: 1px solid #f0f0f0;
  border-radius: 12px;
  padding: 0.8rem;
  display: flex;
  flex-direction: column;
  gap: 0.3rem;
  min-width: 0;
}
.mall-card.off {
  opacity: 0.55;
}
.mall-emoji {
  font-size: 1.6rem;
}
.mall-card h4 {
  margin: 0;
  font-size: 0.92rem;
  overflow-wrap: anywhere;
}
.mall-price {
  margin: 0;
  color: #ff5000;
  font-weight: 700;
}
.mall-coupon {
  margin: 0.15rem 0 0;
  font-size: 0.78rem;
  color: #ff5000;
}
.mall-stock {
  margin: 0;
  color: #999;
  font-size: 0.78rem;
}
.mall-actions {
  display: flex;
  gap: 0.4rem;
  margin-top: 0.2rem;
}
.mall-actions input {
  width: 3.2rem;
  border: 1px solid #eee;
  border-radius: 8px;
  padding: 0.3rem 0.4rem;
  font: inherit;
}
.mall-actions button {
  flex: 1;
  border: none;
  border-radius: 999px;
  background: var(--brand-gradient);
  color: #fff;
  font-weight: 600;
  padding: 0.35rem 0;
  cursor: pointer;
  white-space: nowrap;
}
.mall-actions button:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}
.feedback-link {
  margin-left: 0.4rem;
  color: #ff5000;
}
.feedback {
  margin: 0;
  background: #f6fff8;
  border: 1px solid #d6efdc;
  color: #23582f;
  border-radius: 10px;
  padding: 0.6rem 0.9rem;
  font-size: 0.86rem;
}
.feedback.bad {
  background: #fff7f5;
  border-color: #ffd9cc;
  color: #b3261e;
}
.hint {
  margin: 0;
  color: #a07a55;
  font-size: 0.8rem;
}
.pager {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.6rem;
  font-size: 0.85rem;
  color: #888;
}
.pager button {
  border: 1px solid #eee;
  background: #fff;
  border-radius: 999px;
  padding: 0.3rem 0.9rem;
  cursor: pointer;
}
.pager button:disabled {
  color: #ccc;
  cursor: not-allowed;
}
.muted {
  color: #aaa;
  text-align: center;
  margin: 0;
}
.error-box {
  margin: 0;
  background: #fff7f5;
  border: 1px solid #ffd9cc;
  border-radius: 10px;
  padding: 0.6rem 0.9rem;
  color: #b3261e;
  font-size: 0.86rem;
}
@media (max-width: 520px) {
  .stat-grid {
    grid-template-columns: 1fr 1fr;
  }
  .points-available {
    font-size: 1.8rem;
  }
}

.page-back {
  align-self: flex-start;
  border: none;
  background: transparent;
  color: #888;
  font-size: 0.85rem;
  cursor: pointer;
  padding: 0.1rem 0;
}
.page-back:hover {
  color: #ff5a1f;
}
</style>
