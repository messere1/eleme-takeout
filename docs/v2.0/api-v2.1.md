# HTTP 接口 V2.1 增补提案

> 2026-12-19 积分变更见[后端联调说明](points-backend.md)。本轮只做订单抵扣，商城为历史规划。确认收货后异步发放，退款按历史实际优惠扣回，停止新增待冲抵积分。V2 结算接口仍待对接。

2026-12-15 · 待评审。采用增量文档，未列出的协议、字段、状态码及撤销 W07 并新增 W13、W14、M06 后的 40 条路由沿用 [V2.0 契约](api-v2.0.md)。以下 5 个 GET 是候选接口，尚未批准、实现或加入 V2.0 测试基线。路径统一前缀 `/api/v2`。优先评审前 3 项，它们直接决定管理页面能否找回待编辑对象。

## 1. 拟新增查询

| 临时编号 | 路径 | 角色、查询参数 | 返回及用途 |
|---|---|---|---|
| X01 | GET /admin/wallets | ADMIN，ownerType、ownerId、status、page、size 可选 | Page of WalletSummary。按主体定位钱包，供 W11、W12 使用 |
| X02 | GET /admin/wallets/{walletId} | ADMIN，路径 ID 必填 | WalletSummary 和 creditPolicy。刷新配置和版本后编辑，避免猜测 expectedVersion |
| X03 | GET /admin/points/mall/items | ADMIN，enabled、page、size 可选 | Page of MallItem。省略 enabled 时包含已下架商品，传 false 只看下架，可继续调用 P11 |
| X04 | GET /wallets/me/debts | CUSTOMER，status、page、size 可选 | Page of Debt。查看本人每笔授信的未偿本金、利息和到期日 |
| X05 | GET /wallets/me/freezes | MERCHANT，orderId、page、size 可选 | Page of Freeze。按本人店铺订单核对冻结和已解冻金额 |

- WalletSummary 包含 walletId、ownerType（CUSTOMER 或 MERCHANT）、ownerId、status、version。ownerId 需与 ownerType 成对筛选。X02 另含 creditPolicy（vip、creditLimit、graceDays、dailyInterestBps，无配置时为 null）。建议 W11、W12 和 X02 使用同一钱包版本，评审时确定。
- Debt 包含 debtId、orderId、outstandingPrincipal、interestDue、dueAt、dailyInterestBps、status（OPEN 或 SETTLED）。按 dueAt、debtId 升序。Freeze 包含 orderId、creditedAmount、releasedAmount、refundedFromFreeze、remainingAmount、createdAt。按创建时间和订单号倒序。
- X01 与 X03 按资源 ID 升序，分页采用 page=1、size=20、最大 100。空列表 200。非法筛选 400，未登录 401，越权 403，已授权查询的单个钱包不存在 404。先授权后查资源。个人端从令牌识别归属，禁止根据外部 userId 切换账户。
- 只读查询不创建钱包、不扣款、不触发对账。禁止返回密码摘要、令牌或收款方联系方式。自动开户、提现对账、积分事件重试采用[内部服务](internal-api-v2.md)，无面向顾客的事件写接口。

## 2. 端到端请求示例

以下展示关键报文，令牌为占位符。X03 为候选，其余沿用 V2.0。创建成功为 201，查询和更新为 200。

### 下架商品的查询及重新上架

```http
GET /api/v2/admin/points/mall/items?enabled=false&page=1&size=20
Authorization: Bearer <admin-token>
```

```json
{"code":0,"msg":"success","data":{"items":[{"itemId":"item_8","name":"保温杯","pointsPrice":500,"stock":1,"enabled":false,"version":4}],"page":1,"size":20,"total":1,"totalPages":1},"traceId":"demo-201"}
```

```http
PATCH /api/v2/admin/points/mall/items/item_8
Authorization: Bearer <admin-token>
Content-Type: application/json

{"name":"保温杯","pointsPrice":500,"stock":1,"enabled":true,"expectedVersion":4}
```

成功返回更新后的 MallItem。若另一管理员已经修改，返回 409，刷新后核对新库存，不自动覆盖。

```json
{"code":"VERSION_CONFLICT","msg":"版本冲突，请刷新后重试","data":null,"traceId":"demo-202"}
```

### 充值达到门槛

```http
POST /api/v2/wallets/me/recharges
Authorization: Bearer <customer-token>
Idempotency-Key: demo-recharge-001
Content-Type: application/json

{"amount":"100.00","channel":"SIMULATED"}
```

假设生效规则版本 3，满 100 元赠 10 元。

```json
{"code":0,"msg":"success","data":{"id":"rc_1","status":"SUCCEEDED","amount":"100.00","bonusAmount":"10.00","creditedAmount":"110.00","ruleVersion":3,"transactionId":"txn_1","createdAt":"2026-12-15T03:00:00Z"},"traceId":"demo-203"}
```

### 积分兑换

```http
POST /api/v2/points/mall/redemptions
Authorization: Bearer <customer-token>
Idempotency-Key: demo-redeem-001
Content-Type: application/json

{"itemId":"item_8","quantity":1}
```

```json
{"code":0,"msg":"success","data":{"id":"red_1","itemId":"item_8","itemName":"保温杯","quantity":1,"usedPoints":500,"status":"SUCCEEDED","createdAt":"2026-12-15T04:00:00Z"},"traceId":"demo-204"}
```

重放原键和相同请求仍返回首次成功结果。修改数量但继续用原键时返回 409 IDEMPOTENCY_CONFLICT。换键购买已售罄商品按原契约拒绝，不产生第二笔消费。

## 3. 评审与变更记录

| 决策 | 建议处理 | 验证 |
|---|---|---|
| FR-W07 字段差异 | 使用 minRechargeAmount、bonusAmount、withdrawFeeBps、effectiveFrom | 对照 W09、W10，保留历史规则 |
| FR-W03 提现扣回 | bonusDeducted 含两类扣回，净额只额外减已消费部分 | 按 [TODO §1](TODO.md) 的 100 元示例应到账 94 元 |
| W08 角色与附录 A | 区分允许调用和可获授信。当前契约允许顾客、商家还款，无债务返回冲突 | 分别测无债务及有存量债务 |
| 交易流水余额快照 | 界面要求快照，当前 WalletTransaction 未包含该字段。建议补本人视角 balanceAfter，先确认历史行空值和兼容性 | 不向交易对手展示余额 |
| 活动、异常对账和兑换履约 | 暂不新增公开写接口，先明确资格来源、权限和异常补偿 | 不开放任意发积分或恢复资金入口 |

通过评审后登记需求编号、变更日期、负责人及影响范围。同步更新正式接口表、[路由目录](../../scripts/tdd/v2-routes.mjs)、契约测试、前端 API 和 [TODO](TODO.md)。每个新接口至少补成功、鉴权、越权、参数错误和空结果或资源缺失场景。
