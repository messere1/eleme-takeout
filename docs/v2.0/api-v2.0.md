# 轻量级外卖服务平台接口文档 V2.0

> 2026-12-20 管理员规则审计已接入。已有库部署前需执行 [规则审计迁移](../../database/migrations/20261220_rule_audit.sql)。新库和 Compose 升级流程已包含该表。

管理员创建、启停积分规则或创建、修改告警规则时，服务端从登录身份获取操作人，接口参数和响应保持不变。成功写入与审计共用事务，审计失败时规则变更回滚。创建请求的幂等重放、校验失败和版本冲突不新增成功记录。

运维可按规则类型（POINT 或 API_ALERT）和编号查询 `admin_rule_audit`。创建时 `before_json` 为空，更新时保存前后两个版本的业务配置。不会回填历史操作。原管理员状态变更和钱包操作仍分别记录在 `admin_audit_logs` 和 `wallet_audit`。

```sql
SELECT admin_id, action, rule_type, rule_id, created_at, before_json, after_json
FROM admin_rule_audit
WHERE rule_type = 'POINT' AND rule_id = '123'
ORDER BY audit_id DESC;
```

> 普通订单见[积分联调说明](points-backend.md)及[钱包实现与验证记录](wallet-backend.md)。商品兑换见[积分商城联调](points-mall.md)。

本文件是当前 TDD 基线。候选管理查询与报文示例见 [V2.1 增补提案](api-v2.1.md)，尚未纳入本版接口数量。

| 项目 | 内容 |
| --- | --- |
| 版本与日期 | V2.0 设计评审稿，2026-12-07 |
| 课程依据 | 《26271-软件工程中级实践-任务书》第二部分第 1–4 项，第 1–5 页 |
| 实现基线 | `main@c7b8484`，见 [现有 API 接口清单](./api-baseline-c7b8484.md) |
| 接口版本 | 现有接口保留 `/api/v1`。新增和改变资金语义的接口使用 `/api/v2` |

## 1. 范围与状态

| 任务书 | 对应设计 | 当前状态 |
| --- | --- | --- |
| 二.1 代码重构 | 回归现有接口的路径、权限、字段和业务结果 | 见现有接口清单 |
| 二.2 虚拟钱包 | 余额、交易、充值提现、规则、冻结解冻、VIP 透支和利息 | §3–4 已接入模拟通道，专项验收进行中 |
| 二.3 积分管理 | 积分账户、有效期批次、可配置规则、订单抵扣、商城兑换及异步发放 | §4–5 及积分商城联调说明 |
| 二.4 API 监控告警 | 按接口统计 TPS、配置阈值、查询告警及独立浏览器看板 | 已接入管理员接口与日志通道，见[监控联调说明](monitor-backend.md) |

充值、提现使用模拟通道。奖励、手续费和授信参数由管理员配置。

## 2. 公共协议

- 本地业务入口默认 `http://localhost:8080`。JSON 使用 UTF-8。业务接口使用 `Authorization: Bearer <token>`，从令牌识别角色和调用者。以下新接口表中的路径均相对于 `/api/v2`，监控页面单独注明。
- 新接口资源 ID 为不透明字符串，兼容旧模块的 `orderId`、`userId` 和 `merchantId` 为正整数。金额使用 CNY 十进制定点字符串，例如 `"18.50"`。正金额输入范围为 `0.01` 至 `99999999.99`，拒绝负数、指数形式及超过两位小数。比例使用整数基点，`1000` 表示 10%。费用及利息按分以 HALF_UP 舍入。
- 新接口时间点使用带时区 ISO 8601，例如 `2026-12-07T08:15:30Z`。旧响应继续沿用原时间格式。时间范围采用 `[from,to)`。列表默认 `page=1&size=20`，大小 1–100，返回 `items,page,size,total,totalPages`，空页返回空数组。按时间倒序的列表用唯一 ID 作次级排序键。
- 表中输入字段默认必填，带 `?` 的字段可省略。路径 ID 均必填。读取默认 200，创建默认 201，更新默认 200。已有交易的同键重放返回首次成功时的状态码及业务结果。
- 标记 **K** 的写接口要求 `Idempotency-Key` 请求头，值为 1–128 个可见 ASCII 字符。服务端按角色、调用者、方法和实际目标路径隔离。同键同请求重放，同键异请求返回 409。请求处理中返回可重试的 409。业务记录与幂等结果同事务提交。订单支付、退款、发积分等还须按业务来源编号去重，避免换键重复执行。

```json
{"code":0,"msg":"success","data":{"availableAmount":"82.50","currency":"CNY"},"traceId":"demo-a103"}
```

```json
{"code":"INSUFFICIENT_FUNDS","msg":"钱包可用额度不足","data":null,"traceId":"demo-a104"}
```

