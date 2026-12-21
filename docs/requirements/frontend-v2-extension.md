# 前端 V2 扩展功能说明（V2.1 改进需求）

> 本文对应《轻量级外卖服务平台-需求文档》7.2~7.5 中「钱包 / 积分 / 退款审批 / 监控 / 评价 / 聊天」相关需求。
> 结论先说：**以上能力全部在前端 + 本地 mock 中实现，后端 `take_out` 工程没有任何改动**。
> 没有后端 V2 实现时，页面会显示「接口不存在，后端可能尚未部署该接口」这类友好提示，不影响原有 V1 功能。

## 1. 运行方式

```bash
cd frontend
npm install

# 终端 1：启动 V2 mock（端口 8090，提供 /api/v2/**）
npm run mock

# 终端 2：启动前端（端口 5173，代理见 vite.config.js）
npm run dev
```

- `vite.config.js` 中 `/api/v2` 代理到 `http://localhost:8090`，`/api` 仍代理到后端 `8080`。
- 后端 V2 上线后，把 `/api/v2` 的代理指向后端端口即可，前端代码无需改动。
- 演示账号：顾客 `demo/abc123`、商家 `TestCafe/abc123`、管理员 `admin/abc123`（商家/管理员需在登录页选择对应身份）。

## 2. 新增页面

| 页面 | 路由 | 说明 |
| --- | --- | --- |
| 钱包 | `/wallet` | 余额/可提现/冻结/奖励金/授信、充值、提现、转账、还款、资金流水（可按类型过滤） |
| 积分中心 | `/points` | 积分总览、明细（按类型过滤）、批次（按到期排序）、积分商城兑换、兑换记录 |
| 退款记录 | `/refunds` | 提交退款申请（金额/原因/凭证）、查看退款进度 |
| 结算页 | `/orders/:id/checkout` | 钱包支付 + 积分抵扣报价、支付结果；旧版订单自动提示去收银台 |
| 收银台 | `/orders/:id/pay` | 旧版支付流程（保留） |
| 商家退款审批 | `/merchant/refunds` | 商家处理本店退款（通过/驳回） |
| 商家评价管理 | `/merchant/reviews` | 查看评价、筛选未回复、填写商家回复 |
| 消息中心 | `/messages`、`/messages/:id` | 顾客与商家/骑手的会话列表与聊天窗口 |
| 商家消息 | `/merchant/messages`、`/merchant/messages/:id` | 商家侧会话与聊天 |
| 骑手消息 | `/rider/messages`、`/rider/messages/:id` | 骑手侧会话与聊天 |
| 管理员·钱包规则 | `/admin/wallet` | 充值门槛/返利规则、提现规则、钱包状态修改 |
| 管理员·积分规则 | `/admin/points` | 积分规则增改、商城商品管理、兑换记录查看 |
| 管理员·退款审批 | `/admin/refunds` | 平台退款单审批 |
| 管理员·接口监控 | `/admin/monitor` | 接口指标（TPS/错误数）、告警规则、告警事件 |

顾客「我的」页新增：钱包、积分、退款记录、消息中心入口；订单详情新增「联系商家 / 联系骑手 / 评价订单」；
店铺详情底部新增评价摘要区块，点击进入店铺评价列表。

## 3. 前端使用的 V2 接口

接口契约见 `docs/api/api-v2.0.md`。前端在 `src/api/v2/` 下按领域拆分，全部通过 `createHttpClient({ baseURL: '/api/v2' })` 调用：

| 模块 | 主要接口 |
| --- | --- |
| `wallet.js` | `GET /wallet`、`GET /wallet/transactions`、`POST /wallet/recharges|withdrawals|transfers|repayments` |
| `points.js` | `GET /points/overview|entries|lots|redemptions`、`POST /points/mall/redemptions`、`GET /points/mall/items` |
| `checkout.js` | `POST /orders/:id/checkout-quotes`、`POST /orders/:id/payments`、`POST /orders/:id/confirm` |
| `refunds.js` | `GET /refunds`、`POST /refunds`、`GET/PATCH /merchant/refunds` |
| `admin*.js` | `admin/wallet-rules|credit-policy|status`、`admin/point-rules|points-mall/items`、`admin/refunds`、`admin/api-metrics|alert-rules|alert-events` |
| `reviews.js` | `GET /shops/:id/reviews`、`GET/POST /orders/:id/review`、`GET /orders/review-status`、`GET /reviews/tags`、`POST /reviews/images`、`GET /merchant/reviews`、`POST /merchant/reviews/:id/reply` |
| `chat.js` | `GET /chat/conversations`、`POST /chat/conversations`、`GET /chat/conversations/:id/messages`、`POST …/messages`、`POST …/read`、`GET /chat/unread-count` |

