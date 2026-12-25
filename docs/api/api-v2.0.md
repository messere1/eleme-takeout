# 轻量级外卖服务平台接口文档 V2.0

| 项目 | 内容 |
| --- | --- |
| 版本与日期 | V2.1（含前端扩展接口），2026-12-15 |
| 课程依据 | 《26271-软件工程中级实践-任务书》第二部分第 1–4 项，第 1–5 页 |
| 实现基线 | `main@bc2c0d8`（含 V2 门店改版与前端模块重构）；既有接口清单见 [现有 API 接口清单](./api-baseline-c7b8484.md) |
| 接口版本 | 现有接口保留 `/api/v1`。新增、改变资金语义及前端扩展接口使用 `/api/v2` |

## 1. 范围与状态

| 任务书 | 对应设计 | 当前状态 |
| --- | --- | --- |
| 二.1 代码重构 | 回归现有接口的路径、权限、字段和业务结果 | 见现有接口清单 |
| 二.2 虚拟钱包 | 余额、交易、充值提现、规则、冻结解冻、VIP 透支和利息 | §3–4 为待实现契约 |
| 二.3 积分管理 | 积分账户、有效期批次、可配置规则、订单抵扣、商城兑换及异步发放 | §4–5 为待实现契约 |
| 二.4 API 监控告警 | 按接口统计 TPS、配置阈值、查询告警及独立浏览器看板 | §6 为待实现契约 |
| 前端扩展 | 红包卡券、评价与商家回复、三方消息会话、评价图片上传 | §7–9 为前端扩展契约，当前由前端接口封装与 `frontend/mock/v2.mjs` 提供联调；后端实现后沿用同一路径与字段 |

充值、提现使用模拟通道。奖励、手续费和授信参数由管理员配置。

§3–6 对应任务书要求；§7–9 为当前前端已实现并被需求文档 V1.1 纳入的扩展能力，二者共同构成前端联调依据。

## 2. 公共协议

- 本地业务入口默认 `http://localhost:8080`。JSON 使用 UTF-8。业务接口使用 `Authorization: Bearer <token>`，从令牌识别角色和调用者。以下新接口表中的路径均相对于 `/api/v2`，监控页面单独注明。
- 新接口资源 ID 为不透明字符串，兼容旧模块的 `orderId`、`userId` 和 `merchantId` 为正整数。金额使用 CNY 十进制定点字符串，例如 `"18.50"`。正金额输入范围为 `0.01` 至 `99999999.99`，拒绝负数、指数形式及超过两位小数。比例使用整数基点，`1000` 表示 10%。费用及利息按分以 HALF_UP 舍入。
- 新接口时间点使用带时区 ISO 8601，例如 `2026-12-07T08:15:30Z`。旧响应继续沿用原时间格式。时间范围采用 `[from,to)`。列表默认 `page=1&size=20`，大小 1–100，返回 `items,page,size,total,totalPages`，空页返回空数组。按时间倒序的列表用唯一 ID 作次级排序键。
- 表中输入字段默认必填，带 `?` 的字段可省略。路径 ID 均必填。读取默认 200，创建默认 201，更新默认 200。已有交易的同键重放返回首次成功时的状态码及业务结果。
- 标记 **K** 的写接口要求 `Idempotency-Key` 请求头，值为 1–128 个可见 ASCII 字符。服务端按角色、调用者、方法和实际目标路径隔离。同键同请求重放，同键异请求返回 409。请求处理中返回可重试的 409。业务记录与幂等结果同事务提交。订单支付、退款、发积分等还须按业务来源编号去重，避免换键重复执行。
- 红包卡券、评价与消息会话等前端扩展接口同样位于 `/api/v2` 下，统一使用本节公共协议、响应包装、幂等与错误码；其字段、规则与失败响应见 §7–9。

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
| 409 | `BUSINESS_CONFLICT` | 订单、商品、提现、退款、红包或评价状态不允许此操作 |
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
| `GET /wallets/me/transactions` | 顾客、商家 | query `type?,from?,to?,page?,size?` | Page of WalletTransaction |
| `GET /wallets/me/transactions/{transactionId}` | 顾客、商家 | — | WalletTransaction，仅交易双方可见 |
| **K** `POST /wallets/me/recharges` | 顾客、商家 | `amount,channel`，课程环境为 `SIMULATED` | Recharge |
| **K** `POST /wallets/me/withdrawals` | 顾客、商家 | `amount,channel`，课程环境为 `SIMULATED` | Withdrawal，初始 `PENDING` |
| `GET /wallets/me/withdrawals/{withdrawalId}` | 顾客、商家 | — | Withdrawal |
| **K** `POST /wallets/me/transfers` | 顾客、商家 | `recipientWalletId,amount` | WalletTransaction。禁止转给自己，转账只用可转本金 |
| **K** `POST /wallets/me/repayments` | 顾客、商家 | `amount` | `transactionId,interestPaid,principalPaid,wallet`。先付利息再还本金，超应还额返回 409 |
| `GET /admin/wallet-rules` | 管理员 | `page?,size?` | Page of WalletRule |
| **K** `POST /admin/wallet-rules` | 管理员 | `minRechargeAmount,bonusAmount,withdrawFeeBps,effectiveFrom` | WalletRule，新版本自生效时刻起供新交易使用 |
| `PATCH /admin/wallets/{walletId}/credit-policy` | 管理员 | `vip,creditLimit,graceDays,dailyInterestBps,expectedVersion` | `vip,creditLimit,graceDays,dailyInterestBps,version` |
| `PATCH /admin/wallets/{walletId}/status` | 管理员 | `status,reason,expectedVersion` | Wallet。支持 `ACTIVE/RESTRICTED`，记录审计 |

