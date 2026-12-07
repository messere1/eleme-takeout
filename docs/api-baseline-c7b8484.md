# 轻量级外卖服务平台现有 API 接口清单

基线为 `main@c7b8484`。路径均相对于 `/api/v1`，图片静态读取除外。V2.0 新增接口见 [中级实践接口文档](./api-v2.0.md)。旧版设计记录见 [历史 V2.0 契约](./api-contract-v2.md) 和 [V1.4 契约](./api-contract-v1.md)。联调以本基线的实际 Controller、请求对象和权限配置为准。

## 1. 公共约定

受保护接口使用 `Authorization: Bearer <token>`。顾客、商家、骑手、管理员分别对应 `CUSTOMER/MERCHANT/RIDER/ADMIN`。表中请求字段默认必填，`?` 表示可省略。常规成功为 200，注册为 201。无返回内容的成功结果使用 `data:null`。

```json
{"code":0,"msg":"success","data":{"items":[],"page":1,"size":20,"total":0,"totalPages":0},"traceId":"demo-trace"}
```

分页对象 `Page<T>` 字段为 `items,page,size,total,totalPages`，页码默认 1，页大小默认 20、范围 1–100。时间点使用本地 ISO 日期时间，例如 `2026-12-07T12:30:00`。商品价格、订单金额和退款金额响应为 JSON number。价格及退款金额最多 8 位整数、2 位小数，必须为正数。

常见失败包括 400 `VALIDATION_ERROR`、401 `AUTH_REQUIRED/AUTH_INVALID/AUTH_EXPIRED`、403 `FORBIDDEN`、404 `RESOURCE_NOT_FOUND`、409 `BUSINESS_CONFLICT`、500 `INTERNAL_ERROR`。错误体使用同一信封，`code` 为字符串，表单校验可读 `data.fieldErrors`，排障记录 `traceId`。

## 2. 认证与账户

| 方法及路径 | 权限 | 请求 | 成功 data |
| --- | --- | --- | --- |
| `POST /auth/login` | 公开 | `account,password,role` | `token,role,expiresIn`，有效期单位为秒 |
| `POST /users` | 公开 | `username,phone,password` | User |
| `GET /users/me` | 顾客 | — | User |
| `PATCH /users/me` | 顾客 | `nickname,phone,address` | User |
| `DELETE /users/me` | 顾客 | — | null |
| `POST /merchants` | 公开 | `merchantName,phone,password,businessScope,shopAddress?` | Merchant，同时创建店铺 |
| `GET /merchants/me` | 商家 | — | MerchantProfile |
| `PATCH /merchants/me` | 商家 | `businessScope,shopName,shopAddress` | MerchantProfile |
| `DELETE /merchants/me` | 商家 | — | null |
| `POST /riders` | 公开 | `riderName,phone,password` | `id,riderName,phone,enabled` |

顾客用用户名或手机号，商家用名称或手机号，骑手用名称或手机号，管理员用账号。注册密码为 8–64 位且同时包含字母和数字。账户手机号使用中国大陆 11 位手机号格式。顾客名 3–30 字符，骑手名 2–50 字符，商家名和经营范围均非空且最多 50 字符。资料昵称最多 30 字符，地址最多 255 字符。商家提供地址时为 5–255 字符。重名或手机号冲突返回 409。注销进行中的业务账户可能被拒绝，历史订单保留。

- User 包含 `id,username,phone,nickname,address,avatarUrl,enabled`。
- Merchant 包含 `id,merchantName,phone,businessScope,shopId,shopStatus`。MerchantProfile 另含 `shopName,shopAddress,imageUrl,coverImageUrl`。

## 3. 店铺、经营品类、商品分类与推荐

| 方法及路径 | 权限 | 请求 | 成功 data |
| --- | --- | --- | --- |
| `GET /business-categories` | 公开 | — | BusinessCategory[] |
| `GET /shops` | 公开 | `page?,size?,businessScope?,businessCategoryId?` | Page of Shop |
| `GET /shops/search` | 公开 | `keyword,page?,size?`，关键词非空 | Page of Shop，按店铺、经营类别和商品名检索 |
| `GET /recommendations/shops` | 公开 | `limit?`，默认 6，收敛至 1–50 | Shop[] |
| `GET /shops/{shopId}` | 公开 | — | Shop |
| `GET /merchant/shop` | 商家 | — | 本人 Shop |
| `PATCH /shops/{shopId}` | 本店商家 | `shopName,notice`，非空且分别最多 50、255 字符 | Shop |
| `PATCH /shops/{shopId}/status` | 本店商家 | `status`，`OPEN/CLOSED/TEMP_CLOSED` | Shop |
| `PATCH /shops/{shopId}/business-hours` | 本店商家 | `openingTime,closingTime`，如 `22:00`、`02:00` | Shop |
| `GET /merchant/shop/business-categories` | 商家 | — | 本店 BusinessCategory[] |
| `PUT /merchant/shop/business-categories` | 商家 | `categoryIds`，1–3 个有效经营品类 ID | 替换后的 BusinessCategory[] |
| `GET /shops/{shopId}/categories` | 公开 | — | Category[] |
| `POST /shops/{shopId}/categories` | 本店商家 | `name,sort` | Category |
| `PATCH /categories/{categoryId}` | 本店商家 | `name,sort` | Category |
| `DELETE /categories/{categoryId}` | 本店商家 | — | null，分类含商品时 409 |

