<script setup>
// 钱包操作结果卡片：按操作类型展示不同的结果字段。
import { formatMoney } from '@/utils/format'
import { walletTxnStatusText } from '@/domain/wallet'

defineProps({
  panel: { type: String, required: true },
  result: { type: Object, required: true },
  title: { type: String, default: '' },
})
</script>

<template>
  <section class="result" data-testid="wallet-result">
    <h3>{{ title }}</h3>
    <dl>
      <template v-if="panel === 'recharge'">
        <dt>充值金额</dt><dd>¥{{ formatMoney(result.amount) }}</dd>
        <dt>返利金额</dt><dd data-testid="result-bonus">¥{{ formatMoney(result.bonusAmount) }}</dd>
        <dt>实际入账</dt><dd>¥{{ formatMoney(result.creditedAmount) }}</dd>
        <dt>规则版本</dt><dd>v{{ result.ruleVersion }}</dd>
      </template>
      <template v-else-if="panel === 'withdraw'">
        <dt>申请金额</dt><dd>¥{{ formatMoney(result.amount) }}</dd>
        <dt>手续费</dt><dd>¥{{ formatMoney(result.feeAmount) }}</dd>
        <dt>奖励扣回</dt><dd>¥{{ formatMoney(result.bonusDeducted) }}</dd>
        <dt>到账净额</dt><dd data-testid="result-net">¥{{ formatMoney(result.netAmount) }}</dd>
        <dt>状态</dt><dd>{{ walletTxnStatusText(result.status) }}</dd>
      </template>
      <template v-else-if="panel === 'repay'">
        <dt>冲抵利息</dt><dd>¥{{ formatMoney(result.interestPaid) }}</dd>
        <dt>偿还本金</dt><dd>¥{{ formatMoney(result.principalPaid) }}</dd>
        <dt>流水号</dt><dd>{{ result.transactionId }}</dd>
      </template>
      <template v-else>
        <dt>金额</dt><dd>¥{{ formatMoney(result.amount) }}</dd>
        <dt>收款钱包</dt><dd>{{ result.toWalletId }}</dd>
        <dt>状态</dt><dd>{{ walletTxnStatusText(result.status) }}</dd>
      </template>
    </dl>
  </section>
</template>

<style scoped>
.result {
  background: #f6fff8;
  border: 1px solid #d6efdc;
  border-radius: var(--card-radius);
  padding: 1rem 1.2rem;
}
.result h3 {
  margin: 0;
  font-size: 1rem;
}
.result dl {
  display: grid;
  grid-template-columns: 7rem minmax(0, 1fr);
  gap: 0.35rem 0.8rem;
  margin: 0.6rem 0 0;
  font-size: 0.88rem;
}
.result dt {
  color: #7d8c82;
}
.result dd {
  margin: 0;
  color: #23582f;
  font-weight: 600;
  word-break: break-all;
}
</style>
