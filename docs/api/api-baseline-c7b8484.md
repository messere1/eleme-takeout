# 轻量级外卖服务平台现有 API 接口清单

实现基线为 `main@c7b8484`。除静态图片外，路径均相对于 `/api/v1`。新增接口见 [V2.0 接口设计](./api-v2.0.md)。

## 1. 公共约定

受保护接口使用 `Authorization: Bearer <token>`。顾客、商家、骑手、管理员分别对应 `CUSTOMER/MERCHANT/RIDER/ADMIN`。表中请求字段默认必填，`?` 表示可省略。常规成功为 200，注册为 201。无返回内容的成功结果使用 `data:null`。

```json
{"code":0,"msg":"success","data":{"items":[],"page":1,"size":20,"total":0,"totalPages":0},"traceId":"demo-trace"}
```

分页对象 `Page<T>` 字段为 `items,page,size,total,totalPages`，页码默认 1，页大小默认 20、范围 1–100。时间点使用本地 ISO 日期时间，例如 `2026-12-07T12:30:00`。商品价格、订单金额和退款金额响应为 JSON number。价格及退款金额最多 8 位整数、2 位小数，必须为正数。

失败体沿用同一结构，`code` 为字符串。业务异常的 `data` 为 null，Bean Validation 字段错误返回 `data.fieldErrors`。

```json
{"code":"VALIDATION_ERROR","msg":"请求参数校验失败","data":{"fieldErrors":{"phone":"手机号格式不正确"}},"traceId":"demo-error"}
```

| HTTP | code | 触发条件 |
| --- | --- | --- |
| 400 | `VALIDATION_ERROR` | 字段校验、JSON 解析或参数类型转换失败 |
| 401 | `AUTH_REQUIRED` / `AUTH_INVALID` / `AUTH_EXPIRED` | 受保护接口未认证、凭据或令牌无效、令牌过期 |
| 403 | `FORBIDDEN` | 角色不符或业务归属校验拒绝 |
| 404 | `RESOURCE_NOT_FOUND` | 资源不存在，或通过安全过滤后找不到路由或静态资源 |
| 405 | `METHOD_NOT_ALLOWED` | 通过安全过滤后，路由不支持请求方法 |
| 409 | `BUSINESS_CONFLICT` | 业务状态、库存或唯一性冲突。专用错误码见 §8 |
| 500 | `INTERNAL_ERROR` | 未单独映射的异常 |

基线未单独映射缺少必填 Query 参数、缺少 Multipart 文件字段和不支持的 Content-Type。进入全局异常兜底时返回 500 `INTERNAL_ERROR`，重构时应单独补测并明确是否调整为 4xx。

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

顾客用用户名或手机号，商家用名称或手机号，骑手用名称或手机号，管理员用账号。注册密码为 8–64 位且同时包含字母和数字。账户手机号使用中国大陆 11 位手机号格式。顾客名 3–30 字符，骑手名 2–50 字符，商家名和经营范围均非空且最多 50 字符。资料昵称最多 30 字符，地址最多 255 字符。商家提供地址时为 5–255 字符。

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
- 登录顾客搜索成功可记入偏好，登录顾客店铺列表可按偏好重排。算法说明见 [店铺推荐](../design/recommendation.md)。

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

## 8. 接口失败响应

下表补充 §1 公共错误。表内 400 对应 `VALIDATION_ERROR`，403 对应 `FORBIDDEN`，404 对应 `RESOURCE_NOT_FOUND`，409 对应 `BUSINESS_CONFLICT`，另列错误码时以该行标注为准。空列表、空页、尚未填写的购物车地址属于成功响应。

### 8.1 账户和店铺

