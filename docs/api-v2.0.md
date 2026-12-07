# 轻量级外卖服务平台接口文档 V2.0

| 项目 | 内容 |
| --- | --- |
| 版本与日期 | V2.0 设计评审稿，2026-12-07 |
| 课程依据 | 《26271-软件工程中级实践-任务书》第二部分第 1–4 项，第 1–5 页 |
| 实现基线 | `main@c7b8484`，见 [现有 API 接口清单](./api-baseline-c7b8484.md) |
| 接口版本 | 现有接口保留 `/api/v1`。新增和改变资金语义的接口使用 `/api/v2` |
| 适用对象 | 前端、后端、测试和课程验收人员 |

## 1. 范围与状态

| 任务书 | 对应设计 | 当前状态 |
| --- | --- | --- |
| 二.1 代码重构 | 以现有 HTTP 契约做回归，保持未变更接口的路径、权限、字段和结果语义 | 重构以回归验证为准 |
| 二.2 虚拟钱包 | 余额、交易、充值提现、规则、冻结解冻、VIP 透支和利息 | §3–4 为待实现契约 |
| 二.3 积分管理 | 积分账户、有效期批次、可配置规则、订单抵扣、商城兑换及异步发放 | §4–5 为待实现契约 |
| 二.4 API 监控告警 | 按接口统计 TPS、配置阈值、查询告警及独立浏览器看板 | §6 为待实现契约 |

文中比例、限额、接口路径、状态名及结算时点属于项目设计。任务书中的“满 1000 赠 100”和“提现收 10%”作为配置示例。充值提现默认采用课程模拟通道。若接入真实通道，需要另行评审回调签名、渠道对账和失败补偿。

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
| 400 | `VALIDATION_ERROR` | 语法、必填字段、枚举、分页或必需请求头不合法 |
| 401 | `AUTH_REQUIRED` / `AUTH_INVALID` / `AUTH_EXPIRED` | 缺失或无效身份 |
| 403 | `FORBIDDEN` | 角色或资源归属不符 |
| 404 | `RESOURCE_NOT_FOUND` | 资源不存在 |
| 409 | `BUSINESS_CONFLICT` | 订单、商品、提现或退款状态不允许此操作 |
| 409 | `IDEMPOTENCY_CONFLICT` / `REQUEST_IN_PROGRESS` | 同键不同内容或首笔仍在处理 |
| 409 | `INSUFFICIENT_FUNDS` / `WALLET_RESTRICTED` | 余额或额度不足、账户受限 |
| 409 | `INSUFFICIENT_POINTS` / `QUOTE_EXPIRED` / `VERSION_CONFLICT` | 积分不足、结算报价失效、配置版本冲突 |
| 500 / 503 | `INTERNAL_ERROR` / `SERVICE_UNAVAILABLE` | 未知异常或依赖暂不可用。交付结果未知时用原幂等键查询或重试 |

失败返回非空 `traceId`。字段错误可放在 `data.fieldErrors`。响应、日志和指标标签都应避免暴露密码、令牌、完整联系方式、地址和底层异常细节。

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

1. 充值按达到门槛时一次性发放的固定奖励计算，同一交易锁定规则版本。充值本金和奖励按关联批次分开记账。
2. 提现只从可提现本金扣减，先按充值先后分摊本金，再按对应批次的提现本金比例扣回尚存奖励。已消费奖励对应部分从本次提现额扣回，不足以覆盖扣回及手续费则拒绝提现。分摊尾差在批次耗尽时一次结清。手续费以提现申请额按保存的提现规则计算，`netAmount = amount - feeAmount - 已消费奖励扣回额`。余额中的奖励扣减也计入 `bonusDeducted`，但不再从净额重复扣。提现受理后冻结款项，失败时恢复本金及奖励，成功后形成结算流水。
3. 转账的双边余额和流水一次提交。资金变更采用锁或版本校验。余额不足、钱包受限或目标不存在时不发生部分入账。受限钱包可查询、接收退款和还款，禁止转出、充值、提现及下单支付。
4. VIP 仅可在订单付款时使用剩余授信，禁止以授信转出或提现。每笔透支记录剩余本金、宽限期、到期时点和合同利率快照。宽限期内免息，逾期按每日未还本金计单利，按 UTC 自然日结算，首个计息日为到期后的下一自然日，每笔债务每天最多计提一次。管理员降低额度不得低于已用额度，冻结新授信不免除存量债务。允许额度 0，宽限期 1–365 天，日利率范围 0–1000 基点作为接口校验上限，实际产品政策由组内评审确定。
5. 领域对象 `VirtualWallet` 持有余额、冻结、授信等不变量。应用服务负责事务与跨域编排，Repository 持久化，Controller 暴露 HTTP DTO。架构实现细节另在系统设计报告展开。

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
- 服务端根据支付来源隔离 V1/V2 流程。V1 的旧支付入口须在 V2 钱包启用后禁止为钱包订单绕过扣款。旧确认、退款审批和管理员直接改状态接口对 V2 订单应拒绝绕过账务的写入。关联钱包仍有余额、冻结、负债或待处理交易时，注销返回 409。普通商品、购物车和配送读取仍使用原接口。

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
| **K** `POST /admin/points/mall/items` | 管理员 | `name,pointsPrice,stock,enabled` | MallItem |
| `PATCH /admin/points/mall/items/{itemId}` | 管理员 | `name,pointsPrice,stock,enabled,expectedVersion` | MallItem |