| HTTP | code | 使用场景 |
| --- | --- | --- |
| 400 | `VALIDATION_ERROR` | JSON、路径参数、必填字段、枚举、范围、分页或必需请求头不合法 |
| 401 | `AUTH_REQUIRED` / `AUTH_INVALID` / `AUTH_EXPIRED` | 缺失或无效身份 |
| 403 | `FORBIDDEN` | 角色或资源归属不符 |
| 404 | `RESOURCE_NOT_FOUND` | 资源不存在 |
| 405 | `METHOD_NOT_ALLOWED` | 路径存在但 HTTP 方法不支持 |
| 409 | `BUSINESS_CONFLICT` | 订单、商品、提现或退款状态不允许此操作 |
| 409 | `IDEMPOTENCY_CONFLICT` / `REQUEST_IN_PROGRESS` | 同键不同内容或首笔仍在处理 |
| 409 | `INSUFFICIENT_FUNDS` / `WALLET_RESTRICTED` | 余额或额度不足、账户受限 |
| 409 | `INSUFFICIENT_POINTS` / `QUOTE_EXPIRED` / `VERSION_CONFLICT` | 积分不足、结算报价失效、配置版本冲突 |
| 415 | `UNSUPPORTED_MEDIA_TYPE` | 请求体媒体类型不受支持 |
| 500 / 503 | `INTERNAL_ERROR` / `SERVICE_UNAVAILABLE` | 未知异常或依赖暂不可用。交付结果未知时用原幂等键查询或重试 |

业务 API 失败均按上例返回非空 `traceId`，`data` 默认为 null。字段校验失败时，`data` 可返回 `{"fieldErrors":{"amount":"金额最多保留两位小数"}}`。响应、日志和指标标签应避免暴露凭据、联系方式、地址或底层异常。

各模块失败表沿用本节公共错误。同一请求的 401、角色不符的 403、请求格式错误和 5xx 在本节统一定义。业务拒绝不提交本次写入。收到 500、503 或网络超时后，写入结果可能未知。标记 **K** 的请求使用原键重试，版本更新先读取当前版本再决定是否重试。

## 3. 虚拟钱包

### 3.1 接口

顾客或商家可查询自己的钱包及交易。平台结算账户仅由服务端访问。

| 方法及路径 | 角色 | 请求 | 成功 data |
| --- | --- | --- | --- |
| `GET /wallets/me` | 顾客、商家 | — | Wallet |
| `GET /wallets/me/debts` | 顾客、商家 | query `page?,size?` | Page of WalletDebt，未结清优先 |
| `GET /wallets/me/debts/{orderId}` | 顾客、商家 | — | WalletDebt，仅本人可见，记录不存在或不属于本人返回 404 |
| `GET /wallets/me/transactions` | 顾客、商家 | query `type?,from?,to?,page?,size?` | Page of WalletTransaction |
| `GET /wallets/me/transactions/{transactionId}` | 顾客、商家 | — | WalletTransaction，仅交易双方可见 |
| **K** `POST /wallets/me/recharges` | 顾客、商家 | `amount,channel`，课程环境为 `SIMULATED` | Recharge |
| **K** `POST /wallets/me/withdrawals` | 顾客、商家 | `amount,channel`，课程环境为 `SIMULATED` | Withdrawal，初始 `PENDING`。每个钱包同时只受理一笔，原幂等键重放已受理结果 |
| `GET /wallets/me/withdrawals/{withdrawalId}` | 顾客、商家 | — | Withdrawal |
| **K** `POST /wallets/me/repayments` | 顾客、商家 | `amount` | `transactionId,interestPaid,principalPaid,creditIncrease,wallet`。先付利息再还本金，超应还额返回 409 |
| `GET /admin/wallet-rules` | 管理员 | `page?,size?` | Page of WalletRule |
| **K** `POST /admin/wallet-rules` | 管理员 | `minRechargeAmount,bonusAmount,withdrawFeeBps,effectiveFrom` | WalletRule，新版本自生效时刻起供新交易使用 |
| `PATCH /admin/wallets/{walletId}/credit-policy` | 管理员 | `vip,creditLimit,graceDays,dailyInterestBps,expectedVersion` | `vip,creditLimit,creditReward,totalCreditLimit,graceDays,dailyInterestBps,version` |
| `PATCH /admin/wallets/{walletId}/status` | 管理员 | `status,reason,expectedVersion` | Wallet。支持 `ACTIVE/RESTRICTED`，记录审计 |

### 3.2 对象字段

| 对象 | 字段 |
| --- | --- |
| WalletDebt | `orderId,originalPrincipal,dueAt,status,outstandingPrincipal,interestDue,totalRepaymentAmount,dailyInterestBps,creditIncrease`。状态为 CURRENT、OVERDUE 或 SETTLED |
| Wallet | `walletId,currency,status,principalBalance,refundReserve,availableAmount,withdrawableAmount,frozenAmount,bonusBalance,creditLimit,creditUsed,interestDue,nextDueAt,vip,graceDays,dailyInterestBps,baseCreditLimit,creditReward,availableCredit,overduePrincipal,overdueAmount,unexpiredPrincipal,totalRepaymentAmount,version`。principalBalance 为实际本金，商家退款后可为负，负本金时可提现额为零。refundReserve 为首个 30 天预留的退款金额，已从可提现额扣除。余额含可消费奖励，可提现金额排除奖励、冻结款和透支额度。无待还债务时 `nextDueAt=null`。本人钱包查询另返回 `pendingWithdrawalId`，无处理中提现时为 null |
| WalletTransaction | `id,type,status,amount,currency,fromWalletId,toWalletId,businessId,relatedTransactionId,createdAt`。类型见下文。资金流水保留出入账双方钱包标识，输出不含对手联系方式。撤销记录关联原流水 |
| Recharge | `id,status,amount,bonusAmount,creditedAmount,ruleVersion,transactionId,createdAt`。模拟充值成功为 `SUCCEEDED` |
| Withdrawal | `id,status,amount,feeAmount,bonusDeducted,netAmount,ruleVersion,transactionId,createdAt,finishedAt`。状态 `PENDING/SUCCEEDED/FAILED`。终态前 `finishedAt` 可为空 |
| WalletRule | `version,minRechargeAmount,bonusAmount,withdrawFeeBps,effectiveFrom,createdAt`。手续费基点 0–9999，奖励可为 0，激励门槛为正数。生效时间唯一，历史版本可查 |

