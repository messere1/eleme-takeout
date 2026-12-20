# 积分后端联调说明

已有库还需执行 [规则审计迁移](../../database/migrations/20261220_rule_audit.sql)。积分规则创建和开关变更会同时写入审计表，详见 [V2 接口文档](api-v2.0.md)。

当前范围为订单抵扣，不含商城。原 V2 契约中的 P04–P06、P10–P11 不在本次实现范围，旧测试清单仍包含这些场景。

## 数据库

新库执行 backend/src/main/resources/schema.sql，已有 PostgreSQL 库按顺序执行 [基础脚本](../../database/migrations/20261219_points.sql) 和 [退款扩展脚本](../../database/migrations/20261219_points_refunds.sql)。已执行基础脚本的库只需执行扩展脚本。先迁移再启动应用。脚本预置两条优先级为 0 的规则。实付每满 1 元奖励 1 分，有效期 365 天。100 分抵 1 元，最高抵扣订单金额的 20%，保留至少 0.01 元实付。积分按批次汇总，未开户时读取为 0，首次写入时开户。

## HTTP

使用原有 JWT 和 ApiResponse。顾客只能查询自己。页码从 1 开始，默认每页 20 条。

| 方法 | 路径 | 参数 |
| --- | --- | --- |
| GET | /api/v2/points/me | 可用积分、兼容字段 pendingOffsetPoints、30 天内到期积分和最近到期时间 |
| GET | /api/v2/points/me/entries | type、from、to、page、size，时间使用 ISO 8601，左闭右开 |
| GET | /api/v2/points/me/lots | page、size，历史批次按到期时间和 ID 排序 |
| GET | /api/v2/admin/point-rules | kind、channel、page、size，含历史版本 |
| POST | /api/v2/admin/point-rules | 按 API V2.0 传规则，必须传 Idempotency-Key |
| PATCH | /api/v2/admin/point-rules/{ruleId} | enabled、expectedVersion |

调整比例时新增规则，可用更高优先级覆盖默认配置。停用一个规则后仍可能匹配其他有效规则。

## 订单组调用 PointService

1. 用服务端订单金额调用 previewDiscount(userId, amount, points)。报价不锁定积分，结算方保存返回值、订单归属、金额和报价有效期。
2. 支付事务内调用 spend(userId, "pay:"+orderId, amount, discount)。传入保存的 Discount，规则变化须重新报价。外层负责订单状态、支付去重、校验报价期限和钱包操作，异常必须回滚整个事务。保留返回的消费流水 ID，0 表示无抵扣。
3. 确认收货事务内调用 `PointRewardService.append(userId, orderId, originalPaid, completedAt)`。金额取支付快照中的钱包原实付，时间使用确认收货时的 Instant，重试传原时间。订单号即事件号。不要再直接调用 grant。即使退款已发生，仍传原实付。
4. 退款审批事务调用 `PointRefundService.adjustForRefund(new PointRefundService.RefundContext(userId, orderId, refundId, paid, amount))`。三个 ID 均为正 long。paid 为原实付，amount 为本次批准原额，两者使用 BigDecimal，单位元，最多两位小数。只接受可信服务端快照。退款号全局唯一，同号同参数返回首次结果，同号异参冲突。
5. 外层先锁订单、退款单及钱包资源，再调用积分调整。对同一退款号，钱包操作和关联补差也要分别去重。退款、补差、积分、审批状态必须在同一事务提交，任一失败全部回滚。申请、驳回阶段不调用。切勿用净退款累计可退额度。

## 退款结果与前端展示

下列字段由内部 Adjustment 返回，已由 V2 钱包退款结果返回。没有新增浏览器直接调用的发分或退款入口。现有 V1 模拟支付、确认收货、退款审核尚未连接这些服务。

| 字段 | 含义 |
| --- | --- |
| pointsReturned | 本次实际恢复的原抵扣积分，保留原批次到期日，过期不恢复 |
| pointsRevoked | 本次直接从可用奖励扣除的积分，不含已消费和自然过期部分 |
| rewardRecoveredAmount | 奖励已消费而扣回的历史优惠，按支付快照计算 |
| walletRefundedAmount | 本单净退款，即 amount 减 rewardRecoveredAmount |
| recoveryCredit | 关联补差，需另作入账，不能再重复退回对应积分 |

