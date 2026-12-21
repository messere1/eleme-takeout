<script setup>
import { ref, nextTick, computed } from 'vue'
import { get, patch, describeError } from '@/api/v2/client'

const props = defineProps({ product: { type: Object, required: true } })
const path = () => `/merchant/points/products/${props.product.id}`
const current = ref(null)
const busy = ref(false)
const message = ref('')
const price = ref(null)

const emit = defineEmits(['repriced'])
const pending = ref(null)
const field = ref(null)
const maximum = computed(() => pending.value ?? Math.round(Number(current.value?.price ?? props.product.price) * 100))

async function reprice(retail, auto) {
  await edit()
  if (!current.value) return
  if (!current.value.enabled || Number(current.value.price) !== Number(props.product.price)) {
    current.value = null
    message.value = '商品已变更，请刷新后重新定价'
    return
  }
  pending.value = Math.round(retail * 100)
  if (auto) return save(true, true)
  await nextTick()
  field.value?.scrollIntoView?.({ block: 'center' })
  field.value?.select()
}
defineExpose({ reprice })

async function edit() {
  pending.value = null
  current.value = null
  busy.value = true
  message.value = ''
  try {
    current.value = await get(path())
    price.value = current.value.pointsPrice ?? Math.round(Number(props.product.price) * 100)
  } catch (e) {
    message.value = describeError(e)
  } finally {
    busy.value = false
  }
}

async function save(enabled, proportional = false) {
  busy.value = true
  try {
    const data = await patch(path(), {
      enabled, expectedVersion: current.value.version,
      ...(pending.value ? { newPriceCents: pending.value, proportional } : {}),
      ...(enabled && !proportional ? { pointsPrice: price.value } : {}),
    })
    if (pending.value) emit('repriced', Number(data.price))
    message.value = data.enabled ? `已上架 · ${data.pointsPrice} 积分` : '已退出积分商城'
    current.value = null
  } catch (e) {
    message.value = describeError(e)
    current.value = null
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <div class="points-config">
    <button type="button" :disabled="busy" @click="edit">积分商城设置</button>
    <span v-if="message" role="status">{{ message }}</span>
    <template v-if="current">
      <span>{{ current.enabled ? '已参与' : '未参与' }} · 每 100 积分结算 1 元，不得超过原价</span>
      <strong v-if="pending">新售价 ¥{{ (pending / 100).toFixed(2) }}，最多 {{ maximum }} 积分，保存后同步改价</strong>
      <input ref="field" :max="maximum" v-model.number="price" type="number" min="1" aria-label="兑换积分单价" />
      <button type="button" :disabled="busy || !Number.isSafeInteger(price) || price < 1 || price > maximum" @click="save(true)">保存并上架</button>
      <button v-if="current.enabled && !pending" type="button" :disabled="busy" @click="save(false)">退出商城</button>
      <button type="button" :disabled="busy" @click="current = null">取消</button>
    </template>
  </div>
</template>

<style scoped>
.points-config { display: flex; align-items: center; flex-wrap: wrap; gap: 8px; font-size: 13px; }
input { width: 96px; padding: 6px; border: 1px solid #ddd; border-radius: 6px; }
button { border-radius: 8px; padding: 6px 10px; color: #994014; background: #fff1e7; cursor: pointer; }
</style>