流水类型包括 `RECHARGE/BONUS/BONUS_FORFEIT/BONUS_RECOVERY/WITHDRAWAL/WITHDRAWAL_REVERSAL/ORDER_PAYMENT/DELIVERY_FEE/DELIVERY_REFUND/SETTLEMENT_RELEASE/REFUND/REPAYMENT/INTEREST`。历史 `TRANSFER` 流水仍可查询。状态 `PENDING/SUCCEEDED/FAILED`，只有已提交的分录影响账本。平台通道使用对应平台清算钱包记账。

### 3.3 账务与异常

1. 单笔充值每满一次门槛发放一份赠金，不足门槛的余数不跨笔累计，同一交易锁定规则版本。充值本金和奖励按关联批次分开记账。
2. 未消费时，累计成功提现加本次申请额达到本轮赠金的 1.5 倍，收回本轮剩余赠金，计入 bonusDeducted。消费后免扣，末笔全退重新核验。净额为申请额减手续费，失败恢复预占金额。Q（待讨论）见 [钱包规则](wallet-backend.md)。
3. 顾客与商家之间仅允许订单支付及原单退款，双方由服务端按订单与支付记录确定。W07 已撤销，客户端不能指定收款钱包。双边余额和流水一次提交。资金变更采用锁或版本校验。余额不足、钱包受限或目标不存在时不发生部分入账。受限钱包可查询、接收退款和还款，禁止转出、充值、提现及下单支付。
4. VIP 仅可在订单付款时使用剩余授信，禁止以授信转出或提现。每笔透支记录剩余本金、宽限期、到期时点和合同利率快照。宽限期内免息，逾期按每日未还本金计单利，按 UTC 自然日结算，首个计息日为到期后的下一自然日，每笔债务每天最多计提一次。管理员降低额度不得低于已用额度，冻结新授信不免除存量债务。允许额度 0，宽限期 1–365 天，日利率范围 0–1000 基点作为接口校验上限，实际产品政策由组内评审确定。
5. 领域对象 `VirtualWallet` 持有余额、冻结、授信等不变量。应用服务负责事务与跨域编排，Repository 持久化，Controller 暴露 HTTP DTO。架构实现细节另在系统设计报告展开。

### 3.4 失败响应

| 接口 | 条件与响应 | 数据结果 |
| --- | --- | --- |
| `GET /wallets/me` | 404 `RESOURCE_NOT_FOUND`：账户尚无钱包记录 | 查询无写入。已开户、零余额返回 200 |
| `GET /wallets/me/transactions` | 400 `VALIDATION_ERROR`：交易类型、时间区间、分页无效。404 `RESOURCE_NOT_FOUND`：本人钱包不存在 | 无匹配流水返回空页 |
| `GET /wallets/me/transactions/{transactionId}` | 404 `RESOURCE_NOT_FOUND`：流水不存在。403 `FORBIDDEN`：本人不是交易任一方 | 不返回该流水 |
| `POST /wallets/me/recharges` | 400 `VALIDATION_ERROR`：金额或通道不合法。404 `RESOURCE_NOT_FOUND`：钱包不存在。409 `WALLET_RESTRICTED`：钱包受限。503 `SERVICE_UNAVAILABLE`：通道或有效配置不可用 | 未完成时不增加本金或奖励。未达到奖励门槛时正常充值，奖励为 0 |
| `POST /wallets/me/withdrawals` | 400 `VALIDATION_ERROR`：金额或通道不合法。404 `RESOURCE_NOT_FOUND`：钱包不存在。409 `WALLET_RESTRICTED`：账户受限。409 `INSUFFICIENT_FUNDS`：可提现本金不足。409 `BUSINESS_CONFLICT`：同一钱包已有处理中提现、首期商家预留退款金额不足，或扣除手续费后净额不为正。503 `SERVICE_UNAVAILABLE`：受理前通道或配置不可用 | 拒绝受理时不冻结。已受理后通道明确失败，详情返回 200、`status=FAILED`，本金和奖励恢复一次并记录冲正 |
| `GET /wallets/me/withdrawals/{withdrawalId}` | 404 `RESOURCE_NOT_FOUND`：提现不存在。403 `FORBIDDEN`：非本人提现 | 不返回该提现 |
| `POST /wallets/me/repayments` | 400 `VALIDATION_ERROR`：金额非法。404 `RESOURCE_NOT_FOUND`：钱包不存在。409 `BUSINESS_CONFLICT`：无债务或金额超过应还额。409 `INSUFFICIENT_FUNDS`：可用于还款的本金不足 | 不扣款，不减少利息或本金 |
| `GET /admin/wallet-rules` | 400 `VALIDATION_ERROR`：分页非法 | 无匹配规则返回空页 |
| `POST /admin/wallet-rules` | 400 `VALIDATION_ERROR`：门槛、奖励、费率或生效时间无效。409 `BUSINESS_CONFLICT`：生效时间重复 | 不创建版本，现有规则继续生效 |
| `PATCH /admin/wallets/{walletId}/credit-policy` | 400 `VALIDATION_ERROR`：额度、利率、天数或版本参数非法。404 `RESOURCE_NOT_FOUND`：钱包不存在。409 `VERSION_CONFLICT`：版本过期。409 `BUSINESS_CONFLICT`：额度低于已用额度 | 授信配置及存量债务无变更 |
| `PATCH /admin/wallets/{walletId}/status` | 400 `VALIDATION_ERROR`：状态、原因或版本参数非法。404 `RESOURCE_NOT_FOUND`：钱包不存在。409 `VERSION_CONFLICT`：版本过期 | 状态和成功审计记录均不更新 |