| 接口 | 失败条件和结果 |
| --- | --- |
| `POST /auth/login` | 400：账号、密码为空或角色缺失、非法。401 `AUTH_INVALID`：账号不存在、密码错误或账号停用。不签发 Token |
| `POST /users` | 400：用户名、手机号或密码不合规。409 `USER_ALREADY_EXISTS`：用户名或本角色手机号重复 |
| `GET /users/me` | 404：用户记录不存在 |
| `PATCH /users/me` | 400：昵称、手机号或地址不合规。404：用户不存在。409 `USER_ALREADY_EXISTS`：手机号被其他顾客占用 |
| `DELETE /users/me` | 409：存在进行中订单。404：用户不存在或已注销。拒绝注销时不清理账户 |
| `POST /merchants` | 400：商家名称、手机号、密码、经营范围或地址不合规。409 `MERCHANT_ALREADY_EXISTS`：名称或商家手机号重复 |
| `GET /merchants/me` | 404：商家不存在。商家存在但无店铺时，店铺字段为空 |
| `PATCH /merchants/me` | 400：范围、店名或地址不合规。404：商家或店铺不存在，资料更新回滚 |
| `DELETE /merchants/me` | 404：商家不存在或已注销 |
| `POST /riders` | 400：名称、手机号或密码不合规。409 `RIDER_ALREADY_EXISTS`：名称或骑手手机号重复 |
| `GET /business-categories` | 适用公共错误 |
| `GET /shops` | 400：页码、页大小或品类 ID 非法。正整数品类 ID 无匹配时返回空页 |
| `GET /shops/search` | 400：关键词空白或分页非法。缺少 `keyword` 按 §1 兜底分支处理。参数校验失败不记录搜索偏好 |
| `GET /recommendations/shops` | 400：`limit` 类型非法。整数越界按范围收敛 |
| `GET /shops/{shopId}`、`GET /merchant/shop` | 404：对应店铺不存在 |
| `PATCH /shops/{shopId}`、`PATCH /shops/{shopId}/status` | 400：店名、公告或状态不合规。403：非本店。404：店铺不存在 |
| `PATCH /shops/{shopId}/business-hours` | 400：时间缺失、格式非法或起止相同。403：非本店。404：店铺不存在。拒绝时保持原营业时间 |
| `GET /merchant/shop/business-categories` | 404：本店不存在 |
| `PUT /merchant/shop/business-categories` | 400：列表为空、超过三项，或所选类别不存在、停用。404：本店不存在。失败保留原关联 |
| `GET /shops/{shopId}/categories` | 适用公共错误。无分类或店铺 ID 无匹配时返回空数组 |
| `POST /shops/{shopId}/categories`、`PATCH /categories/{categoryId}` | 400：名称或排序值不合规。403：非本店。404：店铺或待修改分类不存在。409：本店内名称或排序值重复 |
| `DELETE /categories/{categoryId}` | 403：非本店。404：分类或店铺不存在。409：分类下仍有商品，保留分类 |

### 8.2 商品、购物车和订单

