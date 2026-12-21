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
    <strong>{{ admin ? '全平台' : '本店' }}积分商城累计结算</strong>
    <button type="button" :disabled="busy" @click="refresh">刷新结算</button>
    <p v-if="totals">
      兑换 {{ totals.orderCount }} 单 · 消耗 {{ totals.usedPoints }} 分 · 冲回 {{ totals.reversedPoints }} 分
      · 平台净支出 ¥{{ totals.platformNet }} · 配送费净额 ¥{{ totals.deliveryNet }} · 仍冻结 ¥{{ totals.frozen }}
    </p>
    <form v-if="!admin" @submit.prevent="saveFee">
      <label>兑换配送费（元/单）<input v-model.trim="fee" :disabled="busy" inputmode="decimal" /></label>
      <button :disabled="busy">保存配送费</button>
    </form>
    <small role="status">{{ message }}</small>
  </section>
</template>

<style scoped>
.settlement { padding: 16px; background: white; border-radius: 12px; margin-block: 12px; line-height: 1.8; font-size: 14px; }
button, input { padding: 6px 10px; border: 1px solid #ddd; border-radius: 8px; margin-left: 8px; }
input { width: 95px; }
button { cursor: pointer; color: #994014; background: #fff1e7; }
</style>