## 4. 订单结算、确认与退款

下列 V2 接口复用 V1 订单 ID。启用钱包模式后，新建订单在服务端标记为钱包结算，创建响应向前端增加 `settlementMode=WALLET`。存量订单按原支付方式继续处理，缺省标识视为 `LEGACY`。只有钱包订单使用本节资金流程。

| 方法及路径 | 角色 | 请求 | 成功 data |
| --- | --- | --- | --- |
| **K** `POST /orders/{orderId}/checkout-quotes` | 订单顾客 | `pointsToUse` 非负整数 | Quote，原订单未支付且未到支付期限。仅报价 |
| **K** `POST /orders/{orderId}/payments` | 订单顾客 | `quoteId,method`，`method=WALLET` | Payment |
| **K** `POST /orders/{orderId}/confirm` | 订单顾客 | 空体 | `orderId,status,settlementTransactionId,pointsEventId` |
| **K** `POST /orders/{orderId}/refunds` | 订单顾客 | `amount,reason,evidenceUrls?`。原因及证据沿用 V1 约束，金额按 §2 的字符串格式 | RefundSettlement，初始 `PENDING` |
| `GET /refunds` | 顾客 | `orderId?,status?,page?,size?` | 本人 Page of RefundSettlement |
| `GET /merchant/refunds` | 商家 | `orderId?,status?,page?,size?` | 本店 Page of RefundSettlement |
| `GET /admin/refunds` | 管理员 | `orderId?,status?,page?,size?` | 全站 Page of RefundSettlement |
| `GET /refunds/{refundId}` | 订单顾客、本店商家、管理员 | — | RefundSettlement |
| **K** `PATCH /merchant/refunds/{refundId}` | 本店商家 | `status`，`APPROVED/REJECTED` | RefundSettlement |
| **K** `PATCH /admin/refunds/{refundId}` | 管理员 | `status`，`APPROVED/REJECTED` | RefundSettlement |

| 对象 | 字段 |
| --- | --- |
| Quote | `quoteId,orderId,orderAmount,pointsToUse,pointsDiscount,payableAmount,bonusLimit,ruleVersion,expiresAt`。bonusLimit 为积分抵扣后应付金额的 45%，向下取整到分。赠金足额时抵扣该值，不足时本单不使用赠金，剩余先扣本金，VIP 可使用授信补足。报价至多有效五分钟且早于或等于订单支付截止 |
| Payment | `paymentId,orderId,orderStatus,paymentStatus,orderAmount,pointsUsed,pointsDiscount,paidAmount,walletTransactionId,paidAt` |
| RefundSettlement | `refundId,orderId,status,amount,reason,walletRefundedAmount,pointsReturned,pointsRevoked,rewardRecoveredAmount,recoveryCredit,refundTransactionId,createdAt,handledAt`。申请额以实际钱包已付金额为上限。未批准时调整量均为零。新增字段为联调约定，详见积分说明。walletRefundedAmount 为本单净退款，recoveryCredit 是另行入账的关联补差 |

```http
POST /api/v2/orders/60/payments
Authorization: Bearer <customer-token>
Idempotency-Key: order60-pay-first
Content-Type: application/json

{"quoteId":"qt_60","method":"WALLET"}
```

```json
{"code":0,"msg":"success","data":{"paymentId":"pay_60","orderId":60,"orderStatus":"CREATED","paymentStatus":"PAID","orderAmount":"18.50","pointsUsed":100,"pointsDiscount":"1.00","paidAmount":"17.50","walletTransactionId":"txn_937","paidAt":"2026-12-07T08:15:30Z"},"traceId":"demo-a105"}
```