- Shop 包含 `id,merchantId,shopName,notice,status,shopAddress,imageUrl,coverImageUrl,openingTime,closingTime`。结束时间早于开始表示跨日，起止相同拒绝。
- BusinessCategory 包含 `id,name,defaultCategory,enabled`，表示平台经营品类。Category 包含 `id,shopId,name,sort`，表示店铺内商品分类，名称非空且最多 30 字符，排序为非负整数。
- 登录顾客搜索成功可记入偏好，登录顾客店铺列表可按偏好重排。算法说明见 [店铺推荐](./recommendation.md)。

## 4. 商品

| 方法及路径 | 权限 | 请求 | 成功 data |
| --- | --- | --- | --- |
| `GET /shops/{shopId}/products` | 公开 | query `categoryId` | Product[] |
| `GET /categories/{categoryId}/products` | 公开 | `page?,size?` | Page of Product |
| `GET /products/{productId}` | 公开 | — | Product，仅可见商品 |
| `GET /merchant/products` | 商家 | — | 本店 Product[]，包括下架商品 |
| `POST /shops/{shopId}/products` | 本店商家 | ProductWrite | Product，初始 `OFF_SALE` |
| `PATCH /products/{productId}` | 本店商家 | ProductWrite | Product |
| `PATCH /products/{productId}/stock` | 本店商家 | `stock`，非负整数 | Product |
| `PATCH /products/{productId}/price` | 本店商家 | `price`，正金额 | Product |
| `PATCH /products/{productId}/status` | 本店商家 | `status`，`ON_SALE/OFF_SALE` | Product |
| `DELETE /products/{productId}` | 本店商家 | — | null，逻辑删除 |

ProductWrite 包含 `name,categoryId,description?,price,stock`。名称非空且最多 50 字符，描述最多 500 字符，分类归属本店，库存非负。Product 在这些字段上增加 `id,shopId,status,imageUrl`。公开接口过滤下架和逻辑删除商品。

## 5. 购物车与订单

| 方法及路径 | 权限 | 请求 | 成功 data |
| --- | --- | --- | --- |
| `GET /cart` | 顾客 | — | `items:CartLine[],totalAmount` |
| `POST /cart/items` | 顾客 | `productId,quantity`，数量正整数 | CartItem |
| `PATCH /cart/items/{itemId}` | 顾客 | `quantity`，非负整数 | CartItem，数量为 0 时删除并返回数量为 0 的 CartItem |
| `DELETE /cart/items/{itemId}` | 顾客 | — | null |
| `DELETE /cart` | 顾客 | — | null，清空本人购物车 |
| `GET /cart/delivery-info/{shopId}` | 顾客 | — | DeliveryInfo 或 null |
| `PATCH /cart/delivery-info` | 顾客 | DeliveryWrite | DeliveryInfo |
| `POST /orders` | 顾客 | DeliveryWrite | OrderDetail，初始 `CREATED/UNPAID` |
| `GET /orders` | 顾客 | OrderQuery | 本人 Page of OrderSummary |
| `GET /merchant/orders` | 商家 | OrderQuery | 本店 Page of OrderSummary |
| `GET /orders/{orderId}` | 顾客、商家、骑手、管理员 | — | OrderDetail，分别校验本人、本店、已认领或管理员权限 |
| `POST /orders/{orderId}/pay` | 订单顾客 | 空体 | OrderDetail |
| `POST /orders/{orderId}/cancel` | 订单顾客 | 空体 | OrderDetail |
| `POST /orders/{orderId}/accept` | 本店商家 | 空体 | OrderDetail |
| `POST /orders/{orderId}/confirm` | 订单顾客 | 空体 | OrderDetail |

- CartItem 为 `id,productId,quantity`。CartLine 另含 `shopId,productName,price,subtotal,available,unavailableReason`。失效原因包括下架和库存不足。重复加购累加并校验库存。
- DeliveryWrite 为 `shopId,recipientName,recipientPhone,deliveryAddress,saveToProfile?`。收货人最多 50 字符，地址 5–255 字符，电话允许一个前导 `+` 以及空格和连字符，按后端规范化规则校验。DeliveryInfo 返回 `userId,shopId,recipientName,recipientPhone,deliveryAddress`。按顾客和店铺关联。
- OrderQuery 为 `status?,startTime?,endTime?,page?,size?`，起始时间不得晚于结束时间。OrderSummary 为 `id,orderNo,shopId,totalAmount,status,paymentStatus,paymentDeadline,createdAt`。
- OrderDetail 在 OrderSummary 基础上含 `items,shopImage,shopPhone,userPhoneMasked,userAddress,recipientName,recipientPhoneMasked,deliveryAddress,paidAt,riderId`。商品行包含 `productId,productName,unitPrice,quantity,subtotal,imageUrl`。收货与价格采用下单快照，图片字段可为空。

