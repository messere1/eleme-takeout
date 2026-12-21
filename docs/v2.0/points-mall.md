# 积分商城联调

已有 PostgreSQL 库先执行 `database/migrations/20261221_points_mall.sql`。现有商品默认关闭兑换，商家在商品管理中设置积分价并开启后，顾客才能在积分商城看到。普通订单仍可按规则抵扣积分。

以下路径均以 `/api/v2` 开头，使用对应角色的 Bearer 令牌。列表支持 page 和 size，默认第 1 页、每页 20 条。

1. 商家调用 `GET /merchant/points/products` 或 `GET /merchant/points/products/{id}`，取得自家商品的 version。对详情地址 PATCH 提交 `{"enabled":true,"pointsPrice":850,"expectedVersion":0}`。积分单价折算后不得超过商品售价。版本冲突时刷新后再提交。关闭兑换不影响历史订单。
2. 顾客调用 `GET /points/mall/items` 或 `GET /points/mall/items/{id}`。一次兑换一种商品，可多件，共用商品库存。提交前确认店铺营业、库存、积分单价和收货信息。
3. 顾客调用 `POST /points/mall/redemptions`，必须带 Idempotency-Key。同一次请求重试复用该键，改价或更换参数后重新确认并使用新键。请求示例如下。

```json
{"itemId":12,"quantity":2,"pointsPrice":850,"recipientName":"小王","recipientPhone":"13800000000","deliveryAddress":"校园东门"}
```

成功返回 201，使用 orderId 进入原订单流程，无须再次支付。顾客可通过 `GET /points/mall/redemptions` 及 `GET /points/mall/redemptions/{orderId}` 查看本人记录，商家通过 `GET /merchant/points/orders` 查看本店记录。商品改价、库存不足或积分不足时整笔回滚。

## 结算与售后

示例扣 1700 积分，平台按 100 积分兑 1 元在商家钱包冻结 17.00 元，确认收货后解冻。缺少钱包时自动开户。顾客本金、赠金和授信均不参与支付。兑换单不另收配送费，完成及评价均不再奖励积分。

沿用订单退款流程，金额单位为元。退 3.50 元时，商家侧冲回 3.50 元，顾客退回 350 积分，剩余最多退 1350 积分。接单前全额退款恢复库存。refundStatus 为 NONE、PARTIALLY_REFUNDED 或 REFUNDED，status 为订单状态。请勿将 settlementAmount 显示为顾客现金实付。