- 服务端按报价快照复核应付金额、有效积分和实时资金。积分、顾客扣款、商家冻结入账、支付记录和订单支付状态在一个事务内写入。支付保留 `CREATED`，将支付状态置为 `PAID` 后沿用 V1 接单和配送流程。并发支付与超时取消只有一个结果成功。
- 确认收货要求订单为 `DELIVERED`，并在同一事务中完成订单、释放该笔订单剩余冻结款、写入积分发放事件。退款审批与结算使用同一资金锁。已批准的退款不得再进入解冻金额。
- 已支付钱包订单在确认前可申请退款，确认后以解冻成功流水为起点，满 48 小时停止受理新申请。已提交的申请仍可审批。商家有处于退款期内且未退清的订单时不能注销。
- 订单完成前退款从订单冻结款扣回，完成后从商家可用本金扣回。商家本金不足时允许扣至负数。关联提现的扣回金额尚未确定或历史扣回记录无法匹配时返回 409 并保持待处理，管理员可依据对账结果重试。原支付中的本金返回可用本金，已从成功提现款中扣回的已消费赠金退回可提现本金，其余赠金退回奖励余额，授信部分优先冲还对应未偿本金，已归还部分回本金。部分退款按原支付构成比例回退，末笔补齐尾差。
- 顾客、商家订单摘要和订单详情新增 `refundStatus`，仅对 WALLET 订单解释。NONE 表示尚无批准退款，PARTIALLY_REFUNDED 表示部分退款，REFUNDED 表示全额退款。LEGACY 返回 NONE，历史退款仍查 V1。退款进度按累计批准原额与钱包实付比较，不能用扣回优惠后的净额判断。
- 前端保留 `paymentStatus=PAID` 作为已支付记录。全退隐藏退款申请及履约按钮。未完成订单全退转 CANCELLED，已完成订单全退保留 COMPLETED 和评价入口。部分退款可以继续履约。待审、驳回不改变进度，剩余可申请金额还须扣除待审原额。
- 积分按累计已退实付金额比例退回，末笔全额退款补齐。沿用抵扣时原批次有效期，审批时已过期的部分不恢复可用。对订单奖励按同一比例撤销。先撤销可用奖励，已消费部分按支付时批次实际优惠从本次退款中扣回，未使用且自然过期的部分不扣钱。累计比例的分子为批准原额，不减优惠扣回。
- 钱包订单调用 V1 支付、确认、退款申请、退款审批或管理员直接改状态时返回 409 `BUSINESS_CONFLICT`，保持原账务和订单状态。存量订单调用 V2 结算流程也返回 409。关联钱包仍有本金、冻结、负债或待处理交易时，注销返回 409 `BUSINESS_CONFLICT`，保留账户。

### 4.1 失败响应

| 接口 | 条件与响应 | 数据结果 |
| --- | --- | --- |
| `POST /orders/{orderId}/checkout-quotes` | 400 `VALIDATION_ERROR`：积分为负、超抵扣上限或换算为零（请求使用正积分时）。403 `FORBIDDEN`：非本人。404 `RESOURCE_NOT_FOUND`：订单不存在。409 `BUSINESS_CONFLICT`：订单已支付、已超支付期限、已取消或为旧结算模式。409 `INSUFFICIENT_POINTS`：可用积分不足。503 `SERVICE_UNAVAILABLE`：请求抵扣时找不到有效规则 | 不生成报价，不扣款、不锁积分 |
| `POST /orders/{orderId}/payments` | 400 `VALIDATION_ERROR`：支付方式或报价标识非法。403 `FORBIDDEN`：非本人订单。404 `RESOURCE_NOT_FOUND`：订单、报价或钱包不存在。409 `QUOTE_EXPIRED`：报价过期或与此订单不匹配。409 `BUSINESS_CONFLICT`：订单不可支付、已由不同请求支付或支付与取消竞争失败。409 `WALLET_RESTRICTED`：任一钱包受限。409 `INSUFFICIENT_POINTS`：积分因到期或并发消费不足。409 `INSUFFICIENT_FUNDS`：余额与可用授信不足 | 订单、资金、冻结款和积分均不发生部分更新 |
| `POST /orders/{orderId}/confirm` | 403 `FORBIDDEN`：非本人。404 `RESOURCE_NOT_FOUND`：订单不存在。409 `BUSINESS_CONFLICT`：尚未送达、已经确认或结算模式不符。500 `INTERNAL_ERROR`：结算记录缺失或冻结账不平 | 不完成订单、不解冻、不发放积分。原键重放已成功确认结果 |
| `POST /orders/{orderId}/refunds` | 400 `VALIDATION_ERROR`：金额、原因或凭证不合规。403 `FORBIDDEN`：非本人。404 `RESOURCE_NOT_FOUND`：订单不存在。409 `BUSINESS_CONFLICT`：未支付、结算模式不符、钱包注销、确认收货满 48 小时、确认流水异常，或待审与已批准金额之和加本次超过实付 | 不生成退款单，不发生资金或积分变更 |
| `GET /refunds`、`GET /merchant/refunds`、`GET /admin/refunds` | 400 `VALIDATION_ERROR`：订单编号、状态或分页非法 | 有效筛选无结果时返回空页，仅在授权范围内筛选 |
| `GET /refunds/{refundId}` | 404 `RESOURCE_NOT_FOUND`：退款不存在。403 `FORBIDDEN`：既非本人、本店，也非管理员 | 不返回退款明细 |
| `PATCH /merchant/refunds/{refundId}`、`PATCH /admin/refunds/{refundId}` | 400 `VALIDATION_ERROR`：决策非法。404 `RESOURCE_NOT_FOUND`：退款不存在。商家处理他店退款返回 403 `FORBIDDEN`。409 `BUSINESS_CONFLICT`：已处理或并发审批失败。500 `INTERNAL_ERROR`：账务记录缺失或不平 | 失败不产生资金或积分流水。驳回成功时状态为 `REJECTED`，金额及积分均不变 |

## 5. 积分管理

### 5.1 接口