### 3.2 对象字段

| 对象 | 字段 |
| --- | --- |
| Wallet | `walletId,currency,status,availableAmount,withdrawableAmount,frozenAmount,bonusBalance,creditLimit,creditUsed,interestDue,nextDueAt,version`。余额含可消费奖励，可提现金额排除奖励、冻结款和透支额度。无待还债务时 `nextDueAt=null` |
| WalletTransaction | `id,type,status,amount,currency,fromWalletId,toWalletId,businessId,relatedTransactionId,createdAt`。类型见下文。资金流水保留出入账双方钱包标识，输出不含对手联系方式。撤销记录关联原流水 |
| Recharge | `id,status,amount,bonusAmount,creditedAmount,ruleVersion,transactionId,createdAt`。模拟充值成功为 `SUCCEEDED` |
| Withdrawal | `id,status,amount,feeAmount,bonusDeducted,netAmount,ruleVersion,transactionId,createdAt,finishedAt`。状态 `PENDING/SUCCEEDED/FAILED`。终态前 `finishedAt` 可为空 |
| WalletRule | `version,minRechargeAmount,bonusAmount,withdrawFeeBps,effectiveFrom,createdAt`。手续费基点 0–9999，奖励可为 0，激励门槛为正数。生效时间唯一，历史版本可查 |

流水类型包括 `RECHARGE/BONUS/WITHDRAWAL/WITHDRAWAL_REVERSAL/TRANSFER/ORDER_PAYMENT/SETTLEMENT_RELEASE/REFUND/REPAYMENT/INTEREST`。状态 `PENDING/SUCCEEDED/FAILED`，只有已提交的分录影响账本。平台通道使用对应平台清算钱包记账。

### 3.3 账务与异常

1. 单笔充值每满一次门槛发放一份赠金，不足门槛的余数不跨笔累计，同一交易锁定规则版本。充值本金和奖励按关联批次分开记账。
2. 提现只从可提现本金扣减，先按充值先后分摊本金，再按对应批次的提现本金比例扣回尚存奖励。已消费奖励对应部分从本次提现额扣回，不足以覆盖扣回及手续费则拒绝提现。分摊尾差在批次耗尽时一次结清。手续费以提现申请额按保存的提现规则计算，`netAmount = amount - feeAmount - 已消费奖励扣回额`。余额中的奖励扣减也计入 `bonusDeducted`，但不再从净额重复扣。提现受理后冻结款项，失败时恢复本金及奖励，成功后形成结算流水。
3. 转账的双边余额和流水一次提交。资金变更采用锁或版本校验。余额不足、钱包受限或目标不存在时不发生部分入账。受限钱包可查询、接收退款和还款，禁止转出、充值、提现及下单支付。
4. VIP 仅可在订单付款时使用剩余授信，禁止以授信转出或提现。每笔透支记录剩余本金、宽限期、到期时点和合同利率快照。宽限期内免息，逾期按每日未还本金计单利，按 UTC 自然日结算，首个计息日为到期后的下一自然日，每笔债务每天最多计提一次。管理员降低额度不得低于已用额度，冻结新授信不免除存量债务。允许额度 0，宽限期 1–365 天，日利率范围 0–1000 基点作为接口校验上限，实际产品政策由组内评审确定。
5. 领域对象 `VirtualWallet` 持有余额、冻结、授信等不变量。应用服务负责事务与跨域编排，Repository 持久化，Controller 暴露 HTTP DTO。架构实现细节另在系统设计报告展开。

### 3.4 失败响应

