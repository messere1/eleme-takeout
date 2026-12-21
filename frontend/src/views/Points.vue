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
const issuedCoupon = ref(false)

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

async function redeem({ item, quantity }) {
  if (!canRedeemItem(item, redeeming.value)) return
  redeeming.value = item.itemId
  message.value = ''
  try {
    const data = await postRedemption({ itemId: item.itemId, quantity })
    issuedCoupon.value = Boolean(data.coupon)
    message.value = `已兑换「${data.itemName || item.name}」×${data.quantity}，消耗 ${formatInteger(data.usedPoints)} 积分`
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
        <p v-if="overview" data-testid="points-available" class="points-available">{{ formatInteger(overview.availablePoints) }}</p>
        <p v-else class="points-available">—</p>
        <p class="balance-tip">可用积分 · 100 积分 ≈ ¥1（以结算报价为准）</p>
      </div>
      <span v-if="overview" class="expiring" data-testid="points-expiring">{{ expiringHint }}</span>
    </header>

    <p v-if="overviewError" class="error-box" data-testid="points-error">{{ overviewError }}</p>

    <dl v-if="overview" class="stat-grid">
      <div class="stat"><dt>待冲抵</dt><dd data-testid="points-pending">{{ formatInteger(overview.pendingOffsetPoints) }}</dd></div>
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
      <RouterLink v-if="issuedCoupon" to="/coupons" class="feedback-link" data-testid="points-goto-coupons">查看红包 ›</RouterLink>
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
    <PointsMall
      v-else-if="tab === 'mall'"
      :items="mall"
      :loading="mallLoading"
      :error="mallError"
      :redeeming="redeeming"
      @redeem="redeem"
    />
    <PointsRedemptionList v-else :items="redemptions" :error="redemptionError" />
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