| 方法及路径 | 角色 | 请求 | 成功 data |
| --- | --- | --- | --- |
| `GET /points/me` | 顾客 | — | `availablePoints,pendingOffsetPoints,expiringPoints,nextExpiryAt`。pendingOffsetPoints 仅保留兼容。即将到期口径为未来 30 天 |
| `GET /points/me/entries` | 顾客 | `type?,from?,to?,page?,size?` | Page of PointEntry |
| `GET /points/me/lots` | 顾客 | `page?,size?` | Page of PointLot，按过期时间升序 |
| `GET /points/mall/items` | 顾客 | `page?,size?` | Page of MallItem，可兑换商品 |
| **K** `POST /points/mall/redemptions` | 顾客 | `itemId,quantity,pointsPrice,deliveryFeeCents,recipientName,recipientPhone,deliveryAddress` | Redemption |
| `GET /points/mall/redemptions` | 顾客 | `page?,size?` | Page of Redemption，仅本人 |
| `GET /admin/point-rules` | 管理员 | `kind?,channel?,page?,size?` | Page of PointRule，含历史版本 |
| **K** `POST /admin/point-rules` | 管理员 | PointRule 写入字段 | PointRule |
| `PATCH /admin/point-rules/{ruleId}` | 管理员 | `enabled,expectedVersion` | PointRule，新版本即时生效，保留历史 |
| `GET /merchant/points/products` | 商家 | `page?,size?` | 本商家商品 |
| `PATCH /merchant/points/products/{id}` | 商家 | `enabled,pointsPrice?,expectedVersion,newPriceCents?,proportional?` | MallItem |
| `GET /points/mall/items/{id}` | 顾客 | 商品 ID | MallItem |
| `GET /points/mall/redemptions/{id}` | 顾客 | 订单 ID | Redemption |
| `GET /merchant/points/products/{id}` | 商家 | 商品 ID | MallItem |
| `GET /merchant/points/delivery` | 商家 | 无 | deliveryFeeCents |
| `PATCH /merchant/points/delivery` | 商家 | deliveryFeeCents，非负整数分 | deliveryFeeCents |
| `GET /merchant/points/settlements` | 商家 | 无 | 本店累计 orderCount,usedPoints,reversedPoints,platformNet,deliveryNet,frozen |
| `GET /admin/points/settlements` | 管理员 | 无 | 全平台累计 orderCount,usedPoints,reversedPoints,platformNet,deliveryNet,frozen |
| `GET /merchant/points/orders` | 商家 | `page?,size?` | 本商家兑换订单 |

### 5.2 字段与规则

| 对象 | 字段 |
| --- | --- |
| PointEntry | `id,type,delta,balanceAfter,businessId,ruleVersion,createdAt`。类型 `EARN/SPEND/EXPIRE/RETURN/REVOKE/OFFSET`。数量为整数，`delta` 可正可负 |
| PointLot | `id,sourceEntryId,grantedPoints,remainingPoints,expiresAt`。已用或已过期批次不计入可用积分 |
| PointRule | `ruleId,version,kind,channel,enabled,effectiveFrom,effectiveTo,priority,config`。创建时由服务端生成 ID 和版本。同渠道有效期可重叠，由 `priority` 较大者优先，同优先级取较新版本 |
| MallItem | `itemId,name,pointsPrice,stock,enabled,version,price,deliveryFeeCents`。名称 1–80 字符，积分单价正整数，库存非负整数 |
| Redemption | `id,orderId,itemId,itemName,quantity,unitPoints,usedPoints,settlementAmount,deliveryFeeCents,status,refundStatus,createdAt`。status 跟随订单 |

- `kind=EARN` 时渠道为 `ORDER_COMPLETED/REVIEW_PUBLISHED/CAMPAIGN_COMPLETED`。配置字段 `fixedPoints,pointsPerYuan,validDays`，前两项非负整数，至少一项大于零，有效期 1–3650 天。订单按实付金额乘兑换比例向下取整，再加固定积分，评论和活动使用固定积分。活动可借助规则生效窗口和优先级调整。评论及活动来源仅由相应业务模块产生。
- `kind=REDEEM` 时渠道为 `ORDER_CHECKOUT`。配置字段 `pointsPerYuan,maxDiscountBps`，转换比率为正整数，比例上限 0–9999。抵扣额按分向下取整且至少保留 0.01 元应付。请求积分超过限额或换算为零时返回 400，余额不足返回 409。商城消费以商城商品积分价为准。
- 扣减时按 `expiresAt ASC,id ASC` 优先使用最早到期批次。在提交事务内复核批次有效期和余量。批次到期即失去可用性，定时任务补登记过期流水。商城库存及积分须同时变更，库存不足、下架或积分不足时均无部分扣减。
- 积分模块集中维护规则和账本。业务异步事件字段为 `eventId,eventType,businessId,userId,occurredAt,eligiblePaidAmount`，金额仅订单完成事件适用。以事件 ID 和业务来源组合去重。事件入库与订单提交同事务，消费失败可重试，重复投递无二次到账。规则按业务发生时间匹配，`expiresAt` 依规则有效期和发生时点生成。退款先于发放事件到达时，按原奖励减去累计应撤销积分结算。内部事件不开放给浏览器。

### 5.3 失败响应