| 接口 | 条件与响应 | 数据结果 |
| --- | --- | --- |
| `GET /wallets/me` | 404 `RESOURCE_NOT_FOUND`：账户尚无钱包记录 | 查询无写入。已开户、零余额返回 200 |
| `GET /wallets/me/transactions` | 400 `VALIDATION_ERROR`：交易类型、时间区间、分页无效。404 `RESOURCE_NOT_FOUND`：本人钱包不存在 | 无匹配流水返回空页 |
| `GET /wallets/me/transactions/{transactionId}` | 404 `RESOURCE_NOT_FOUND`：流水不存在。403 `FORBIDDEN`：本人不是交易任一方 | 不返回该流水 |
| `POST /wallets/me/recharges` | 400 `VALIDATION_ERROR`：金额或通道不合法。404 `RESOURCE_NOT_FOUND`：钱包不存在。409 `WALLET_RESTRICTED`：钱包受限。503 `SERVICE_UNAVAILABLE`：通道或有效配置不可用 | 未完成时不增加本金或奖励。未达到奖励门槛时正常充值，奖励为 0 |
| `POST /wallets/me/withdrawals` | 400 `VALIDATION_ERROR`：金额或通道不合法。404 `RESOURCE_NOT_FOUND`：钱包不存在。409 `WALLET_RESTRICTED`：账户受限。409 `INSUFFICIENT_FUNDS`：可提现本金不足。409 `BUSINESS_CONFLICT`：扣除费用和奖励后净额不为正。503 `SERVICE_UNAVAILABLE`：受理前通道或配置不可用 | 拒绝受理时不冻结。已受理后通道明确失败，详情返回 200、`status=FAILED`，本金和奖励恢复一次并记录冲正 |
| `GET /wallets/me/withdrawals/{withdrawalId}` | 404 `RESOURCE_NOT_FOUND`：提现不存在。403 `FORBIDDEN`：非本人提现 | 不返回该提现 |
| `POST /wallets/me/transfers` | 400 `VALIDATION_ERROR`：金额、目标标识不合法或向本人转账。404 `RESOURCE_NOT_FOUND`：任一钱包不存在。409 `WALLET_RESTRICTED`：出账或收账钱包受限。409 `INSUFFICIENT_FUNDS`：可转本金不足 | 本金、对方余额、流水均无变更 |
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
| Quote | `quoteId,orderId,orderAmount,pointsToUse,pointsDiscount,payableAmount,ruleVersion,expiresAt`。报价至多有效五分钟且早于或等于订单支付截止 |
| Payment | `paymentId,orderId,orderStatus,paymentStatus,orderAmount,pointsUsed,pointsDiscount,paidAmount,walletTransactionId,paidAt` |
| RefundSettlement | `refundId,orderId,status,amount,reason,walletRefundedAmount,pointsReturned,refundTransactionId,createdAt,handledAt`。申请额以实际钱包已付金额为上限。未批准时到账金额及退回积分为零 |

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
- 订单完成前退款从订单冻结款扣回，完成后从商家可用本金扣回。资金不足返回 409 并保持待处理，管理员可依据对账结果重试。原支付中的本金返回可用本金，奖励返回奖励余额，授信部分优先冲还对应未偿本金，已归还部分回本金。部分退款按原支付构成比例回退，末笔补齐尾差。
- 积分按累计已退实付金额比例退回，末笔全额退款补齐。沿用抵扣时原批次有效期，审批时已过期的部分不恢复可用。对订单奖励按同一比例撤销。已花掉的奖励记为待冲抵积分，后续获得时优先冲抵。
- 钱包订单调用 V1 支付、确认、退款申请、退款审批或管理员直接改状态时返回 409 `BUSINESS_CONFLICT`，保持原账务和订单状态。存量订单调用 V2 结算流程也返回 409。关联钱包仍有余额、冻结、负债或待处理交易时，注销返回 409 `BUSINESS_CONFLICT`，保留账户。

### 4.1 失败响应