```json
{"shopId":20,"recipientName":"测试顾客","recipientPhone":"02285356000","deliveryAddress":"天津大学北洋园校区演示地址","saveToProfile":false}
```

下单按店铺结算，使用服务端价格并扣库存，只清理该店购物车。营业状态、营业时间、商品和库存不满足时拒绝下单。15 分钟支付期限以 `paymentDeadline` 为准，支付成功只改变支付状态。顾客主动取消或后台超时取消适用于未支付订单，回补库存。商家接单要求已支付，骑手认领使 `ACCEPTED → DELIVERING`，送达使 `DELIVERING → DELIVERED`，顾客确认后为 `COMPLETED`。旧版商家 `/complete` 路径已不在当前映射中。

## 6. 骑手与退款

| 方法及路径 | 权限 | 请求 | 成功 data |
| --- | --- | --- | --- |
| `GET /rider/orders/available` | 骑手 | — | RiderOrder[]，隐藏收货信息 |
| `GET /rider/orders` | 骑手 | — | 本人 RiderOrder[] |
| `POST /rider/orders/{id}/claim` | 骑手 | 空体 | RiderOrder，并发只有一人成功 |
| `POST /rider/orders/{id}/deliver` | 所属骑手 | 空体 | RiderOrder |
| `POST /orders/{orderId}/refunds` | 订单顾客 | `amount,reason,evidenceUrls?` | Refund |
| `GET /refunds` | 顾客 | — | 本人 Refund[] |
| `GET /merchant/refunds` | 商家 | — | 本店 Refund[] |
| `PATCH /merchant/refunds/{id}` | 本店商家 | `status`，`APPROVED/REJECTED` | Refund |
| `GET /admin/refunds` | 管理员 | `page?,size?` | Page of Refund |
| `PATCH /admin/refunds/{id}` | 管理员 | `status`，`APPROVED/REJECTED` | Refund |

- RiderOrder 为 `id,orderNo,shopId,totalAmount,status,paymentStatus,createdAt,recipientName,recipientPhone,deliveryAddress`。认领前收货字段为空，所属骑手可见完整配送电话。
- Refund 为 `id,orderId,userId,amount,reason,evidenceUrls,status,createdAt,handledAt`。原因非空且最多 255 字符，证据请求为最多 3 个 URL 的数组，每个最多 255 字符。响应中的 `evidenceUrls` 为逗号分隔字符串或 null。现有图片上传接口没有退款凭证类型。
- 仅已支付订单可申请。待审加已批准金额不得超过实付。初始为 `PENDING`，可转 `APPROVED/REJECTED`，终态不可重复处理。旧审批接口记录处理结果，资金入账由 V2 设计引入。

## 7. 管理员与图片

| 方法及路径 | 权限 | 请求 | 成功 data |
| --- | --- | --- | --- |
| `GET /admin/users` | 管理员 | `page?,size?` | Page of AdminUser |
| `GET /admin/merchants` | 管理员 | `page?,size?` | Page of AdminMerchant |
| `GET /admin/products` | 管理员 | `page?,size?` | 商品分页 |
| `GET /admin/orders` | 管理员 | OrderQuery | Page of AdminOrder |
| `PATCH /admin/users/{id}/status` | 管理员 | `status`，`ENABLED/DISABLED` | null |
| `PATCH /admin/merchants/{id}/status` | 管理员 | `status`，`ENABLED/DISABLED` | null |
| `PATCH /admin/administrators/{id}/status` | 管理员 | `status`，`ENABLED/DISABLED` | null。停用最后一个可用管理员返回 409 |
| `PATCH /admin/products/{id}/status` | 管理员 | `status`，`ON_SALE/OFF_SALE` | null |
| `PATCH /admin/orders/{id}/status` | 管理员 | `status`，现有订单状态枚举成员 | null。当前直接修改状态并记录审计，不等同于履约操作 |
| `POST /images` | 顾客、商家、管理员 | `multipart/form-data` 的 `targetType,targetId,file` | `url` |
| `GET /uploads/{filename}`（无 API 前缀） | 公开 | — | 图片二进制 |

- AdminUser 为 `id,username,phone,nickname,enabled,createdAt`。AdminMerchant 为 `id,merchantName,phone,businessScope,enabled,createdAt`。两者 `phone` 均脱敏。AdminOrder 在 OrderSummary 及 `userId` 外含 `recipientPhoneMasked`，不含收货地址。
- 图片仅支持真实 JPEG、PNG、WebP，单文件最大 5 MiB。取值为 `USER_AVATAR/SHOP_IMAGE/SHOP_COVER/PRODUCT_IMAGE`，顾客仅可上传本人头像，商家仅可操作本店店铺或商品，管理员可按目标权限操作。成功后返回 `/uploads/<文件名>`。错误类型、超限或归属不符时不更新目标图片。
