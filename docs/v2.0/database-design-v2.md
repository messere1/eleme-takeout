# V2.0 数据库设计与迁移计划

> 2026-12-19 积分变更见[后端联调说明](points-backend.md)。本轮只做订单抵扣，商城为历史规划。确认收货后异步发放，退款按历史实际优惠扣回，停止新增待冲抵积分。V2 结算接口仍待对接。

评审稿 · PostgreSQL 16。积分与评论已有迁移脚本，其他模块为设计提案。原表以 [schema.sql](../../backend/src/main/resources/schema.sql) 为准，增量脚本放在 [database/migrations](../../database/migrations)。

## 1. 公共约定

内部核心主键建议用 BIGINT，V2 对外资源编号用唯一、不透明的字符串，原订单和用户 ID 沿用正整数。下文省略通用主键与创建、更新时间。金额用 NUMERIC(19,2)，单次输入上限按契约校验；积分用 BIGINT，数量与基点用整数。业务时刻用 TIMESTAMPTZ，计息日用 UTC DATE。并发修改使用 BIGINT version 条件更新并检查影响行数。历史账务保留来源标识，不随账号注销级联删除。

## 2. 钱包与结算

| 表或变更 | 关键列 | 约束及访问路径 |
|---|---|---|
| wallets | owner_type, owner_id, currency, principal, bonus, frozen, credit_limit, credit_used, interest_due, status, version | 唯一 (owner_type,owner_id)，金额非负且已用授信不超限。角色 ID 分属 users、merchants，分别校验主体。平台清算账户单独标识，不提供个人入口 |
| wallet_rules | version, min_recharge_amount, bonus_amount, withdraw_fee_bps, effective_from | 版本、生效时间分别唯一，历史追加，费用 0–9999 基点 |
| wallet_transactions | type, status, amount, from_wallet_id, to_wallet_id, business_id, related_transaction_id, occurred_at | 至少一方非空。两侧分别按钱包、时间、ID 建索引。冲正关联原流水，对同一冲正业务建立唯一约束 |
| wallet_recharge_lots | wallet_id, recharge_tx_id, original_principal, remaining_principal, original_bonus, remaining_bonus, rule_version | 充值来源唯一，按充值时间、ID 消耗，保存原比例与余量 |
| wallet_withdrawals | wallet_id, channel_ref, amount, fee, bonus_deducted, spent_bonus_recovered, net_amount, status, rule_version, finished_at | 通道号唯一，按状态、更新时间扫描未决单。净额只再扣已消费奖励部分 |
| withdrawal_allocations | withdrawal_id, lot_id, principal, bonus, spent_bonus_recovered | 联合主键，失败按原批次精确恢复，成功不再恢复 |
| wallet_credit_policies | wallet_id, version, vip, credit_limit, grace_days, daily_interest_bps | 保留版本，更新与 wallets 的额度同事务，降额不低于已用 |
| wallet_debts / wallet_interest_entries | debt 的 wallet_id, payment_id, outstanding, due_at, rate_bps；计息的 debt_id, utc_date, amount | 每笔债务保存合同快照，唯一 (debt_id,utc_date)，首个计息日为到期次日 |
| orders 新列 | settlement_mode | 缺省 LEGACY，启用后显式写 WALLET。状态与 payment_status 仍分开 |
| checkout_quotes | order_id, customer_id, order_amount, points_to_use, discount, payable, rule_version, expires_at | 一单可多次报价，有效截止取创建后五分钟与支付截止较早者 |
| order_payments | order_id, quote_id, payment_tx_id, principal, bonus, credit, points_used, discount, paid_amount, refunded_amount | 成功记录按订单唯一，实付等于本金、奖励和授信之和。累计批准金额不得超过实付 |
| order_freezes | order_id, merchant_wallet_id, credited, released, refunded_from_freeze, remaining | 订单唯一，remaining = credited − released − refunded_from_freeze，完成后从商家本金退款不再冲减此行 |
| refund_settlements | order_id, payment_id, applicant_id, amount, reason, evidence, status, failure_reason, version, handled_at | V2 独立于旧 refund_requests。锁订单后检查已批与待审占用，按订单、状态索引 |
| refund_allocations | refund_id, source_type, source_id, amount, points, transaction_id | 按原支付来源分配，多次部分退款按累计目标减已退值，末笔补尾差。审批业务号防重 |

## 3. 积分与商城