| 接口 | 条件与响应 | 数据结果 |
| --- | --- | --- |
| `POST /orders/{orderId}/checkout-quotes` | 400 `VALIDATION_ERROR`：积分为负、超抵扣上限或换算为零（请求使用正积分时）。403 `FORBIDDEN`：非本人。404 `RESOURCE_NOT_FOUND`：订单不存在。409 `BUSINESS_CONFLICT`：订单已支付、已超支付期限、已取消或为旧结算模式。409 `INSUFFICIENT_POINTS`：可用积分不足。503 `SERVICE_UNAVAILABLE`：请求抵扣时找不到有效规则 | 不生成报价，不扣款、不锁积分 |
| `POST /orders/{orderId}/payments` | 400 `VALIDATION_ERROR`：支付方式或报价标识非法。403 `FORBIDDEN`：非本人订单。404 `RESOURCE_NOT_FOUND`：订单、报价或钱包不存在。409 `QUOTE_EXPIRED`：报价过期或与此订单不匹配。409 `BUSINESS_CONFLICT`：订单不可支付、已由不同请求支付或支付与取消竞争失败。409 `WALLET_RESTRICTED`：任一钱包受限。409 `INSUFFICIENT_POINTS`：积分因到期或并发消费不足。409 `INSUFFICIENT_FUNDS`：余额与可用授信不足 | 订单、资金、冻结款和积分均不发生部分更新 |
| `POST /orders/{orderId}/confirm` | 403 `FORBIDDEN`：非本人。404 `RESOURCE_NOT_FOUND`：订单不存在。409 `BUSINESS_CONFLICT`：尚未送达、已经确认或结算模式不符。500 `INTERNAL_ERROR`：结算记录缺失或冻结账不平 | 不完成订单、不解冻、不发放积分。原键重放已成功确认结果 |
| `POST /orders/{orderId}/refunds` | 400 `VALIDATION_ERROR`：金额、原因或凭证不合规。403 `FORBIDDEN`：非本人。404 `RESOURCE_NOT_FOUND`：订单不存在。409 `BUSINESS_CONFLICT`：未支付、结算模式不符，或待审与已批准金额之和加本次超过实付 | 不生成退款单，不发生资金或积分变更 |
| `GET /refunds`、`GET /merchant/refunds`、`GET /admin/refunds` | 400 `VALIDATION_ERROR`：订单编号、状态或分页非法 | 有效筛选无结果时返回空页，仅在授权范围内筛选 |
| `GET /refunds/{refundId}` | 404 `RESOURCE_NOT_FOUND`：退款不存在。403 `FORBIDDEN`：既非本人、本店，也非管理员 | 不返回退款明细 |
| `PATCH /merchant/refunds/{refundId}`、`PATCH /admin/refunds/{refundId}` | 400 `VALIDATION_ERROR`：决策非法。404 `RESOURCE_NOT_FOUND`：退款不存在。商家处理他店退款返回 403 `FORBIDDEN`。409 `BUSINESS_CONFLICT`：已处理或并发审批失败。409 `INSUFFICIENT_FUNDS`：商家可用于退款的资金不足。500 `INTERNAL_ERROR`：账务记录缺失或不平 | 失败不产生资金或积分流水。资金不足时保持待审。驳回成功时状态为 `REJECTED`，金额及积分均不变 |

## 5. 积分管理

### 5.1 接口

| 方法及路径 | 角色 | 请求 | 成功 data |
| --- | --- | --- | --- |
| `GET /points/me` | 顾客 | — | `availablePoints,pendingOffsetPoints,expiringPoints,nextExpiryAt`。即将到期口径为未来 30 天 |
| `GET /points/me/entries` | 顾客 | `type?,from?,to?,page?,size?` | Page of PointEntry |
| `GET /points/me/lots` | 顾客 | `page?,size?` | Page of PointLot，按过期时间升序 |
| `GET /points/mall/items` | 顾客 | `page?,size?` | Page of MallItem，可兑换商品 |
| **K** `POST /points/mall/redemptions` | 顾客 | `itemId,quantity`，数量为正整数 | Redemption |
| `GET /points/mall/redemptions` | 顾客 | `page?,size?` | Page of Redemption，仅本人 |
| `GET /admin/point-rules` | 管理员 | `kind?,channel?,page?,size?` | Page of PointRule，含历史版本 |
| **K** `POST /admin/point-rules` | 管理员 | PointRule 写入字段 | PointRule |
| `PATCH /admin/point-rules/{ruleId}` | 管理员 | `enabled,expectedVersion` | PointRule，新版本即时生效，保留历史 |
| **K** `POST /admin/points/mall/items` | 管理员 | `name,pointsPrice,stock,enabled,kind?,couponAmount?,minSpend?,validDays?` | MallItem |
| `PATCH /admin/points/mall/items/{itemId}` | 管理员 | `name,pointsPrice,stock,enabled,expectedVersion,kind?,couponAmount?,minSpend?,validDays?` | MallItem |

### 5.2 字段与规则

| 对象 | 字段 |
| --- | --- |
| PointEntry | `id,type,delta,balanceAfter,businessId,ruleVersion,createdAt`。类型 `EARN/SPEND/EXPIRE/RETURN/REVOKE/OFFSET`。数量为整数，`delta` 可正可负 |
| PointLot | `id,sourceEntryId,grantedPoints,remainingPoints,expiresAt`。已用或已过期批次不计入可用积分 |
| PointRule | `ruleId,version,kind,channel,enabled,effectiveFrom,effectiveTo,priority,config`。创建时由服务端生成 ID 和版本。同渠道有效期可重叠，由 `priority` 较大者优先，同优先级取较新版本 |
| MallItem | `itemId,name,pointsPrice,stock,enabled,version,kind?,couponAmount?,minSpend?,validDays?`。名称 1–80 字符，积分单价正整数，库存非负整数。红包类商品 `kind=COUPON` 时扩展 `couponAmount`（正金额字符串）、`minSpend`（非负金额字符串，0 表示无门槛）、`validDays`（1–3650 天，默认 30） |
| Redemption | `id,itemId,itemName,quantity,usedPoints,status,createdAt,coupon?`。扣除库存及积分后为 `SUCCEEDED`；兑换红包类商品成功时 `coupon` 为新生成的红包对象 |