| 接口 | 失败条件和结果 |
| --- | --- |
| `GET /shops/{shopId}/products` | 400：ID 参数类型错误。缺少 `categoryId` 按 §1 兜底分支处理。查无商品返回空数组 |
| `GET /categories/{categoryId}/products` | 400：分页不合规。404：商品分类不存在 |
| `GET /products/{productId}` | 404：商品不存在、下架或已删除 |
| `GET /merchant/products` | 404：商家尚无店铺 |
| `POST /shops/{shopId}/products`、`PATCH /products/{productId}` | 400：名称、描述、价格、分类字段或库存非法。403：非本店。404：目标商品、店铺或分类不存在。409：分类不属于目标店铺 |
| `PATCH /products/{productId}/stock`、`PATCH /products/{productId}/price`、`PATCH /products/{productId}/status` | 400：库存为负、价格超范围或状态非法。403：非本店。404：商品或店铺不存在 |
| `DELETE /products/{productId}` | 403：非本店。404：商品或店铺不存在 |
| `GET /cart`、`DELETE /cart` | 适用公共错误。本人购物车已为空时仍可清空成功 |
| `POST /cart/items` | 400：商品 ID 缺失、数量缺失或非正。404：商品不存在。409：商品下架或累计数量超库存。失败不增加数量 |
| `PATCH /cart/items/{itemId}` | 400：数量缺失或为负。404：本人条目不存在（访问他人条目同样返回 404），或修改为正数时目标商品不存在。409：商品下架或库存不足。失败不改数量 |
| `DELETE /cart/items/{itemId}` | 404：本人条目不存在，包括请求删除他人条目 |
| `GET /cart/delivery-info/{shopId}` | 400：店铺 ID 类型错误。尚无保存记录时返回 200、`data:null` |
| `PATCH /cart/delivery-info` | 400：地址、姓名、店铺 ID 或电话不合规，电话规范化后须为 7–15 位数字。404：同时保存到个人资料时顾客不存在。失败时回滚收货信息写入 |
| `POST /orders` | 400：收货字段校验失败。404：结算店铺不存在。409：购物车为空、所选店铺无商品、商品跨店、店铺不营业或不在营业时间、商品下架或库存不足。事务失败不锁定库存、不清购物车 |
| `GET /orders`、`GET /merchant/orders` | 400：时间格式、时间顺序或分页非法。商家无所属店铺时返回 403 |
| `GET /orders/{orderId}` | 404：订单不存在，或校验时找不到对应店铺。403：非订单顾客、非本店商家或非所属骑手 |
| `POST /orders/{orderId}/pay` | 404：订单不存在。403：非本人。409：未支付订单超时、状态不允许或竞争失败。已支付重放正常返回 |
| `POST /orders/{orderId}/cancel` | 404：订单不存在。403：非本人。409：已支付或状态不可取消。重复取消返回 409 `ORDER_ALREADY_CANCELLED`，不重复回补库存 |
| `POST /orders/{orderId}/accept` | 404：订单不存在。403：非本店或商家无店铺。409：未支付、状态不可接单或并发状态更新失败 |
| `POST /orders/{orderId}/confirm` | 404：订单不存在。403：非本人。409：未送达、已确认或状态更新失败 |

### 8.3 骑手、退款、管理与图片

| 接口 | 失败条件和结果 |
| --- | --- |
| `GET /rider/orders/available`、`GET /rider/orders` | 适用公共错误。无可接或无本人配送任务时返回空数组 |
| `POST /rider/orders/{id}/claim` | 409：订单未支付、已被领取、状态不允许或目标未匹配到可认领记录。并发失败方不会获得订单 |
| `POST /rider/orders/{id}/deliver` | 409：不属于当前骑手、状态不允许或目标未匹配到可送达记录。订单状态不变 |
| `POST /orders/{orderId}/refunds` | 400：金额、原因或凭证非法。404：订单不存在。403：非本人。409：未支付或申请额超过剩余可退金额。不创建退款记录 |
| `GET /refunds`、`GET /merchant/refunds` | 适用公共错误。无记录返回空数组 |
| `GET /admin/refunds` | 400：分页非法或偏移超范围 |
| `PATCH /merchant/refunds/{id}` | 400：决策非法。404：退款不存在。409：读取时已处理。403：按商家归属及待审状态进行条件更新时未匹配（他店退款或并发审批） |
| `PATCH /admin/refunds/{id}` | 400：决策非法。404：退款不存在。409：已处理或并发条件更新失败 |
| `GET /admin/users`、`GET /admin/merchants`、`GET /admin/products` | 400：分页非法或偏移超范围 |
| `GET /admin/orders` | 400：时间格式、起止顺序、状态或分页非法 |
| `PATCH /admin/users/{id}/status`、`PATCH /admin/merchants/{id}/status`、`PATCH /admin/products/{id}/status`、`PATCH /admin/orders/{id}/status` | 400：枚举不适用于当前资源。404：目标不存在。未更新时不记录成功审计 |
| `PATCH /admin/administrators/{id}/status` | 400：状态非法。404：管理员不存在。409：试图禁用最后一个可用管理员 |
| `POST /images` | 400：目标类型、目标 ID、空文件、文件头或大小不合规。403：无目标资源操作权限。404：目标不存在。500 `UPLOAD_FAILED`：保存或写入图片地址失败。缺少文件字段按 §1 兜底分支处理 |
| `GET /uploads/{filename}` | 404：图片不存在。失败返回错误响应，成功返回图片二进制 |
