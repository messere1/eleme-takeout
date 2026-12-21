# 积分商城联调

已有 PostgreSQL 库按[迁移顺序](../../database/README.md)依次执行商城基础脚本和 `20261223_mall_delivery.sql`。现有商品默认关闭兑换，商家在商品管理中设置积分价并开启后，顾客才能在积分商城看到。普通订单仍可按规则抵扣积分。

以下路径均以 `/api/v2` 开头，使用对应角色的 Bearer 令牌。列表支持 page 和 size，默认第 1 页、每页 20 条。

1. 商家调用 `GET /merchant/points/products` 或 `GET /merchant/points/products/{id}`，取得自家商品的 version。对详情地址 PATCH 提交 `{"enabled":true,"pointsPrice":850,"expectedVersion":0}`。积分单价折算后不得超过商品售价。版本冲突时刷新后再提交。关闭兑换不影响历史订单。
2. 顾客调用 `GET /points/mall/items` 或 `GET /points/mall/items/{id}`。一次兑换一种商品，可多件，共用商品库存。提交前确认店铺营业、库存、积分单价、每单配送费和收货信息。
3. 顾客调用 `POST /points/mall/redemptions`，必须带 Idempotency-Key。同一次请求重试复用该键，改价或更换参数后重新确认并使用新键。请求示例如下。

```json
{"itemId":12,"quantity":2,"pointsPrice":850,"deliveryFeeCents":300,"recipientName":"小王","recipientPhone":"13800000000","deliveryAddress":"校园东门"}
```

成功返回 201，使用 orderId 进入原订单流程，无须再次支付。顾客可通过 `GET /points/mall/redemptions` 及 `GET /points/mall/redemptions/{orderId}` 查看本人记录，商家通过 `GET /merchant/points/orders` 查看本店记录。商品改价、库存不足或积分不足时整笔回滚。

## 商家改价

普通商品沿用原改价接口。同一件商品开启积分兑换后，修改售价会收到 409 `MALL_PRICE_REQUIRED`。此时数据库保留原价。页面弹窗询问是否同步按比例调整，两个选项都通过 `PATCH /merchant/points/products/{id}` 一次提交售价和积分价。

- 确定自动调整时，提交 `{"enabled":true,"expectedVersion":1,"newPriceCents":1200,"proportional":true}`。服务端按原积分价 × 新售价 ÷ 原售价四舍五入到整数，最低 1 分。例如 10 元、850 积分改成 12 元后为 1020 积分。
- 选择手动时，页面定位到该商品的积分设置框。提交示例为 `{"enabled":true,"expectedVersion":1,"newPriceCents":1200,"pointsPrice":900}`。积分单价上限为新售价的分值，即 1200。取消编辑不写入，版本冲突须刷新后重试。

## 配送费、结算与售后

商家在商品管理页通过 `GET /merchant/points/delivery` 读取店铺兑换配送费，通过 PATCH 提交 `{"deliveryFeeCents":300}`。默认 0 分，按订单收取一次，多件不累加。普通购物车订单不受影响。顾客请求未传配送费视为确认 0 分，和当前费率不符时返回 409，须重新确认。已支付订单使用下单快照。

上述兑换示例扣 1700 积分，平台按 100 积分兑 1 元出资 17 元，顾客另付 3 元配送费，仅使用钱包本金。缺少钱包时自动开户。本金不足则库存、积分、订单和扣款一起回滚。商家冻结 20 元，确认收货后解冻。兑换单完成及评价均不再奖励积分。`settlementAmount` 只表示商品结算额，订单总额包含配送费。

沿用订单退款流程，金额单位为元。累计应冲回积分为原积分 × 累计退款金额 ÷ 订单总额，向下取整。累计退款分值扣除累计冲回积分后为累计应退配送费分值，每次只退增量。示例先退 3.50 元，冲回 297 积分，退本金 0.53 元。再退 16.50 元，冲回余下 1403 积分，退本金 2.47 元。原积分已过期时不恢复可用余额，已因来源订单退款而扣回的部分按原扣回额补偿一次。接单前全额退款恢复库存。refundStatus 为 NONE、PARTIALLY_REFUNDED 或 REFUNDED，status 为订单状态。

## 统计和对账

商家商品管理页读取 `GET /merchant/points/settlements`，管理员监控页读取 `GET /admin/points/settlements`。累计统计包含兑换订单数、消耗和冲回积分、平台净出资、配送费净额及其中仍冻结的金额。净额均包含尚未解冻的部分。钱包对账核对支付金额、积分批次分配、配送费收退流水与已批准退款。发现异常仅记录告警，不自动改账。