- `kind=EARN` 时渠道为 `ORDER_COMPLETED/REVIEW_PUBLISHED/CAMPAIGN_COMPLETED`。配置字段 `fixedPoints,pointsPerYuan,validDays`，前两项非负整数，至少一项大于零，有效期 1–3650 天。订单按实付金额乘兑换比例向下取整，再加固定积分，评论和活动使用固定积分。活动可借助规则生效窗口和优先级调整。评论及活动来源仅由相应业务模块产生。
- `kind=REDEEM` 时渠道为 `ORDER_CHECKOUT`。配置字段 `pointsPerYuan,maxDiscountBps`，转换比率为正整数，比例上限 0–9999。抵扣额按分向下取整且至少保留 0.01 元应付。请求积分超过限额或换算为零时返回 400，余额不足返回 409。商城消费以商城商品积分价为准。
- 商城商品可为红包类：`kind=COUPON` 时配置 `couponAmount,minSpend,validDays`；兑换成功除生成 `Redemption` 外，同时生成 `status=UNUSED,source=POINTS` 的红包并通过 `Redemption.coupon` 返回。红包的核销与使用规则见 §7。
- 扣减时按 `expiresAt ASC,id ASC` 优先使用最早到期批次。在提交事务内复核批次有效期和余量。批次到期即失去可用性，定时任务补登记过期流水。商城库存及积分须同时变更，库存不足、下架或积分不足时均无部分扣减。
- 积分模块集中维护规则和账本。业务异步事件字段为 `eventId,eventType,businessId,userId,occurredAt,eligiblePaidAmount`，金额仅订单完成事件适用。以事件 ID 和业务来源组合去重。事件入库与订单提交同事务，消费失败可重试，重复投递无二次到账。规则按业务发生时间匹配，`expiresAt` 依规则有效期和发生时点生成。退款先于发放事件到达时，按已核准退款后的应发净额结算。内部事件不开放给浏览器。

### 5.3 失败响应

| 接口 | 条件与响应 | 数据结果 |
| --- | --- | --- |
| `GET /points/me` | 适用公共错误 | 从未获得积分时返回 200，数量为 0，`nextExpiryAt=null` |
| `GET /points/me/entries` | 400 `VALIDATION_ERROR`：流水类型、时间区间或分页非法 | 无流水返回空页 |
| `GET /points/me/lots`、`GET /points/mall/items`、`GET /points/mall/redemptions` | 400 `VALIDATION_ERROR`：分页非法 | 无匹配项返回空页 |
| `POST /points/mall/redemptions` | 400 `VALIDATION_ERROR`：商品 ID、数量或总积分计算超范围。404 `RESOURCE_NOT_FOUND`：商品不存在。409 `BUSINESS_CONFLICT`：商品已下架或库存不足。409 `INSUFFICIENT_POINTS`：有效积分不足 | 不扣库存、不扣积分、不生成兑换记录 |
| `GET /admin/point-rules` | 400 `VALIDATION_ERROR`：规则类型、渠道、组合或分页非法 | 无匹配规则返回空页 |
| `POST /admin/point-rules` | 400 `VALIDATION_ERROR`：类型与渠道不匹配、起止范围非法、缺配置或比例及有效期超限 | 不创建规则 |
| `PATCH /admin/point-rules/{ruleId}` | 400 `VALIDATION_ERROR`：开关或版本参数非法。404 `RESOURCE_NOT_FOUND`：规则不存在。409 `VERSION_CONFLICT`：版本过期 | 规则版本及当前生效状态不变 |
| `POST /admin/points/mall/items` | 400 `VALIDATION_ERROR`：名称、单价、库存或开关非法 | 不创建商品 |
| `PATCH /admin/points/mall/items/{itemId}` | 400 `VALIDATION_ERROR`：名称、单价、库存、开关或版本参数非法。404 `RESOURCE_NOT_FOUND`：商品不存在。409 `VERSION_CONFLICT`：版本过期 | 商品和库存不变 |

发放事件重复时确认已处理，不新增流水。没有适用奖励规则时记为无需发放，可正常结束消费。持久化失败时回滚并重试。事件格式错误或重试耗尽时记录失败和业务编号，待人工核查，不写入部分积分。

## 6. API 监控告警

### 6.1 统计与展示

- 统计键使用 HTTP 方法和路由模板，例如 `POST /api/v2/orders/{orderId}/payments`。以完成的 HTTP 请求数计 TPS，包含业务接口 2xx、4xx、5xx，每请求计一次。排除静态文件、看板、预检及未解析到业务路由的请求。
- 使用 UTC 固定窗口。单秒 TPS 为该秒完成数，`avgTps=count / bucketSeconds`，`peakTps` 为桶内单秒峰值。空桶补零。告警以单秒 TPS 严格大于阈值触发。同规则在冷却时间内不重复通知，持续超限可在冷却后通知下一次。
- 启动独立的内嵌 HTTP 服务并绑定回环地址。课程看板地址为 `http://127.0.0.1:8888/apistat`，返回 UTF-8 HTML，按路由展示 TPS 折线和请求/错误统计表。默认仅本机可达。若需共享，通过受控入口接入管理员认证。统计标签和通知不包含请求体、原始 URL 参数、令牌或联系方式。

