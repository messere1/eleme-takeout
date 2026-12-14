# 前端模块重构说明

> 对应《软件工程中级实践任务书》任务 1「代码重构」：按高质量代码特征、面向对象设计原则（SOLID、合成复用、最少知识等）与编程规范拆分前端模块。
> 本次重构基于最新 `main` 分支（提交 `8c894b7`，含门店改版），**只调整内部结构**，不改变页面行为、路由路径、接口契约与 `data-testid`，保证原有 285 项测试继续通过。

## 1. 重构前的问题

最新门店改版后，单文件组件进一步变大，同时承担数据加载、业务规则、筛选排序、表单校验、倒计时、分页、展示与样式：

| 文件 | 重构前 | 问题 |
| --- | --- | --- |
| `views/Home.vue` | 1238 行 | 搜索栏、热搜、主视觉活动区、快捷入口、品类条、推荐位、筛选排序（营业中/免配送费/高分）、店铺流、卡片模板全部内联 |
| `views/Shop.vue` | 1145 行 | 店铺头图档案、店内页签、分类与菜品流、商家信息、评价摘要、购物车条、下单面板、收货校验混在一起 |
| `views/Orders.vue` | 711 行 | 页签分类、评价窗口、订单卡片、取消/确认、倒计时、明细补全全部内联 |
| `views/Wallet.vue` | 683 行 | 钱包概览、四类资金操作表单/结果、流水筛选分页混在一起 |
| `views/Points.vue` | 644 行 | 概览与四个页签（明细/批次/商城/兑换记录）全部内联 |
| `views/Cart.vue` | 507 行 | 购物车列表、收货表单校验、下单流程内联 |
| `App.vue` | 480 行 | 登录态、未读轮询、定位选择、角色导航模板与样式全部内联 |
| `views/Search.vue` | 439 行 | 搜索历史存取、搜索请求（含本地回退）、并发竞态处理与页面混在一起 |
| `views/ProfileHome.vue` | 459 行 | 订单计数规则、手机号脱敏等从别处复制的逻辑内联 |

此外，金额/时间格式化、订单状态判断、收货信息校验、退款校验、菜品占位图、横向滚轮转发等规则在多个页面中各有实现，修改时容易不一致。

## 2. 重构后的分层

```
views/        页面编排：只组合组件、composable 与模板，不再内联通用规则
  ↓
components/   展示组件：props 输入、emit 上抛，不直接调用 API
  ↓
composables/  可复用有状态逻辑：分页、倒计时、收货表单、结算流程、未读轮询、
              首页店铺流/滚动接管、店铺目录/购物车、搜索/搜索历史、定位选择
  ↓
domain/       纯业务规则：订单、配送、退款、钱包、积分、商品、店铺、门店首页筛选排序
  ↓
utils/        通用工具：format.js、errors.js、scroll.js、foodPhotos.js、shopMeta.js、money.js、recipientPhone.js
```

- `api/` 接口封装保持不变，由 composable/页面调用；领域层不依赖接口模块。
- `router/index.js` 只声明路由，访问控制策略抽到 `router/guard.js`。

## 3. 各页面拆分结果