**示例**　A 单原价 110 元，用 1000 分抵 10 元，钱包付 100 元。确认收货获得 100 分，其中 60 分用于 B 单抵 0.60 元。A 全退时，假设原抵扣批次仍有效，返还 1000 分，撤销 40 分，扣回 0.60 元，本单退 99.40 元。若 B 后续也全退，则另补 0.60 元，已扣回的 60 分不再恢复。补差由平台单独记入顾客本金流水。前端应展示申请额、扣回原因、净退款、补差和积分变化。

## 计算与异常

- 累计目标积分取原积分乘累计批准原额除以原实付，向下取整。本次只处理累计目标的增量，末笔补齐。抵扣返还按原批次到期时间、批次 ID 排序。撤销先扣该订单未消费奖励，再按消费流水 ID 扣回实际优惠。自然过期未消费的奖励不扣钱。
- 支付时按累计积分占比将实际优惠分摊到批次，向下取整到分，末批补齐。每笔分配内，扣回从头计，返还从尾计，重叠部分走补差。历史记录缺少优惠快照且需要扣钱，或扣回金额超过本次退款时，抛业务冲突并回滚，交人工核查。
- 订单完成即写事件，不等待售后期。任务约每秒取最多 50 条，按完成时规则发放。提前退款按同一累计比例在发放事务内撤销，全额已退不发分。失败后依次等待 5、10、20、40 秒，第五次失败标为 FAILED。排查日志及 point_reward_events 后人工复核。订单奖励唯一，重复消费无额外到账。
- 原 pendingOffsetPoints 字段保留兼容，不再新增待冲抵额。原始需求文档、历史测试基线中的商城和待冲抵描述以本说明为准。

## 验证

### 2026-12-20 订单退款联调

钱包审批继续在同一事务内调用 adjustForRefund 并更新 wallet_payments.refunded。积分按累计批准原额结清时发出 FullyAdjusted 事件，OrderService 在 BEFORE_COMMIT 阶段复核钱包累计退款并关闭未完成订单。事件依赖同一个 Spring 事务，钱包组无需重复调用取消或恢复库存。若以后跳过零积分订单的积分调整，需同步迁移事件发布点。

| 全退前状态 | 全退后 | 库存和评价 |
| --- | --- | --- |
| CREATED | CANCELLED | 商家尚未接单，恢复一次库存，不能评价 |
| ACCEPTED、DELIVERING、DELIVERED | CANCELLED | 已接单不自动回补，不再配送或确认，不能评价 |
| COMPLETED | COMPLETED | 保留评价资格，评论奖励独立，消费奖励按售后规则撤销 |

旧数据中已全退但仍在履约的订单，查询时按支付快照识别并阻止继续履约。上线前需人工核对历史状态与库存，不自动追溯补库存。

在 backend 下执行 `mvn test -Dtest=WalletOrderFlowTest`。隔离 H2 库验证支付重放、退款重放与并发审批、配送各阶段、混合来源分次退款、关联补差、积分过期后的支付回滚。测试不替代 PostgreSQL 多实例验证。

在 backend 下运行 `mvn test -Dtest=PointIntegrationTest,PointRefundIntegrationTest`。H2 覆盖积分规则、批次、重复发放、提前退款、重复审批、历史比例、自然过期及关联补差。钱包资金分录和 V2 HTTP 测试见[钱包联调记录](wallet-backend.md)，真实 PostgreSQL 并发仍需专项验证。

## 评论奖励

见 [V2 接口文档](api-v2.0.md) 末尾的订单评论增补。已有库执行积分脚本后再执行 [评论迁移](../../database/migrations/20261219_reviews.sql)。默认 5 分、365 天、优先级 0。管理员可创建更高优先级规则或停用默认规则。评论表持久化待发状态，每秒扫描，单条失败最多尝试 5 次，失败终态为 FAILED。无有效规则时不发放且正常结束。业务号为 review:评论ID。评论奖励与按消费金额发放的奖励独立，目前订单退款不撤销评论积分。