### 6.2 查询与配置

| 方法及路径 | 角色 | 请求 | 成功 data |
| --- | --- | --- | --- |
| `GET /admin/api-metrics` | 管理员 | `from?,to?,method?,route?,bucketSeconds?,page?,size?`。默认最近 15 分钟、60 秒桶，支持 1/10/60/300 秒桶 | Page of MetricBucket |
| `GET /admin/api-alert-rules` | 管理员 | `page?,size?` | Page of AlertRule |
| **K** `POST /admin/api-alert-rules` | 管理员 | AlertRule 写入字段 | AlertRule |
| `PATCH /admin/api-alert-rules/{ruleId}` | 管理员 | AlertRule 写入字段及 `expectedVersion` | AlertRule。禁用用 `enabled=false` |
| `GET /admin/api-alert-events` | 管理员 | `ruleId?,from?,to?,page?,size?` | Page of AlertEvent |

| 对象 | 字段 |
| --- | --- |
| MetricBucket | `method,route,bucketStart,bucketSeconds,requestCount,clientErrorCount,serverErrorCount,avgTps,peakTps` |
| AlertRule | `ruleId,version,method,route,metric,threshold,cooldownSeconds,channels,enabled`。标识和版本由服务端生成。首期 `metric=TPS`，整数阈值 ≥1，冷却 1–86400 秒。通道可选 `LOG/EMAIL`，至少一个。路由须为已注册接口 |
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

## 7. 红包卡券（前端扩展）

> 本节为当前前端已实现的红包卡券契约，由 `frontend/src/api/v2/coupons.js` 调用、`frontend/mock/v2.mjs` 联调；后端实现后沿用本节路径与字段。统一遵循 §2 公共协议。

### 7.1 接口

| 方法及路径 | 角色 | 请求 | 成功 data |
| --- | --- | --- | --- |
| `GET /coupons` | 顾客 | `status?,page?,size?` | Page of Coupon，仅本人；`status` 可取 `UNUSED/USED/EXPIRED` |
| **K** `POST /coupons/{couponId}/use` | 顾客 | `orderId` 正整数 | Coupon，状态置为 `USED`，回填 `usedOrderId,usedAt` |

### 7.2 对象字段

| 对象 | 字段 |
| --- | --- |
| Coupon | `couponId,title,amount,minSpend,status,source,expiresAt,createdAt,usedOrderId?,usedAt?`。`status`：已核销为 `USED`；未核销且当前时间超过 `expiresAt` 展示为 `EXPIRED`；其余为 `UNUSED`。`source` 固定 `POINTS`；`minSpend=0` 表示无门槛 |
| MallItem（红包类） | 在 §5.2 MallItem 字段基础上扩展 `kind=COUPON,couponAmount,minSpend,validDays`；`couponAmount` 为正金额字符串，`validDays` 为 1–3650 天 |
| Redemption.coupon | 兑换红包类商品成功时返回的红包对象，结构同 Coupon |

### 7.3 规则与失败响应

- 列表排序：`UNUSED` 按 `expiresAt` 升序；`USED/EXPIRED` 按 `createdAt` 降序。
- 红包仅由积分商城兑换产生，不可提现、转让或叠加。收银台按 `minSpend ≤ 订单金额` 过滤并单选一张；抵扣金额为 `min(订单金额, amount)`，实付金额为 `max(0, 订单金额 - 抵扣金额)`。核销与 V1 支付为两次请求，核销失败必须中止支付。
- 核销成功后状态置 `USED` 并记录订单号；重复核销、已过期或并发核销失败返回 409 `BUSINESS_CONFLICT`；失败不改变红包状态。

| 接口 | 条件与响应 | 数据结果 |
| --- | --- | --- |
| `GET /coupons` | 400 `VALIDATION_ERROR`：状态或分页非法 | 有效筛选无结果返回空页 |
| `POST /coupons/{couponId}/use` | 400 `VALIDATION_ERROR`：缺少或非法 `orderId`。403 `FORBIDDEN`：非本人红包。404 `RESOURCE_NOT_FOUND`：红包不存在。409 `BUSINESS_CONFLICT`：红包已使用、已过期或并发核销失败 | 失败不改变红包状态；成功后写入 `usedOrderId,usedAt` |

## 8. 评价与商家回复（前端扩展）

> 本节为当前前端已实现的评价契约，由 `frontend/src/api/v2/reviews.js` 调用、`frontend/mock/v2.mjs` 联调；统一遵循 §2 公共协议。

### 8.1 接口