| 页面 | 重构后 | 抽出的模块 |
| --- | --- | --- |
| `App.vue` | 480 → 38 行 | `components/AppHeader.vue`（品牌栏/定位/快捷入口）、`AppTabbar.vue`（角色导航配置表）、`AppTabIcon.vue`、`composables/useUnreadCount.js`、`useLocation.js` |
| `views/Home.vue` | 1238 → 277 行 | `components/home/HomeHero.vue`（热搜+活动区+快捷入口）、`HomeCategoryStrip.vue`（品类条）、`HomeFilterBar.vue`（排序/快捷筛选）、`HomeRecommendCard.vue`、`HomeShopCard.vue`、`composables/useShopFeed.js`（分页/分类/筛选排序/推荐）、`useScrollRelay.js`（滚动接管） |
| `views/Shop.vue` | 1145 → 286 行 | `components/shop/ShopProfileHero.vue`、`ShopStoreTabs.vue`、`ShopMenuPanel.vue`（分类栏+菜品流）、`ShopProductCard.vue`、`ShopInfoPanel.vue`、`ShopReviewPreview.vue`、`ShopOrderSheet.vue`（下单面板）、`ShopCartBar.vue`、`composables/useShopCatalog.js`、`useShopCart.js`、`useDeliveryForm.js` |
| `views/Orders.vue` | 711 → 357 行 | `components/order/OrderCard.vue`、`domain/order.js`（状态/页签策略/评价窗口）、`composables/useNow.js` |
| `views/Wallet.vue` | 683 → 379 行 | `components/wallet/WalletActionPanel.vue`、`WalletResult.vue`、`WalletTransactionList.vue`、`domain/wallet.js`、`composables/usePagedList.js` |
| `views/Points.vue` | 644 → 340 行 | `components/points/PointsEntryList.vue`、`PointsLotList.vue`、`PointsMall.vue`、`PointsRedemptionList.vue`、`domain/points.js`、`composables/usePagedList.js` |
| `views/Cart.vue` | 507 → 494 行 | 复用 `composables/useDeliveryForm.js`、`domain/delivery.js`、`utils/errors.js`、`utils/format.js` |
| `views/Checkout.vue` | 452 → 341 行 | `composables/useSettlement.js`（订单/钱包/积分加载、报价、支付、确认收货状态机） |
| `views/OrderDetail.vue` | 453 → 402 行 | `components/order/RefundForm.vue`、`domain/refund.js`、`domain/order.js`、`domain/shop.js` |
| `views/Search.vue` | 439 → 344 行 | `composables/useShopSearch.js`（请求编排与本地回退）、`useSearchHistory.js`（搜索历史持久化）、`domain/storefront.js` |
| `views/ProfileHome.vue` | 459 → 447 行 | 复用 `domain/order.js#summarizeOrderCounts`、`utils/format.js#maskPhone` |
| `views/Pay.vue` | — | 复用 `composables/useNow.js`（倒计时）与格式化工具 |
| `views/Refunds.vue`、`views/MerchantRefunds.vue` | — | 复用 `composables/usePagedList.js`、`domain/refund.js` |
| `views/MerchantProducts.vue` | — | 复用 `domain/product.js` 校验、`domain/shop.js`、`utils/format.js` |
| `views/MerchantConsole.vue` | — | 复用 `domain/shop.js`、`utils/format.js#formatClock` |
| `views/MerchantOrders.vue`、`MerchantReviews.vue`、`ShopReviews.vue`、`OrderReview.vue`、`AdminWallet.vue`、`AdminPoints.vue`、`AdminRefunds.vue` | — | 复用 `utils/format.js` 金额/时间格式化、`domain/refund.js` 状态文案 |
| `router/index.js` | 110 → 84 行 | `router/guard.js`（角色工作区与顾客专属区访问策略） |

## 4. 使用的设计模式与原则

### 4.1 策略模式（Strategy）
把「按类型分支」的 if/else 改为**策略表 / 配置表**，新增类型只扩展表、不改调用方（开闭原则）：

- `domain/storefront.js`：`SHOP_SORTERS` 把排序键映射为比较器，`filterShops` / `sortShops` 供首页筛选排序使用；`SORT_OPTIONS`、`QUICK_FILTERS` 驱动筛选条渲染。
- `domain/order.js`：`ORDER_TAB_FILTERS` 把页签映射为过滤函数，`Orders.vue` 不再写四个分支。
- `views/Wallet.vue`：`SUBMIT_ACTIONS` 把充值/提现/转账/还款映射为提交函数；`domain/wallet.js#WALLET_PANEL_CONFIG` 统一标题配置。
- `components/AppTabbar.vue`：`ROLE_LAYOUTS` 按角色选择导航布局。
- `router/guard.js`：`ROLE_WORKSPACES` 登记角色与工作区前缀。
- `domain/points.js`：`POINTS_TABS`、`POINT_ENTRY_TYPES` 配置页签与类型文案。

### 4.2 门面模式（Facade）
页面通过 composable 暴露一组简单接口，隐藏多接口协作与状态细节：

- `useSettlement` 统一「加载订单/钱包/积分 → 报价 → 钱包支付 → 确认收货」。
- `useShopFeed` 统一首页店铺流分页、分类导航、推荐位、筛选排序与过期请求丢弃；`useScrollRelay` 隐藏滚动接管细节。
- `useShopCatalog` / `useShopCart` 分别隐藏店铺目录加载与购物车合计/加购细节。
- `useShopSearch` 统一搜索请求、URL query 同步、失败本地回退与竞态处理；`useSearchHistory` 隐藏 localStorage 细节。
- `usePagedList` 统一 `items/page/totalPages/loading/error` 的分页加载流程。
- `useDeliveryForm` 统一收货资料回填、校验与载荷构造；`useUnreadCount`、`useLocation` 隐藏会话轮询与定位持久化。