| 接口 | 条件与响应 | 数据结果 |
| --- | --- | --- |
| `GET /points/me` | 适用公共错误 | 从未获得积分时返回 200，数量为 0，`nextExpiryAt=null` |
| `GET /points/me/entries` | 400 `VALIDATION_ERROR`：流水类型、时间区间或分页非法 | 无流水返回空页 |
| `GET /points/me/lots`、`GET /points/mall/items`、`GET /points/mall/redemptions` | 400 `VALIDATION_ERROR`：分页非法 | 无匹配项返回空页 |
| `POST /points/mall/redemptions` | 400 `VALIDATION_ERROR`：商品 ID、数量或总积分计算超范围。404 `RESOURCE_NOT_FOUND`：商品不存在、下架或售罄。409 `BUSINESS_CONFLICT`：价格或配送费变化、库存不足。409 `INSUFFICIENT_FUNDS`：本金不足以支付配送费。409 `INSUFFICIENT_POINTS`：有效积分不足 | 不扣库存、不扣积分、不生成兑换记录 |
| `GET /admin/point-rules` | 400 `VALIDATION_ERROR`：规则类型、渠道、组合或分页非法 | 无匹配规则返回空页 |
| `POST /admin/point-rules` | 400 `VALIDATION_ERROR`：类型与渠道不匹配、起止范围非法、缺配置或比例及有效期超限 | 不创建规则 |
| `PATCH /admin/point-rules/{ruleId}` | 400 `VALIDATION_ERROR`：开关或版本参数非法。404 `RESOURCE_NOT_FOUND`：规则不存在。409 `VERSION_CONFLICT`：版本过期 | 规则版本及当前生效状态不变 |
| `PATCH /merchant/points/products/{id}` | 400 参数非法，404 商品不存在或不归属，409 版本过期 | 商品和库存不变 |

发放事件重复时确认已处理，不新增流水。没有适用奖励规则时记为无需发放，可正常结束消费。持久化失败时回滚并重试。事件格式错误或重试耗尽时记录失败和业务编号，待人工核查，不写入部分积分。

## 6. API 监控告警

> 2026-12-20 后端实现支持 LOG。EMAIL 尚未接入，指定该通道返回 400。独立入口无令牌仅显示说明，管理员携带 Bearer 令牌可读取图表。管理员通过 `/admin/monitor` 查看趋势、维护规则和查询告警。

### 6.1 统计与展示

- 统计键使用 HTTP 方法和路由模板，例如 `POST /api/v2/orders/{orderId}/payments`。以完成的 HTTP 请求数计 TPS，包含业务接口 2xx、4xx、5xx，每请求计一次。排除静态文件、看板、预检及未解析到业务路由的请求。
- 使用 UTC 固定窗口。单秒 TPS 为该秒完成数，`avgTps=count / bucketSeconds`，`peakTps` 为桶内单秒峰值。空桶补零。告警以单秒 TPS 严格大于阈值触发。同规则在冷却时间内不重复通知，持续超限可在冷却后通知下一次。
- 启动独立的内嵌 HTTP 服务并绑定回环地址。课程看板地址为 `http://127.0.0.1:8888/apistat`，返回 UTF-8 HTML，按路由展示 TPS 折线和请求/错误统计表。默认仅本机可达。若需共享，通过受控入口接入管理员认证。统计标签和通知不包含请求体、原始 URL 参数、令牌或联系方式。

### 6.2 查询与配置

| 方法及路径 | 角色 | 请求 | 成功 data |
| --- | --- | --- | --- |
| `GET /admin/api-alert-options` | 管理员 | 无 | routes 为 method、route 列表，metrics 和 channels 为已注册名称列表 |
| `GET /admin/api-metrics/live` | 管理员 | 无 | end 为不包含的整秒终点，tps 为按时间升序的 60 个全站每秒请求数，requests、clientErrors、serverErrors 为同期总数 |
| `GET /admin/api-metrics` | 管理员 | `from?,to?,method?,route?,bucketSeconds?,page?,size?`。默认最近 15 分钟、60 秒桶，支持 1/10/60/300 秒桶 | Page of MetricBucket |
| `GET /admin/api-alert-rules` | 管理员 | `page?,size?` | Page of AlertRule |
| **K** `POST /admin/api-alert-rules` | 管理员 | AlertRule 写入字段 | AlertRule |
| `PATCH /admin/api-alert-rules/{ruleId}` | 管理员 | AlertRule 写入字段及 `expectedVersion` | AlertRule。禁用用 `enabled=false` |
| `GET /admin/wallet-alerts` | 管理员 | `page?,size?` | 当前欠款超限及对账异常分页，返回 `walletId,role,ownerId,issues,principal,debtLimit,deadline,suspended` |
| `GET /admin/api-alert-events` | 管理员 | `ruleId?,from?,to?,page?,size?` | Page of AlertEvent |

| 对象 | 字段 |
| --- | --- |
| MetricBucket | `method,route,bucketStart,bucketSeconds,requestCount,clientErrorCount,serverErrorCount,avgTps,peakTps` |
| AlertRule | `ruleId,version,method,route,metric,threshold,cooldownSeconds,channels,enabled`。标识和版本由服务端生成。首期 `metric=TPS`，整数阈值 ≥1，冷却 1–86400 秒。通道从 api-alert-options 返回的 channels 中选取，至少一个。路由须为已注册接口 |
| AlertEvent | `eventId,ruleId,method,route,metric,observedValue,threshold,triggeredAt,deliveries`。`deliveries` 每项包括 `channel,status,attempts,lastAttemptAt`，状态 `PENDING/SENT/FAILED` |

查询最多覆盖 24 小时，按桶时间倒序，同桶按方法与路由排序。邮件收件配置由部署维护。邮件未配置时拒绝启用该通道，通道投递失败记录状态并重试，不影响业务接口结果。统计指标判断和通知发送分别预留扩展点，新增告警条件或通知方式时沿用规则与事件模型。

### 6.3 失败响应