| 方法及路径 | 角色 | 请求 | 成功 data |
| --- | --- | --- | --- |
| `GET /shops/{shopId}/reviews` | 公开 | `page?,size?,score?` | 分页对象附加 `summary`：`{summary,items,page,size,total,totalPages}`，按 `createdAt` 倒序 |
| `GET /reviews/tags` | 公开 | — | `string[]` 评价标签列表 |
| `GET /orders/{orderId}/review` | 订单顾客 | — | Review 或 `null`（未评价） |
| **K** `POST /orders/{orderId}/review` | 订单顾客 | `score,content,tags?,anonymous?,images?` | Review，创建成功 201 |
| `GET /orders/review-status` | 顾客 | `orderIds`（逗号分隔正整数） | `{ [orderId]: { reviewed,reviewId?,completedAt? } }` |
| `POST /reviews/images` | 顾客 | `multipart/form-data`，文件字段 `file` | `{ url }`；支持 JPG/PNG/WebP，单张 ≤5MB |
| `GET /merchant/reviews` | 商家 | `shopId?,pending?,score?,page?,size?` | 分页对象附加 `summary`，仅本店评价 |
| **K** `POST /merchant/reviews/{reviewId}/reply` | 商家 | `content` 1–200 字 | Review（更新 `reply`） |

评价图片上传返回的 `url` 可通过 `GET /api/v2/uploads/{name}` 读取（当前由本地 mock 提供，后端实现时可映射为静态资源路径）。

### 8.2 对象字段

| 对象 | 字段 |
| --- | --- |
| Review | `reviewId,orderId,shopId,userId,userName,score,tags,content,anonymous,images,createdAt,reply`。`score` 为 1–5 整数；`content` 5–500 字；`tags` 最多 5 个；`images` 最多 3 个 URL；`anonymous=true` 时对外展示匿名用户；`reply` 为 ReviewReply 或 `null` |
| ReviewReply | `content,createdAt`。`content` 1–200 字；每条评价至多一个回复对象，可在再次提交时更新 |
| ReviewSummary | `total,avgScore,counts,repliedCount,tags`。`avgScore` 保留一位小数；`counts` 为 1–5 星分布；`repliedCount` 为已回复条数 |
| ReviewStatus | `{ reviewed,reviewId?,completedAt? }`，按 `orderId` 索引 |

### 8.3 规则与失败响应

- 一单一评：`orderId` 唯一，重复提交返回 409；评价对象仅在订单评价成功后生成。
- 评价标签来自 `GET /reviews/tags`；图片先通过 `POST /reviews/images` 上传取得 `url`，再随评价的 `images` 字段提交。
- 订单完成（`COMPLETED`）后 7 天内且未评价的订单可评价；前端依据 `review-status` 展示评价入口，超时关闭。
- 商家仅可查看和回复本店评价；回复更新后在店铺评价列表与评价结果中展示。

| 接口 | 条件与响应 | 数据结果 |
| --- | --- | --- |
| `GET /shops/{shopId}/reviews` | 400 `VALIDATION_ERROR`：分页或 `score` 非法。404 `RESOURCE_NOT_FOUND`：店铺不存在 | 无评价时 `summary.total=0`，`items` 为空 |
| `GET /orders/{orderId}/review` | 未评价返回 200 且 `data=null`；订单不存在返回 404 | 查询无写入 |
| `POST /orders/{orderId}/review` | 400 `VALIDATION_ERROR`：评分、正文、标签或图片超限。403 `FORBIDDEN`：非本人订单。404 `RESOURCE_NOT_FOUND`：订单不存在。409 `BUSINESS_CONFLICT`：该订单已评价 | 失败不创建评价 |
| `POST /reviews/images` | 400 `VALIDATION_ERROR`：缺少文件或超过 5MB。415 `UNSUPPORTED_MEDIA_TYPE`：非 JPG/PNG/WebP | 失败不保存图片 |
| `GET /merchant/reviews` | 400 `VALIDATION_ERROR`：分页或筛选非法。403 `FORBIDDEN`：非商家 | 无评价返回空页与零概览 |
| `POST /merchant/reviews/{reviewId}/reply` | 400 `VALIDATION_ERROR`：内容为空或超过 200 字。403 `FORBIDDEN`：非本店评价。404 `RESOURCE_NOT_FOUND`：评价不存在 | 失败不更新回复 |

## 9. 消息会话（前端扩展）

> 本节为当前前端已实现的三方消息契约，由 `frontend/src/api/v2/chat.js` 调用、`frontend/mock/v2.mjs` 联调；统一遵循 §2 公共协议。

### 9.1 接口