| 表 | 关键列 | 约束及访问路径 |
|---|---|---|
| point_accounts | user_id, pending_offset_points（兼容保留） | 顾客唯一，非负。汇总读取须排除已过期但尚未补记的积分 |
| point_rules | rule_id, version, kind, channel, enabled, effective_from, effective_to, priority, config | 联合主键 (rule_id,version)，另记版本生效时刻，按业务发生时还原当时配置。先确定适用版本再过滤停用状态 |
| point_entries | user_id, type, delta, balance_after, business_id, rule_id, rule_version, created_at | 按账户、时间、ID 查询。发放按业务来源去重，允许同一业务的不同分录 |
| point_lots | user_id, source_entry_id, granted_points, remaining_points, expires_at | 来源唯一，余量在零至发放量之间，索引 (account_id,expires_at,id) |
| point_allocations | spend_entry_id, lot_id, used_points, returned_points, discount_amount, recovered_points, recovered_amount | 消费和批次联合唯一，退回不超过原扣减，已过期部分不恢复 |
| point_reward_events | order_id, user_id, paid, occurred_at, state, attempts, next_attempt | 订单唯一，记录异步发放进度 |
| point_refunds | refund_id, order_id, user_id, paid, amount, returned, revoked, recovered, credit, created_at | 每次批准一条，退款号唯一 |
| point_mall_items | name, points_price, stock, enabled, version | 名称 1–80 字，单价正整数，库存非负，条件扣减时复核上架与可用量 |
| point_redemptions | user_id, item_id, item_name, unit_points, quantity, used_points, spend_entry_id, status | 消费流水唯一，保留成交快照，按用户倒序查询。失败不产生成功记录 |

可用积分按未过期批次余量对账。补登记 EXPIRE 后再核对流水净额，防止任务延迟导致重复扣减。按支付时分配的 discount_amount 计算优惠扣回。recovered_points 与 returned_points 重叠的部分已现金补差，不再恢复积分。积分商城使用独立商品和库存，暂不引入普通订单、物流或独立活动库。

## 4. 可靠性与监控

| 表 | 必要约束 |
|---|---|
| idempotency_records | 唯一 (actor_type,actor_id,http_method,target_path,request_key)，保存规范化请求摘要、状态、响应状态码与可重放结果。实际目标路径包含资源 ID。禁止保存原始令牌 |
| business_events | event_id 唯一，保存 event_type、business_id、user_id、occurred_at、payload、状态、尝试次数、next_retry_at、lease_until。索引 (status,next_retry_at) |
| event_receipts | 按消费者和事件 ID 去重，并对消费者、事件类型和业务来源建立唯一约束。消费凭证与入账同事务 |
| admin_audit_logs | 复核原表能否承载 V2 字符串目标 ID、动作、操作者、时间与原因。不能兼容时新增关联扩展表，保留历史数据 |
| api_metric_buckets | 唯一 (method,route_template,bucket_start)，记录完成量、4xx、5xx，按时间窗口聚合 |
| api_alert_rules | method、route、metric、threshold、cooldown_seconds、channels、enabled、version。对启用规则建条件唯一索引 |
| api_alert_events / alert_deliveries | 记录触发时阈值、实测值、规则版本和时间，按事件与通道唯一，单独保存 attempts、投递状态与下次重试时间 |

## 5. 上线、回退与验收顺序

1. 备份隔离库并演练恢复。记录原订单状态分布、支付字段、用户和商家数。先扩展表和可兼容列，暂不开钱包模式。
2. 在空库和旧卷分别执行迁移，补建账号及零余额账户。用唯一键防重，重启验证无重复钱包、重复奖励或历史订单模式变化。
3. 配置清算主体、初始规则、模拟资金通道和事件消费者，再小范围开启新订单。查询模式缺失、孤立分录、负额、冻结及积分对账差异。
4. 出现差异时停止新资金写入，保留幂等结果和原账。关闭新单钱包开关不改变已有 WALLET 订单。已有真实写入时保留兼容的结算处理能力，按流水修复或冲正，禁止直接删表回滚。
5. PostgreSQL 实测条件唯一、行锁、并发和重试。H2 仅做快速验证。逐项记录 [TODO 第 5 节](TODO.md) 的输入、输出和差额。

## 订单评论

order_reviews 按 order_id 唯一，user_id、shop_id 从锁定的订单取值。rating、content、created_at 保存公开评价，reward_state、attempts、next_attempt 记录异步奖励进度。迁移见 [评论脚本](../../database/migrations/20261219_reviews.sql)，依赖积分基础表和序列。
