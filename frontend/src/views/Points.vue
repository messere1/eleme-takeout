<script setup>
// 积分中心（SRS V2.0 §7.5 / FR-P）：概览 + 明细 + 批次 + 商城兑换 + 兑换记录。
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { getProfile } from '@/api/user'
import { describeError, newIdempotencyKey } from '@/api/v2/client'
import {
  getMyPoints,
  listMallItems,
  listEntries,
  listLots,
  listRedemptions,
  redeem as postRedemption,
} from '@/api/v2/points'
import { POINTS_TABS, canRedeemItem } from '@/domain/points'
import { usePagedList } from '@/composables/usePagedList'
import { formatDateTime, formatInteger } from '@/utils/format'
import PointsEntryList from '@/components/points/PointsEntryList.vue'
import PointsLotList from '@/components/points/PointsLotList.vue'
import PointsMall from '@/components/points/PointsMall.vue'
import PointsRedemptionList from '@/components/points/PointsRedemptionList.vue'

const PAGE_SIZE = 10
const router = useRouter()

// 从个人中心进来的页面保留“返回我的”；直接打开链接时退回个人中心。
function goBack() {
  router.push('/profile')
}

const overview = ref(null)
const overviewError = ref('')
const tab = ref('entries')
const tabs = POINTS_TABS

const entryType = ref('')
const {
  items: entries,
  page: entryPage,
  totalPages: entryTotalPages,
  loading: entryLoading,
  error: entryError,
  load: loadEntries,
} = usePagedList(
  ({ page, size, filter }) => listEntries({ type: filter || undefined, page, size }),
  { pageSize: PAGE_SIZE, errorText: describeError, getFilter: () => entryType.value },
)

const lots = ref([])
const lotsError = ref('')

const mall = ref([])
const mallError = ref('')
const mallLoading = ref(false)

const redemptions = ref([])
const redemptionError = ref('')

const redeeming = ref(0)
const message = ref('')
const messageError = ref(false)
const redeemedOrder = ref(null)
const delivery = ref({ recipientName: '', recipientPhone: '', deliveryAddress: '' })
const mallPage = ref(1)
const mallPages = ref(1)
const historyPage = ref(1)
const historyPages = ref(1)
let retry = null

