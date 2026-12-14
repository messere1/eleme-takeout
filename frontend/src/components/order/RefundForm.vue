<script setup>
// 订单详情内的退款申请表单：只负责输入与展示，校验/提交由领域规则与父页面负责。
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
    <h3>申请退款</h3>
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
      placeholder="退款原因"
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
    >{{ submitting ? '提交中…' : '提交退款申请' }}</button>
    <p v-if="hint" data-testid="refund-hint" class="refund-hint">{{ hint }}</p>
    <p v-if="message">{{ message }}</p>
  </section>
</template>

<style scoped>
.refund-box {
  border-top: 1px dashed #eee;
  padding-top: 1rem;
  display: grid;
  gap: 0.6rem;
}
.refund-box h3 {
  margin: 0;
}
.refund-box button {
  border: 0;
  border-radius: 999px;
  padding: 0.5rem;
  background: var(--brand-gradient);
}
.refund-box button:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
.refund-box p {
  margin: 0;
  font-size: 0.85rem;
}
.refund-hint {
  color: #e34d1c;
}
</style>