所有写请求自动携带 `Idempotency-Key`（`src/api/v2/client.js`），错误码经 `describeError()` 翻译成中文提示。

## 4. 评价 / 聊天室设计

- **评价**：一单一评（orderId 唯一）。5 星评分 + 标签（味道好/分量足/配送快…）+ 正文 5–500 字 + 匿名开关；
  商家回复 1–200 字，回复后顾客在店铺评价列表能看到。
- **聊天室**：会话按「对端身份」唯一——一个商家（店铺）一个会话、一个骑手一个会话，
  同一商家/骑手的不同订单复用同一个会话（只把「最近订单」上下文切到当前订单，历史消息保留），
  不会每下一单就多出一个对话；会话列表按最后消息时间排序，未读数合并统计；
  消息采用 `afterId` 增量拉取，页面 2 秒轮询，发送即回显，体验接近 QQ/微信；
  内置常用快捷语，支持回车发送，进入会话自动上报已读，未读数在底部 Tab「消息」上显示角标。

## 4.1 订单页分类与评价入口（v2 迭代二）

- **顶部页签**（不再用下拉框）：`全部订单`、`待收货/使用`、`待评价`、`退款/取消`，页签上带数量。
- 订单接口只支持单一状态过滤，因此页面**一次性拉取 100 条**，分类、排序（创建时间倒序）、分页（10 条/页）全部在前端完成，
  这样「全部」里同一订单只会出现一次，且始终按日期排序。
- **待评价**：`COMPLETED` 且未评价、且距完成时间 ≤ **7 天**；超时订单不再进入待评价，在「全部」里显示灰色的「评价已关闭」。
- **评价入口在列表上直接可见**：可评价显示橙色「评价」，已评价显示「已评价 ›」（点进去直接看评价内容），
  不用先点订单详情；订单详情里的入口仍然保留。
- 评价状态来自 `GET /api/v2/orders/review-status?orderIds=21,23`，返回 `{ [orderId]: { reviewed, reviewId, completedAt } }`；
  该接口不可用时列表照常展示，只是不出现评价入口（静默降级）。
- **评价图片**：最多 3 张，JPG/PNG/WebP、单张 ≤ 5MB；直传 `POST /api/v2/reviews/images`（multipart）拿回 `url`，
  提交评价时随 `images: string[]` 一并带上；店铺评价列表、商家评价管理、评价结果页都会展示缩略图。
  mock 用内存 Map 存图，`GET /api/v2/uploads/:name` 直接回二进制，重启即失效。

## 4.2 「我的」重构与积分红包（v2 迭代三）

- **头像昵称置顶**：`/profile` 顶部是头像 + 昵称 + 脱敏手机号（`138****1111`）+「设置」，
  下方依次是积分 banner、待评价/红包/积分三栏、我的订单四入口、我的钱包四格、更多功能宫格。
- **个人信息合并成一条**：原来的昵称/手机号/收货地址/删除账号等表单搬到 `/profile/edit`，
  首页只保留「个人资料」一个入口；编辑页保存后自动刷新首页昵称。
- **退款记录并入我的订单**：`/refunds` 页面保留给「退款售后」入口（`/orders?tab=AFTER_SALE`），
  首页不再单列「退款记录」；**消息中心首页入口删除**（聊天仍可从订单详情「联系商家/骑手」进入，
  底部 Tab 的「消息」保留）。
- **红包卡券**：积分商城的商品改为红包 SKU（5 元无门槛 300 分 / 3 元满 20 200 分 / 8 元满 60 500 分，14–30 天有效），
  兑换后红包进入 `/coupons`（可用 / 已使用 / 已过期三个页签）。
- **支付抵扣**：收银台加载未使用券，按 `minSpend ≤ 订单金额` 过滤成单选列表，选中后实时计算
  「红包抵扣」与「实付金额」；点「立即支付」先核销券（`POST /api/v2/coupons/{id}/use`）再调 V1 `payOrder`，
  券核销失败则中止支付，避免券已用但订单没付。券的抵扣是前端演示金额，V1 订单金额不变。
- 相关文件：`src/views/ProfileHome.vue`、`src/views/Profile.vue`（编辑页）、`src/views/Coupons.vue`、
  `src/api/v2/coupons.js`；mock 端点 `GET /api/v2/coupons`、`POST /api/v2/coupons/{id}/use`。

## 5. 当前限制

- 后端未实现 V2 接口，因此 `npm run dev` 必须同时启动 `npm run mock` 才能看到 V2 页面数据。
- mock 数据保存在内存，重启 `npm run mock` 会重置（种子评价/会话会重新生成）。
- V2 页面的数据校验以后端契约为准；mock 的字段与 `docs/api/api-v2.0.md` 保持一致，接口上线后可直接切换代理。