### 5.2 字段与规则

| 对象 | 字段 |
| --- | --- |
| PointEntry | `id,type,delta,balanceAfter,businessId,ruleVersion,createdAt`。类型 `EARN/SPEND/EXPIRE/RETURN/REVOKE/OFFSET`。数量为整数，`delta` 可正可负 |
| PointLot | `id,sourceEntryId,grantedPoints,remainingPoints,expiresAt`。已用或已过期批次不计入可用积分 |
| PointRule | `ruleId,version,kind,channel,enabled,effectiveFrom,effectiveTo,priority,config`。创建时由服务端生成 ID 和版本。同渠道有效期可重叠，由 `priority` 较大者优先，同优先级取较新版本 |
| MallItem | `itemId,name,pointsPrice,stock,enabled,version`。名称 1–80 字符，积分单价正整数，库存非负整数 |
| Redemption | `id,itemId,itemName,quantity,usedPoints,status,createdAt`。扣除库存及积分后为 `SUCCEEDED` |

- `kind=EARN` 时渠道为 `ORDER_COMPLETED/REVIEW_PUBLISHED/CAMPAIGN_COMPLETED`。配置字段 `fixedPoints,pointsPerYuan,validDays`，前两项非负整数，至少一项大于零，有效期 1–3650 天。订单按实付金额乘兑换比例向下取整，再加固定积分，评论和活动使用固定积分。活动可借助规则生效窗口和优先级调整。评论及活动来源仅由相应业务模块产生。
- `kind=REDEEM` 时渠道为 `ORDER_CHECKOUT`。配置字段 `pointsPerYuan,maxDiscountBps`，转换比率为正整数，比例上限 0–9999。抵扣额按分向下取整且至少保留 0.01 元应付。请求积分超过限额或换算为零时返回 400，余额不足返回 409。商城消费以商城商品积分价为准。
- 扣减时按 `expiresAt ASC,id ASC` 优先使用最早到期批次。在提交事务内复核批次有效期和余量。批次到期即失去可用性，定时任务补登记过期流水。商城库存及积分须同时变更，库存不足、下架或积分不足时均无部分扣减。
- 积分模块集中维护规则和账本。业务异步事件字段为 `eventId,eventType,businessId,userId,occurredAt,eligiblePaidAmount`，金额仅订单完成事件适用。以事件 ID 和业务来源组合去重。事件入库与订单提交同事务，消费失败可重试，重复投递无二次到账。规则按业务发生时间匹配，`expiresAt` 依规则有效期和发生时点生成。退款先于发放事件到达时，按已核准退款后的应发净额结算。内部事件不开放给浏览器。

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

## 7. 联调与验收

| 场景 | 预期结果 |
| --- | --- |
| 老接口回归 | 四角色登录、品类导航、购物车、下单至收货、旧退款、管理员权限保持基线行为 |
| 充值与提现 | 边界金额、达到门槛、规则变更、奖励部分已花、扣除额超过提现额和失败解冻均可复核 |
| 资金并发 | 重复扣款仅一次，转账双方一致，支付与超时互斥，退款与结算金额一致，冻结余额不为负 |
| 透支 | 非 VIP 拒绝使用授信，额度边界、应还金额、宽限期、重复计息及还款分配可复核 |
| 积分 | 多渠道规则、批次到期、最早到期优先、重复和乱序事件、退款撤销和兑换并发库存可复核 |
| 监控 | 同一路由不同 ID 聚合。阈值相等不告警，超限触发，冷却生效，邮件失败时业务响应正常 |
| 权限与审计 | 跨账户查询、跨商户审批和越权改规则被拒绝，管理写入有版本检查和审计记录 |

评审时优先确认模拟资金边界、提现扣回口径、VIP 利息参数、退款积分政策和钱包模式迁移。实现完成后以真实接口响应、资金流水核对及联调记录作为验收证据。
