<script setup>
import { onMounted, ref } from 'vue'
import { get, patch, describeError } from '@/api/v2/client'

const props = defineProps({ admin: Boolean })
const totals = ref(null)
const fee = ref('')
const message = ref('')
const busy = ref(false)

async function refresh() {
  busy.value = true
  message.value = ''
  try {
    totals.value = await get(props.admin ? '/admin/points/settlements' : '/merchant/points/settlements')
    if (!props.admin) {
      const data = await get('/merchant/points/delivery')
      fee.value = (data.deliveryFeeCents / 100).toFixed(2)
    }
  } catch (error) {
    message.value = describeError(error)
  } finally {
    busy.value = false
  }
}

async function saveFee() {
  if (!/^\d{1,8}(\.\d{1,2})?$/.test(fee.value)) {
    message.value = '请输入非负金额，最多两位小数'
    return
  }
  busy.value = true
  try {
    const data = await patch('/merchant/points/delivery', { deliveryFeeCents: Math.round(Number(fee.value) * 100) })
    fee.value = (data.deliveryFeeCents / 100).toFixed(2)
    message.value = '已保存，新兑换订单按此收费'
  } catch (error) {
    message.value = describeError(error)
  } finally {
    busy.value = false
  }
}
onMounted(refresh)
</script>

<template>
  <section class="settlement">
    <div class="settle-head">
      <div>
        <strong>{{ admin ? '全平台' : '本店' }}积分商城累计结算</strong>
        <span class="settle-sub">积分兑换订单的平台补贴与配送费核算</span>
      </div>
      <button type="button" class="refresh-btn" :disabled="busy" @click="refresh">
        {{ busy ? '刷新中…' : '刷新结算' }}
      </button>
    </div>

    <div v-if="totals" class="settle-kpis">
      <div class="kpi-tile">
        <span>兑换单数</span>
        <strong class="num">{{ totals.orderCount }} <small>单</small></strong>
      </div>
      <div class="kpi-tile">
        <span>消耗积分</span>
        <strong class="num">{{ totals.usedPoints }} <small>分</small></strong>
      </div>
      <div class="kpi-tile">
        <span>冲回积分</span>
        <strong class="num">{{ totals.reversedPoints }} <small>分</small></strong>
      </div>
      <div class="kpi-tile accent">
        <span>平台净支出</span>
        <strong class="num">¥{{ totals.platformNet }}</strong>
      </div>
      <div class="kpi-tile">
        <span>配送费净额</span>
        <strong class="num">¥{{ totals.deliveryNet }}</strong>
      </div>
      <div class="kpi-tile">
        <span>仍冻结金额</span>
        <strong class="num">¥{{ totals.frozen }}</strong>
      </div>
    </div>

    <form v-if="!admin" class="fee-form" @submit.prevent="saveFee">
      <label class="fee-label">
        <span>兑换配送费（元/单）</span>
        <input v-model.trim="fee" :disabled="busy" inputmode="decimal" placeholder="0.00" />
      </label>
      <button class="save-fee-btn" :disabled="busy">保存配送费</button>
    </form>
    <small v-if="message" role="status" class="settle-msg">{{ message }}</small>
  </section>
</template>

<style scoped>
.settlement {
  padding: 1.15rem 1.3rem;
  background: #ffffff;
  border: 1px solid var(--border-soft);
  border-radius: 16px;
  box-shadow: var(--shadow-card);
  margin-block: 0.25rem;
  display: flex;
  flex-direction: column;
  gap: 0.85rem;
}
.settle-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  flex-wrap: wrap;
}
.settle-head strong {
  display: block;
  font-size: 1rem;
  color: var(--text-primary);
}
.settle-sub {
  font-size: 0.78rem;
  color: var(--text-muted);
}
.refresh-btn {
  border: 1px solid #e2e6ed;
  background: #f8f9fb;
  color: var(--text-secondary);
  border-radius: 999px;
  padding: 0.34rem 0.85rem;
  font-size: 0.8rem;
  font-weight: 600;
  cursor: pointer;
}
.refresh-btn:hover:not(:disabled) {
  border-color: #ffaa78;
  color: var(--brand-primary-deep);
  background: #fff6f0;
}
.settle-kpis {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 0.6rem;
}
.kpi-tile {
  padding: 0.7rem 0.85rem;
  border-radius: 12px;
  background: var(--surface-subtle);
  border: 1px solid var(--border-line);
}
.kpi-tile.accent {
  background: #fff7f2;
  border-color: #ffe0cc;
}
.kpi-tile span {
  display: block;
  font-size: 0.75rem;
  color: var(--text-muted);
}
.kpi-tile strong {
  display: block;
  margin-top: 0.22rem;
  font-size: 1.12rem;
  color: var(--text-primary);
}
.kpi-tile.accent strong {
  color: var(--brand-primary);
}
.kpi-tile small {
  font-size: 0.74rem;
  font-weight: 400;
  color: var(--text-muted);
}
.fee-form {
  display: flex;
  align-items: center;
  gap: 0.65rem;
  flex-wrap: wrap;
  padding-top: 0.65rem;
  border-top: 1px dashed var(--border-line);
}
.fee-label {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  font-size: 0.85rem;
  color: var(--text-secondary);
}
.fee-label input {
  width: 6.5rem;
  padding: 0.44rem 0.65rem;
  border: 1px solid #dfe4ec;
  border-radius: 10px;
  font-family: var(--font-num);
  font-weight: 600;
}
.save-fee-btn {
  border: none;
  border-radius: 999px;
  padding: 0.46rem 1.05rem;
  background: var(--brand-gradient);
  color: #ffffff;
  font-size: 0.84rem;
  font-weight: 600;
  cursor: pointer;
}
.save-fee-btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
.settle-msg {
  font-size: 0.82rem;
  color: #b54500;
}
@media (max-width: 600px) {
  .settle-kpis {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
