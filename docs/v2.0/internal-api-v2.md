# V2.0 模块内部契约

> 2026-12-19 积分变更见[后端联调说明](points-backend.md)。本轮只做订单抵扣，商城为历史规划。确认收货后异步发放，退款按历史实际优惠扣回，停止新增待冲抵积分。V2 结算接口仍待对接。

积分相关入口已实现，订单、钱包与结算部分仍为设计提案。接口通过构造器注入，同步写操作参与调用方事务。内部动作不直接映射成浏览器可调用的 HTTP 接口。

## 1. 端口与调用方

| 调用方 → 提供方 | 建议签名 | 输入、结果与约束 |
|---|---|---|
| 注册或迁移 → 钱包 | WalletId ensureWallet(Owner owner) | owner 包含角色和主体 ID，重复调用返回原钱包，HTTP 查询不触发开户 |
| 结算 → 订单 | OrderSnapshot lockForSettlement(long orderId, Actor actor) | 在校验角色后锁定订单，返回归属、模式、状态、冻结关联和支付截止，不能绕过店铺授权 |
| 报价 → 积分 | Discount previewDiscount(long userId, BigDecimal amount, long points) | 传顾客、订单总额和积分数，返回积分数、抵扣额、规则版本，不预扣 |
| 结算 → 积分 | long spend(long userId, String business, BigDecimal amount, Discount expected) | 业务号为 pay:订单号，按到期及 ID 顺序扣减，返回流水 ID，无抵扣为 0 |
| 支付 → 钱包 | PaymentSplit payAndFreeze(PaymentCommand command) | 顾客、商家、订单号、实付额和报价号，返回本金、奖励、授信构成、冻结号、流水号 |
| 确认 → 钱包 | ReleaseReceipt release(OrderRef order) | 只释放该单未退的冻结额，已结算不可再释放 |
| 退款 → 钱包 | RefundSplit reversePayment(RefundCommand command) | 传申请号、支付快照和累计批准额，按原来源退回，商家余额不足不得先批准 |
| 退款 → 积分 | Adjustment adjustForRefund(RefundContext context) | PointRefundService 调用后返回本次净退款、实际返还及撤销积分、扣回金额和关联补差。钱包与积分同事务，详见联调说明 |
| 订单等 → 事件 | PointRewardService.append(userId, orderId, originalPaid, completedAt) | 在原事务写入待处理事件，返回事件号，不同步执行奖励 |
| 消费者 → 积分 | PointRewardService.process(orderId) | 按完成时规则计算原奖励，扣除累计应撤销数。重复消费无副作用 |
| 提现任务 → 模拟通道 | ChannelResult query(ChannelRef ref) | 使用同一通道业务号，结果未知保持 PENDING，不重复发起资金请求 |
| 告警任务 → 通知通道 | DeliveryResult send(AlertNotice notice) | 输入脱敏指标和事件号，返回投递状态，可重试失败与配置错误分开保存 |

Actor 来源为服务端已认证身份，禁止信任客户端提交的角色或操作人。业务号由上游生成并稳定复用。金额使用 BigDecimal，积分使用整数，业务时刻用 Instant。各端口只返回必要快照，不向调用方暴露 Mapper 或可随意改写的余额实体。

## 2. 事务与失败语义

- 统一顺序建议为幂等占位 → 订单 → 退款单 → 钱包按 ID 升序 → 相关冻结或债务 → 商城商品 → 积分账户 → 批次按到期和 ID 排序。跳过无关资源。查询报价不持有长期锁，消费者不得反向获取订单锁。
- 同一调用者、方法、实际目标和键下，先核对请求摘要。同参成功重放首次结果，异参返回 IDEMPOTENCY_CONFLICT，处理中返回 REQUEST_IN_PROGRESS。唯一索引与无等待锁策略需在 PostgreSQL 验证。成功结果与业务写入同事务。换键仍要检查订单、申请和事件来源的唯一性。
- 支付由结算服务开启事务，先按顺序锁资源，复核报价后执行钱包和积分操作。过期报价、余额不足、批次失效及条件更新失败回滚全部写入。重试须重跑整个事务。严禁对其中单项扣款独立提交。
- 退款资金不足时不提交 APPROVED。回滚资金操作后，在受保护的待处理状态上记录原因，条件更新避免覆盖另一审批者的终态。提现通道调用在冻结事务提交后执行，回调与对账共用终态条件更新。
- 失败统一映射 [HTTP 契约 §2](api-v2.0.md) 的业务错误码和 traceId。日志不含请求体。统计、通知和重试不参与资金事务。

## 3. 事件样例与重放

```json
{
  "eventId": "evt_60",
  "eventType": "ORDER_COMPLETED",
  "businessId": "60",
  "userId": 7,
  "occurredAt": "2026-12-15T04:00:00Z",
  "eligiblePaidAmount": "17.50"
}
```

评论和活动使用 REVIEW_PUBLISHED、CAMPAIGN_COMPLETED，不传订单实付。businessId 应唯一标识一次奖励资格，例如活动参与完成记录，不能只用全平台共享的活动编号。

1. 订单确认、解冻和事件写入同一事务。投递任务短事务领取到期事件、设置租约，处理进程退出后可重新领取。
2. 消费时按相同锁序核对来源、已批准退款与历史发放，按 occurredAt 匹配规则、计算到期时间。事件状态、流水、批次和提前退款调整同事务。重复消费返回既有结果。
3. 与消费同事务标记完成。确认丢失时再次消费也不重复记账。失败保留尝试次数、下次处理时间和脱敏原因，超过上限转人工核查。事件延迟到积分到期后不得增加可用量。
4. 测试分别覆盖先发后退、先退后发、同一来源换事件 ID、提交后进程退出和跨规则版本延迟消费，最终净额应相同。

## 评论发布与奖励

review 包独立处理评价。ReviewService.publish 写入评价及待发状态，事务提交后 ReviewRewardTask 调用 ReviewService.reward。锁定待发评价，使用 review:评论ID、REVIEW_PUBLISHED 和发布时间调用 PointService.grant，发分和标记 DONE 在同一事务内提交。无需钱包或订单完成事件。
