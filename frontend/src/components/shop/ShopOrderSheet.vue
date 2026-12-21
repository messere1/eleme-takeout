<script setup>
// 点单页底部订单确认面板：只负责表单展示与交互，校验与下单项由父页面/领域层负责。
import { formatMoney } from '@/utils/format'

defineProps({
  items: { type: Array, default: () => [] },
  total: { type: [Number, String], default: 0 },
  blockedReason: { type: String, default: '' },
  canCheckout: { type: Boolean, default: false },
  ordering: { type: Boolean, default: false },
})

const emit = defineEmits(['close', 'submit'])

const recipient = defineModel('recipient', { type: String, default: '' })
const contact = defineModel('contact', { type: String, default: '' })
const address = defineModel('address', { type: String, default: '' })
</script>

<template>
  <div id="shop-cart-sheet" class="shop-sheet">
    <header class="sheet-head">
      <h3>订单信息</h3>
      <button class="sheet-close" @click="emit('close')">收起 ▲</button>
    </header>
    <ul class="sheet-items">
      <li v-for="item in items" :key="item.id" :data-testid="`shop-sheet-item-${item.id}`">
        <span>{{ item.productName }} × {{ item.quantity }}</span>
        <strong>¥{{ formatMoney(item.subtotal) }}</strong>
      </li>
    </ul>
    <div class="field">
      <label>收货人</label>
      <el-input v-model="recipient" placeholder="收货人" maxlength="30" />
    </div>
    <div class="field">
      <label>联系电话</label>
      <el-input v-model="contact" placeholder="联系电话" maxlength="20" />
    </div>
    <div class="field">
      <label>收货地址</label>
      <el-input v-model="address" placeholder="收货地址" maxlength="255" />
    </div>
    <div class="sheet-total">合计 <strong>¥{{ formatMoney(total) }}</strong></div>
    <p
      v-if="blockedReason"
      data-testid="shop-checkout-hint"
      class="shop-checkout-hint"
    >{{ blockedReason }}</p>
    <button data-testid="shop-checkout" class="checkout-btn" :disabled="!canCheckout" @click="emit('submit')">
      {{ ordering ? '提交中…' : '提交订单' }}
    </button>
  </div>
</template>

<style scoped>
.shop-sheet {
  position: fixed;
  left: 50%;
  transform: translateX(-50%);
  bottom: var(--tabbar-height);
  box-sizing: border-box;
  width: min(100%, 48rem);
  max-height: min(68vh, 34rem);
  max-height: min(68dvh, 34rem);
  overflow-y: auto;
  -webkit-overflow-scrolling: touch;
  background: #ffffff;
  border-radius: 20px 20px 0 0;
  padding: 1.1rem 1.25rem calc(1.2rem + env(safe-area-inset-bottom, 0px));
  box-shadow: 0 -10px 30px rgba(15, 23, 42, 0.16);
  z-index: 26;
  display: flex;
  flex-direction: column;
  gap: 0.72rem;
}
.shop-sheet .sheet-head { display: flex; justify-content: space-between; align-items: center; }
.shop-sheet .sheet-head h3 { margin: 0; font-size: 1.02rem; }
.shop-sheet .sheet-close { border: none; background: transparent; color: #ff5500; font-weight: 600; cursor: pointer; }
.shop-sheet .sheet-items { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 0.4rem; }
.shop-sheet .sheet-items li { display: flex; justify-content: space-between; font-size: 0.92rem; }
.shop-sheet .sheet-items li strong { color: #ff3b00; }
.shop-sheet .field { display: flex; flex-direction: column; gap: 0.35rem; }
.shop-sheet .field label { font-size: 0.84rem; color: var(--text-secondary); }
.shop-sheet .sheet-total { display: flex; justify-content: space-between; border-top: 1px dashed #eceef2; padding-top: 0.65rem; font-weight: 600; }
.shop-sheet .sheet-total strong { color: #ff3b00; font-size: 1.1rem; }
.shop-checkout-hint { margin: 0; color: #e64500; font-size: 0.84rem; }
.shop-sheet .checkout-btn {
  border: none;
  background: var(--brand-gradient);
  color: #ffffff;
  font-weight: 700;
  font-size: 0.95rem;
  border-radius: 999px;
  padding: 0.72rem 0;
  cursor: pointer;
}
.shop-sheet .checkout-btn:disabled {
  background: #e5e7eb;
  color: #9ca3af;
  cursor: not-allowed;
}
</style>
