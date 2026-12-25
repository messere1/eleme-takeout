<script setup>
// 商家信息页签：店铺档案与配送服务说明。
import { formatClock } from '@/utils/format'

defineProps({
  shop: { type: Object, required: true },
  shopMeta: { type: Object, required: true },
})
</script>

<template>
  <div class="shop-info-panel">
    <div class="info-row">
      <span>门店名称</span>
      <strong>{{ shop.shopName }}</strong>
    </div>
    <div class="info-row">
      <span>门店地址</span>
      <strong>{{ shop.shopAddress || '天津大学北洋园校区' }}</strong>
    </div>
    <div class="info-row">
      <span>营业时间</span>
      <strong>{{ shop.openingTime && shop.closingTime ? `${formatClock(shop.openingTime)}–${formatClock(shop.closingTime)}` : '全天营业' }}</strong>
    </div>
    <div class="info-row">
      <span>配送服务</span>
      <strong>{{ shopMeta.deliveryTag }} · 约 {{ shopMeta.deliveryMins }} 分钟送达</strong>
    </div>
    <div class="info-row">
      <span>门店公告</span>
      <strong>{{ shop.notice || '现点现做，感谢支持' }}</strong>
    </div>
    <div class="info-row">
      <span>服务说明</span>
      <strong>支持在线支付、积分抵扣与订单售后退款</strong>
    </div>
  </div>
</template>

<style scoped>
.shop-info-panel {
  display: flex;
  flex-direction: column;
  gap: 0.65rem;
  padding: 0.75rem 0.25rem;
}
.info-row {
  display: flex;
  justify-content: space-between;
  gap: 1rem;
  padding: 0.7rem 0.9rem;
  background: #f8f9fb;
  border-radius: 12px;
  font-size: 0.88rem;
}
.info-row span {
  color: var(--text-muted);
  flex-shrink: 0;
}
.info-row strong {
  color: var(--text-primary);
  text-align: right;
}
</style>
