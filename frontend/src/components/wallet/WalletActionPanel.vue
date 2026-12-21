<script setup>
// 钱包资金操作面板：充值/提现/转账/还款共用同一表单，标题由策略表决定。
import { computed } from 'vue'
import { WALLET_PANEL_CONFIG } from '@/domain/wallet'

const props = defineProps({
  panel: { type: String, required: true },
  submitting: { type: Boolean, default: false },
  formError: { type: String, default: '' },
  fieldErrors: { type: Object, default: () => ({}) },
  canSubmit: { type: Boolean, default: false },
})

const emit = defineEmits(['close', 'submit'])

const amount = defineModel('amount', { type: String, default: '' })
const walletId = defineModel('walletId', { type: String, default: '' })

const config = computed(() => WALLET_PANEL_CONFIG[props.panel] || { title: '' })
const QUICK_AMOUNTS = ['50', '100', '200', '500']
</script>

<template>
  <form class="panel" data-testid="wallet-panel" @submit.prevent="emit('submit')">
    <h3>{{ config.title }}</h3>

    <label class="field">
      <span>金额（元）</span>
      <input
        v-model="amount"
        data-testid="wallet-amount"
        inputmode="decimal"
        autocomplete="off"
        placeholder="如 100.00"
      />
      <small v-if="fieldErrors.amount" class="field-error">{{ fieldErrors.amount }}</small>
    </label>
    <div class="chips">
      <button v-for="v in QUICK_AMOUNTS" :key="v" type="button" class="chip" @click="amount = v">{{ v }}</button>
    </div>

    <label v-if="panel === 'transfer'" class="field">
      <span>收款钱包 ID</span>
      <input v-model="walletId" data-testid="wallet-recipient" inputmode="numeric" placeholder="如 1002" />
      <small v-if="fieldErrors.recipientWalletId" class="field-error">{{ fieldErrors.recipientWalletId }}</small>
    </label>

    <p v-if="panel === 'withdraw'" class="hint">手续费与奖励扣回以受理结果为准，净额 = 申请额 − 手续费 − 已消费奖励扣回。</p>
    <p v-if="panel === 'recharge'" class="hint">模拟通道：充值达到门槛时一次性发放固定奖励。</p>

    <p v-if="formError" class="form-error" data-testid="wallet-form-error">{{ formError }}</p>

    <div class="panel-actions">
      <button type="button" class="ghost" @click="emit('close')">取消</button>
      <button type="submit" class="primary" :disabled="!canSubmit" data-testid="wallet-submit">
        {{ submitting ? '提交中…' : `${config.title}确认` }}
      </button>
    </div>
  </form>
</template>

<style scoped>
.panel {
  background: #fff;
  border-radius: var(--card-radius);
  padding: 1rem 1.2rem;
  display: flex;
  flex-direction: column;
  gap: 0.7rem;
  box-shadow: 0 6px 24px rgba(0, 0, 0, 0.06);
}
.panel h3 {
  margin: 0;
  font-size: 1rem;
}
.field {
  display: flex;
  flex-direction: column;
  gap: 0.3rem;
  font-size: 0.85rem;
  color: #666;
}
.field input {
  border: 1px solid #eee;
  border-radius: 10px;
  padding: 0.55rem 0.7rem;
  font: inherit;
  color: #333;
  background: #fff;
}
.field-error {
  color: #d4380d;
}
.chips {
  display: flex;
  gap: 0.4rem;
  flex-wrap: wrap;
}
.chip {
  border: 1px solid #ffd9c2;
  background: #fff6f0;
  color: #ff5000;
  border-radius: 999px;
  padding: 0.25rem 0.8rem;
  cursor: pointer;
  font-size: 0.82rem;
}
.hint {
  margin: 0;
  font-size: 0.8rem;
  color: #a07a55;
}
.form-error {
  margin: 0;
  color: #d4380d;
  font-size: 0.85rem;
}
.panel-actions {
  display: flex;
  justify-content: flex-end;
  gap: 0.6rem;
}
.panel-actions button {
  border-radius: 999px;
  padding: 0.5rem 1.4rem;
  font-weight: 700;
  cursor: pointer;
  border: none;
}
.primary {
  background: var(--brand-gradient);
  color: #fff;
}
.primary:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
.ghost {
  background: #f5f5f5;
  color: #666;
}
</style>
