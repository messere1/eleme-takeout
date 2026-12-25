<script setup>
defineProps({
  canSubmit: { type: Boolean, default: false },
  submitting: { type: Boolean, default: false },
  hint: { type: String, default: '' },
  message: { type: String, default: '' },
})

const emit = defineEmits(['submit'])

const amount = defineModel('amount', { type: String, default: '' })
const reason = defineModel('reason', { type: String, default: '' })
const evidence = defineModel('evidence', { type: String, default: '' })
</script>

<template>
  <section class="refund-box">
    <div class="refund-head">
      <h3>申请退款</h3>
      <span class="refund-sub">提交后将由商家或平台审核处理</span>
    </div>
    <el-input
      v-model="amount"
      type="text"
      inputmode="decimal"
      data-testid="refund-amount"
      placeholder="退款金额，最多两位小数"
    />
    <el-input
      v-model="reason"
      maxlength="255"
      data-testid="refund-reason"
      placeholder="请填写退款原因"
    />
    <el-input
      v-model="evidence"
      type="textarea"
      :rows="2"
      maxlength="765"
      data-testid="refund-evidence"
      placeholder="证据图片 URL，每行一个，最多 3 个（可留空）"
    />
    <button
      :disabled="!canSubmit"
      data-testid="refund-submit"
      @click="emit('submit')"
    >
      {{ submitting ? '提交中…' : '提交退款申请' }}
    </button>
    <p v-if="hint" data-testid="refund-hint" class="refund-hint">{{ hint }}</p>
    <p v-if="message" class="refund-msg" :class="{ ok: message.includes('已提交') }">{{ message }}</p>
  </section>
</template>

<style scoped>
.refund-box {
  border-top: 1px dashed var(--border-line);
  padding-top: 1.05rem;
  display: grid;
  gap: 0.65rem;
}
.refund-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 0.5rem;
  flex-wrap: wrap;
}
.refund-box h3 {
  margin: 0;
  font-size: 1rem;
  font-weight: 600;
}
.refund-sub {
  font-size: 0.78rem;
  color: var(--text-muted);
}
.refund-box button {
  border: 0;
  border-radius: 999px;
  padding: 0.65rem 1.2rem;
  background: var(--brand-gradient);
  color: #ffffff;
  font-weight: 600;
  font-size: 0.92rem;
  cursor: pointer;
  box-shadow: 0 4px 12px rgba(255, 85, 0, 0.2);
}
.refund-box button:hover:not(:disabled) {
  opacity: 0.94;
}
.refund-box button:disabled {
  opacity: 0.5;
  cursor: not-allowed;
  box-shadow: none;
}
.refund-box p {
  margin: 0;
  font-size: 0.84rem;
}
.refund-hint {
  color: #cf341c;
  background: #fff3f0;
  border: 1px solid #ffd5cc;
  border-radius: 9px;
  padding: 0.45rem 0.7rem;
}
.refund-msg {
  color: #cf341c;
  background: #fff3f0;
  border: 1px solid #ffd5cc;
  border-radius: 9px;
  padding: 0.5rem 0.75rem;
  font-weight: 500;
}
.refund-msg.ok {
  color: #1f7a3e;
  background: #edf9f0;
  border-color: #bfe8ca;
}
</style>