| 接口 | 条件与响应 | 数据结果 |
| --- | --- | --- |
| `GET /admin/api-metrics` | 400 `VALIDATION_ERROR`：时间倒置、跨度超过 24 小时、桶大小、路由、方法或分页非法。503 `SERVICE_UNAVAILABLE`：统计存储不可用 | 正常无流量的窗口补零。不可用时不以 0 TPS 代替 |
| `GET /admin/api-alert-rules` | 400 `VALIDATION_ERROR`：分页非法 | 无规则返回空页 |
| `POST /admin/api-alert-rules` | 400 `VALIDATION_ERROR`：路由、指标、阈值、冷却、通道或开关非法，或启用了未配置的邮件通道。409 `BUSINESS_CONFLICT`：相同方法、路由和指标已有启用规则 | 不创建规则 |
| `PATCH /admin/api-alert-rules/{ruleId}` | 400 `VALIDATION_ERROR`：配置无效或启用未配置的邮件通道。404 `RESOURCE_NOT_FOUND`：规则不存在。409 `VERSION_CONFLICT`：版本过期。409 `BUSINESS_CONFLICT`：与其他启用规则冲突 | 不替换规则，不重置原规则冷却 |
| `GET /admin/api-alert-events` | 400 `VALIDATION_ERROR`：规则 ID、时间区间或分页非法。503 `SERVICE_UNAVAILABLE`：事件存储不可用 | 未匹配返回空页 |
| `GET /apistat`（端口 8888） | 405：方法不支持。503：采样数据源不可用 | 使用 HTML 提示。邮件发送失败只更新对应通道为 `FAILED`，原告警仍可查询 |

## 7. 联调与验收

| 场景 | 预期结果 |
| --- | --- |
| 老接口回归 | 四角色登录、品类导航、购物车、下单至收货、旧退款、管理员权限保持基线行为 |
| 充值与提现 | 边界金额、达到门槛、规则变更、奖励部分已花、扣除额超过提现额和失败解冻均可复核 |
| 资金并发 | 重复扣款仅一次，订单双方资金变动一致，支付与超时互斥，退款与结算金额一致，冻结余额不为负 |
| 透支 | 非 VIP 拒绝使用授信，额度边界、应还金额、宽限期、重复计息及还款分配可复核 |
| 积分 | 多渠道规则、批次到期、最早到期优先、重复和乱序事件、退款撤销和兑换并发库存可复核 |
| 监控 | 同一路由不同 ID 聚合。阈值相等不告警，超限触发，冷却生效，邮件失败时业务响应正常 |
| 权限与审计 | 跨账户查询、跨商户审批和越权改规则被拒绝，管理写入有版本检查和审计记录 |

## 订单评论增补（已实现）

兼容现有 V1 订单，沿用 ApiResponse。订单详情页在确认收货后查询本人评价，未评价时开放提交。店铺页无需登录即可查询评论。

| 方法与路径 | 权限 | 入参与返回 |
| --- | --- | --- |
| GET /api/v2/orders/{orderId}/review | 订单顾客 | data 为 Review，未评价时为 null |
| POST /api/v2/orders/{orderId}/review | 订单顾客 | JSON 正文见下，成功返回 Review |
| GET /api/v2/shops/{shopId}/reviews | 公开 | page 默认 1，size 默认 20、上限 100。data 含 items、total、page、size、totalPages、averageRating，按发布时间和编号倒序。无评论时均分为 null |

提交示例

```json
{"rating":4,"content":"送餐准时，汤还是热的。"}
```

Review 返回示例

```json
{"id":101,"rating":4,"content":"送餐准时，汤还是热的。","createdAt":"2026-12-19T07:30:00Z"}
```

- 评分为 1–5 的整数。内容去除首尾空白后长度 1–500，前端按纯文本渲染，不使用 v-html。公开结果不返回顾客、订单编号。提醒用户勿填写个人信息。
- 每张 PAID 且 COMPLETED 的订单可评价一次。相同请求重放返回原评论，改动内容或评分返回 409。未完成或未支付返回 409，无效参数 400，未登录 401，角色错误或非本人 403，订单或店铺不存在 404。
- 提交成功后异步发放评论积分，默认 5 分，按发布时间的 REVIEW_PUBLISHED 规则计算。评分高低不影响奖励。界面显示“评价成功”，实际奖励以积分流水为准。

钱包中 creditLimit 为总额度。管理员策略中 creditLimit 为基础额度，totalCreditLimit 为总额度。creditIncrease 表示实际提额。详见 [还款规则](wallet-backend.md)。


### 钱包控制增量

- W01 有赠金记录时返回 bonusPolicy，含 remaining、threshold、withdrawn、consumed。商家另有 merchantRisk，含 debtLimit、nextCycleAt、excess、deadline、suspended。时间以服务端为准。
- V1 的 DELETE /users/me 和 DELETE /merchants/me 若仅余赠金，返回 409 BONUS_CONFIRMATION_REQUIRED。客户端核对 W01 的 bonusBalance 并询问本人，确认后以查询参数 forfeitBonus 传回两位小数的金额。余额变化则重新确认，成功写 BONUS_FORFEIT 流水。
- M06 GET /admin/wallet-alerts 仅管理员可访问，分页默认 1、20。无告警时返回空页，参数非法返回 400，监控存储异常返回 503。issues 是对账异常说明，deadline 为超限补足期限，未超限时为空。