### 4.3 合成复用（Composition over Inheritance）
- 页面由子组件和 composable 组合而成，不引入继承层级；`HomeHero`、`HomeShopCard`、`ShopProductCard`、`OrderCard`、`WalletActionPanel` 等均为纯展示组件。
- 通用逻辑按 `utils → domain → composables` 逐层复用，例如金额格式化被十余个页面共用，收货校验被 `Cart` 与 `Shop` 共用，横向滚轮转发被首页品类条与推荐卷轴共用（`utils/scroll.js`）。

### 4.4 依赖倒置与最少知识
- `usePagedList(fetcher, { errorText, getFilter })` 只依赖调用方注入的加载函数与错误文案策略，不直接依赖某个 API 模块；Wallet、Points、Refunds/MerchantRefunds 复用同一个实现。
- 领域模块（`domain/*`）不导入 Vue 与 axios，只包含纯函数/常量，便于单元测试和跨页面复用。
- 视图不直接拼装请求参数或依赖其他页面的内部状态；子组件只通过 `props` 接收数据、通过 `emit` 上抛事件，不访问父级状态。
- 登录态、本地存储细节封装在 `utils/session.js` / composable；错误码到中文文案的转换仍集中在 `api/v2/client.js#describeError`，页面只调用它。

### 4.5 SOLID 对照
- **单一职责（SRP）**：大页面按「数据加载 / 业务规则 / 展示 / 交互」拆分，如 `Home.vue` 只编排、`HomeHero.vue` 只展示活动区、`domain/storefront.js` 只做筛选排序规则；`Shop.vue` 的目录、购物车、收货表单、展示组件各司其职。
- **开闭原则（OCP）**：排序、页签过滤、钱包操作、角色导航、路由访问均为策略/配置表；新增类型不改调用代码。
- **里氏替换（LSP）**：同构的列表/表单/卡片组件保持统一的 props/emit 约定，可替换具体展示实现而不影响页面编排。
- **接口隔离（ISP）**：子组件只声明自己用到的 props（如 `OrderCard` 不接收 API、不接收整页状态）；composable 按需返回状态与方法。
- **依赖倒置（DIP）**：分页列表、错误文案、加载函数由调用方注入；业务规则位于不依赖框架的领域层。

### 4.6 其他规范
- 统一使用 `formatMoney` / `formatDateTime` / `formatClock` / `formatDuration` / `maskPhone`，消除各页面重复的 `fmt`、`fmtTime` 实现。
- 拆分后保持原有 `data-testid`、CSS 类名与页面文案，确保对现有测试与浏览器行为透明。

## 5. 测试与验证

重构前基线（2026-12-14，最新 `main` 提交 `8c894b7`）：32 个测试文件、285 项测试全部通过。

重构后新增 9 个领域/工具单测文件（共 37 项测试）：

- `domain/order.test.js`（8）
- `domain/delivery.test.js`（3）
- `domain/refund.test.js`（4）
- `domain/wallet.test.js`（3）
- `domain/points.test.js`（4）
- `domain/product.test.js`（2）
- `domain/shop.test.js`（2）
- `domain/storefront.test.js`（5）
- `utils/format.test.js`（6）

验证结果：

```
前端全量测试：41 个测试文件、322 项测试全部通过
前端生产构建：vite build 成功
```

## 6. 新增一个能力时改哪里

- 新增首页排序方式：在 `domain/storefront.js` 的 `SORT_OPTIONS` 与 `SHOP_SORTERS` 各登记一条；首页组件无需修改。
- 新增首页快捷筛选：在 `QUICK_FILTERS` 登记，同时在 `domain/storefront.js#filterShops` 与 `useShopFeed.js#toggleFilter` 增加对应开关字段。
- 新增订单页签：在 `domain/order.js` 的 `ORDER_TABS` 登记页签、在 `ORDER_TAB_FILTERS` 登记过滤策略；`Orders.vue` 无需修改。
- 新增钱包资金操作：在 `domain/wallet.js` 登记 `WALLET_PANEL_CONFIG`，在 `Wallet.vue` 的 `SUBMIT_ACTIONS` 登记提交函数，并在 `WalletResult.vue` 补充结果展示。
- 新增角色工作区：在 `AppTabbar.vue` 的 `ROLE_LAYOUTS` 与 `router/guard.js` 的 `ROLE_WORKSPACES` 各登记一条。
- 新增分页列表页：优先使用 `usePagedList`，只注入加载函数与错误文案。
- 新增表单校验规则：放到 `domain/` 对应模块并补纯函数单测。