| 方法及路径 | 角色 | 请求 | 成功 data |
| --- | --- | --- | --- |
| `GET /chat/conversations` | 顾客·商家·骑手 | `role?,page?,size?` | Page of Conversation；按角色过滤，按 `lastAt` 倒序 |
| `POST /chat/conversations` | 顾客 | `orderId,peerRole,orderNo?,shopId?,shopName?,riderId?,peerName?` | Conversation；`peerRole` 取 `MERCHANT/RIDER`，新建返回 201，复用已有会话返回 200 且 `reused=true` |
| `GET /chat/conversations/{id}` | 会话参与方 | — | Conversation |
| `GET /chat/conversations/{id}/messages` | 会话参与方 | `afterId?,page?,size?` | Page of Message；传 `afterId` 时仅返回该消息之后的新消息 |
| **K** `POST /chat/conversations/{id}/messages` | 会话参与方 | `content,role` | Message；`content` 1–500 字，`role` 取 `CUSTOMER/MERCHANT/RIDER` |
| **K** `POST /chat/conversations/{id}/read` | 会话参与方 | 空体 | `{ unread: 0 }` |
| `GET /chat/unread-count` | 顾客·商家·骑手 | `role?` | `{ total }` 当前角色未读消息总数 |

### 9.2 对象字段

| 对象 | 字段 |
| --- | --- |
| Conversation | `id,orderId,orderNo,shopId,shopName,peerRole,peerName,riderId?,online,unread,lastMessage,lastAt,reused?`。会话按对端身份唯一：`peerRole=MERCHANT` 以 `shopId` 标识、`peerRole=RIDER` 以 `riderId` 标识；同一对端不同订单复用会话，仅更新最近订单上下文与 `lastMessage,lastAt` |
| Message | `id,senderRole,senderName,content,createdAt`。`senderRole` 取 `CUSTOMER/MERCHANT/RIDER`；按时间正序返回 |
| UnreadCount | `total`。当前角色所有会话未读数之和 |

### 9.3 规则与失败响应

- 会话列表按角色过滤：顾客查看全部会话，商家仅查看 `peerRole=MERCHANT`，骑手仅查看 `peerRole=RIDER`；按 `lastAt` 倒序，未读数合并统计。
- 同一对端（商家或骑手）复用同一会话，不因订单不同重复创建；消息仅会话参与方可访问。
- 发送成功后更新会话的 `lastMessage,lastAt`；进入会话上报已读后 `unread` 清零；前端每 2 秒以 `afterId` 增量拉取消息，每 15 秒刷新未读角标。

| 接口 | 条件与响应 | 数据结果 |
| --- | --- | --- |
| `GET /chat/conversations`、`GET /chat/unread-count` | 400 `VALIDATION_ERROR`：`role`、分页非法。401 未认证 | 无会话返回空页，未读为 0 |
| `POST /chat/conversations` | 400 `VALIDATION_ERROR`：`orderId` 非正整数或 `peerRole` 非法。403 `FORBIDDEN`：操作他人订单。404 `RESOURCE_NOT_FOUND`：关联订单不存在 | 失败不新建会话 |
| `GET /chat/conversations/{id}`、`GET /chat/conversations/{id}/messages` | 403 `FORBIDDEN`：非会话参与方。404 `RESOURCE_NOT_FOUND`：会话不存在 | 不返回会话或消息 |
| `POST /chat/conversations/{id}/messages` | 400 `VALIDATION_ERROR`：内容为空、超过 500 字或 `role` 非法。403 `FORBIDDEN`：非会话参与方。404 `RESOURCE_NOT_FOUND`：会话不存在 | 失败不写入消息 |
| `POST /chat/conversations/{id}/read` | 403 `FORBIDDEN`：非会话参与方。404 `RESOURCE_NOT_FOUND`：会话不存在 | 失败不改变未读数 |

## 10. 联调与验收

| 场景 | 预期结果 |
| --- | --- |
| 老接口回归 | 四角色登录、品类导航、购物车、下单至收货、旧退款、管理员权限保持基线行为 |
| 充值与提现 | 边界金额、达到门槛、规则变更、奖励部分已花、扣除额超过提现额和失败解冻均可复核 |
| 资金并发 | 重复扣款仅一次，转账双方一致，支付与超时互斥，退款与结算金额一致，冻结余额不为负 |
| 透支 | 非 VIP 拒绝使用授信，额度边界、应还金额、宽限期、重复计息及还款分配可复核 |
| 积分 | 多渠道规则、批次到期、最早到期优先、重复和乱序事件、退款撤销和兑换并发库存可复核 |
| 监控 | 同一路由不同 ID 聚合。阈值相等不告警，超限触发，冷却生效，邮件失败时业务响应正常 |
| 权限与审计 | 跨账户查询、跨商户审批和越权改规则被拒绝，管理写入有版本检查和审计记录 |
| 红包卡券 | 积分商城兑换红包进入卡券页，状态按可用/已使用/已过期展示；收银台按门槛过滤并一单一券；核销后状态变为 `USED` 并绑定订单；重复核销或过期返回 409 |
| 评价与商家回复 | 一单一评；5 星评分、标签、5–500 字正文、匿名、最多 3 张图片；7 天评价窗口；商家回复 1–200 字后顾客可见；重复评价返回 409 |
| 消息会话 | 会话按对端身份唯一、跨订单复用；`afterId` 增量拉取；消息 1–500 字；已读清零与未读角标；角色与会话隔离 |
