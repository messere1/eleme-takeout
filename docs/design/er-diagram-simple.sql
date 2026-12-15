-- 轻量级外卖服务平台 · ER 图（仅实体与关系）
--
-- 每张表只保留主键与外键列，其余字段全部去掉 —— 图的重点是多表之间的关联，
-- 不是字段清单。需要带字段的版本见 er-diagram.sql。

-- 顾客
CREATE TABLE users (
    id BIGINT PRIMARY KEY
);

-- 商家
CREATE TABLE merchants (
    id BIGINT PRIMARY KEY
);

-- 店铺（一个商家只对应一个店铺）
CREATE TABLE shops (
    id          BIGINT PRIMARY KEY,
    merchant_id BIGINT,
    CONSTRAINT fk_shops_merchant FOREIGN KEY (merchant_id) REFERENCES merchants (id)
);

-- 商品
CREATE TABLE products (
    id      BIGINT PRIMARY KEY,
    shop_id BIGINT,
    CONSTRAINT fk_products_shop FOREIGN KEY (shop_id) REFERENCES shops (id)
);

-- 订单
CREATE TABLE orders (
    id       BIGINT PRIMARY KEY,
    user_id  BIGINT,
    shop_id  BIGINT,
    rider_id BIGINT,
    CONSTRAINT fk_orders_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_orders_shop FOREIGN KEY (shop_id) REFERENCES shops (id)
);

-- 订单明细
CREATE TABLE order_items (
    id         BIGINT PRIMARY KEY,
    order_id   BIGINT,
    product_id BIGINT,
    CONSTRAINT fk_order_items_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT fk_order_items_product FOREIGN KEY (product_id) REFERENCES products (id)
);

-- 骑手
CREATE TABLE riders (
    id BIGINT PRIMARY KEY
);

-- 退款申请
CREATE TABLE refund_requests (
    id       BIGINT PRIMARY KEY,
    order_id BIGINT,
    CONSTRAINT fk_refunds_order FOREIGN KEY (order_id) REFERENCES orders (id)
);