async function loadOverview() {
  overviewError.value = ''
  try {
    overview.value = await getMyPoints()
  } catch (error) {
    overview.value = null
    overviewError.value = describeError(error)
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

async function loadMall(page = 1) {
  mallLoading.value = true
  mallError.value = ''
  try {
    const data = await listMallItems({ page, size: 12 })
    mall.value = data.items
    mallPage.value = page
    mallPages.value = data.totalPages
  } catch (error) {
    mall.value = []
    mallError.value = describeError(error)
  } finally {
    mallLoading.value = false
  }
}

async function loadRedemptions(page = 1) {
  redemptionError.value = ''
  try {
    const data = await listRedemptions({ page, size: 12 })
    redemptions.value = data.items
    historyPage.value = page
    historyPages.value = data.totalPages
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

async function redeem({ item, quantity }) {
  if (!canRedeemItem(item, redeeming.value)) return
  redeemedOrder.value = null
  messageError.value = true
  if (!delivery.value.recipientName || !delivery.value.deliveryAddress || !/^1[3-9]\d{9}$/.test(delivery.value.recipientPhone)) {
    message.value = '请填写收货人、正确的手机号和配送地址'
    return
  }
  const total = item.pointsPrice * quantity
  if (total > overview.value?.availablePoints) {
    message.value = '可用积分不足'
    return
  }
  if (!window.confirm(`确认使用 ${total} 积分兑换「${item.name}」×${quantity}，另从钱包本金支付配送费 ¥${((item.deliveryFeeCents ?? 0) / 100).toFixed(2)}，配送至 ${delivery.value.deliveryAddress}？`)) return
  redeeming.value = item.itemId
  message.value = ''
  try {
    const body = { itemId: item.itemId, quantity, pointsPrice: item.pointsPrice, deliveryFeeCents: item.deliveryFeeCents ?? 0, ...delivery.value }
    const signature = JSON.stringify(body)
    if (retry?.signature !== signature) retry = { signature, key: newIdempotencyKey() }
    const data = await postRedemption(body, retry.key)
    retry = null
    redeemedOrder.value = data.orderId
    message.value = `已兑换「${data.itemName || item.name}」×${data.quantity}，消耗 ${formatInteger(data.usedPoints)} 积分`
    messageError.value = false
    await Promise.all([loadOverview(), loadMall(mallPage.value)])
    if (tab.value === 'redemptions') await loadRedemptions()
  } catch (error) {
    message.value = describeError(error)
    messageError.value = true
    if ([404, 409].includes(error?.httpStatus)) await loadMall(mallPage.value)
  } finally {
    redeeming.value = 0
  }
}

const expiringHint = computed(() => {
  const value = Number(overview.value?.expiringPoints || 0)
  return value > 0 ? `未来 30 天将过期 ${value} 积分` : '未来 30 天没有即将到期的积分'
})

onMounted(async () => {
  await Promise.all([
    loadOverview(),
    loadEntries(1),
    getProfile()
      .then((profile) => {
        if (!profile) return
        if (!delivery.value.recipientName && profile.nickname) delivery.value.recipientName = profile.nickname
        if (!delivery.value.recipientPhone && profile.phone) delivery.value.recipientPhone = profile.phone
        if (!delivery.value.deliveryAddress && profile.address) delivery.value.deliveryAddress = profile.address
      })
      .catch(() => {}),
  ])
})
</script>

<template>
  <section class="points-page">
    <button class="page-back" data-testid="points-back" @click="goBack">← 返回我的</button>
    <header class="points-head">
      <div>
        <p class="eyebrow">我的积分</p>
        <p v-if="overview" data-testid="points-available" class="points-available">{{ formatInteger(overview.availablePoints) }}</p>
        <p v-else class="points-available">—</p>
        <p class="balance-tip">可用积分 · 100 积分 ≈ ¥1（以结算报价为准）</p>
      </div>
      <span v-if="overview" class="expiring" data-testid="points-expiring">{{ expiringHint }}</span>
    </header>

    <p v-if="overviewError" class="error-box" data-testid="points-error">{{ overviewError }}</p>

    <dl v-if="overview" class="stat-grid">
      <!-- 后端已停用「待冲抵」口径（pendingOffsetPoints 仅兼容保留），页面只展示有效积分与到期信息。 -->
      <div class="stat"><dt>即将到期</dt><dd data-testid="points-expiring-count">{{ formatInteger(overview.expiringPoints) }}</dd></div>
      <div class="stat"><dt>最近到期</dt><dd data-testid="points-next-expiry">{{ formatDateTime(overview.nextExpiryAt, '—') }}</dd></div>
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
      <RouterLink v-if="redeemedOrder" :to="`/orders/${redeemedOrder}`" class="feedback-link">查看配送订单 ›</RouterLink>
    </p>

    <PointsEntryList
      v-if="tab === 'entries'"
      v-model:type="entryType"
      :items="entries"
      :loading="entryLoading"
      :error="entryError"
      :page="entryPage"
      :total-pages="entryTotalPages"
      @filter-change="loadEntries(1)"
      @prev="loadEntries(entryPage - 1)"
      @next="loadEntries(entryPage + 1)"
    />
    <PointsLotList v-else-if="tab === 'lots'" :lots="lots" :error="lotsError" />
    <template v-else-if="tab === 'mall'">
      <section class="delivery">
        <div class="delivery-head">
          <strong>兑换收货信息</strong>
          <small>已自动同步账号资料，可按需修改</small>
        </div>
        <div class="delivery-grid">
          <label class="delivery-field">
            <span>收货人</span>
            <input v-model.trim="delivery.recipientName" maxlength="50" placeholder="收货人" aria-label="收货人" />
          </label>
          <label class="delivery-field">
            <span>手机号码</span>
            <input v-model.trim="delivery.recipientPhone" maxlength="11" type="tel" placeholder="11 位手机号" aria-label="手机号码" />
          </label>
          <label class="delivery-field full">
            <span>配送地址</span>
            <input v-model.trim="delivery.deliveryAddress" maxlength="255" placeholder="详细配送地址" aria-label="详细配送地址" />
          </label>
        </div>
        <small class="delivery-note">商品使用积分兑换，配送费按单从钱包本金支付。兑换订单及评价不再奖励积分。</small>
      </section>
      <PointsMall
        :items="mall"
        :loading="mallLoading"
        :error="mallError"
        :redeeming="redeeming"
        @redeem="redeem"
      />
      <nav v-if="mallPages > 1" class="pager">
        <button class="pager-btn" :disabled="mallPage <= 1 || mallLoading" @click="loadMall(mallPage - 1)">上一页</button>
        <span class="pager-num num">{{ mallPage }} / {{ mallPages }}</span>
        <button class="pager-btn" :disabled="mallPage >= mallPages || mallLoading" @click="loadMall(mallPage + 1)">下一页</button>
      </nav>
    </template>
    <template v-else>
      <PointsRedemptionList :items="redemptions" :error="redemptionError" />
      <nav v-if="historyPages > 1" class="pager">
        <button class="pager-btn" :disabled="historyPage <= 1" @click="loadRedemptions(historyPage - 1)">上一页</button>
        <span class="pager-num num">{{ historyPage }} / {{ historyPages }}</span>
        <button class="pager-btn" :disabled="historyPage >= historyPages" @click="loadRedemptions(historyPage + 1)">下一页</button>
      </nav>
    </template>
  </section>
</template>

<style scoped>
.delivery {
  display: flex;
  flex-direction: column;
  gap: 0.7rem;
  background: #ffffff;
  border: 1px solid var(--border-soft);
  padding: 1.1rem 1.25rem;
  border-radius: 16px;
  box-shadow: var(--shadow-card);
}
.delivery-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 0.5rem;
  flex-wrap: wrap;
}
.delivery-head small {
  color: var(--text-muted);
  font-size: 0.78rem;
}
.delivery-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.65rem;
}
.delivery-field {
  display: flex;
  flex-direction: column;
  gap: 0.28rem;
  font-size: 0.78rem;
  color: var(--text-secondary);
}
.delivery-field.full {
  grid-column: 1 / -1;
}
.delivery input {
  padding: 0.56rem 0.75rem;
  border: 1px solid #e2e6ed;
  border-radius: 10px;
  font-size: 0.88rem;
  min-width: 0;
}
.delivery input:focus {
  outline: none;
  border-color: var(--brand-primary);
  box-shadow: 0 0 0 3px rgba(255, 85, 0, 0.12);
}
.delivery-note {
  color: var(--text-muted);
  font-size: 0.78rem;
}
.pager {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 0.65rem;
}
.pager-btn {
  border: 1px solid #e2e6ed;
  background: #ffffff;
  color: var(--text-primary);
  border-radius: 999px;
  padding: 0.4rem 0.95rem;
  font-size: 0.84rem;
  font-weight: 600;
  cursor: pointer;
}
.pager-btn:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}
.pager-num {
  font-size: 0.84rem;
  color: var(--text-secondary);
}
.points-page {
  max-width: 52rem;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 1rem;
}
.points-head {
  position: relative;
  overflow: hidden;
  background: linear-gradient(135deg, #2b1d0e 0%, #6b3b09 48%, #e67e00 100%);
  color: #fff;
  border-radius: 20px;
  padding: 1.45rem 1.6rem;
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 1rem;
  flex-wrap: wrap;
  box-shadow: 0 12px 28px rgba(180, 95, 0, 0.22);
}
.points-head::after {
  content: '';
  position: absolute;
  right: -3rem;
  top: -3rem;
  width: 12rem;
  height: 12rem;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(255, 224, 102, 0.32) 0%, rgba(255, 224, 102, 0) 70%);
  pointer-events: none;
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
  grid-template-columns: repeat(2, minmax(0, 1fr));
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
