ALTER TABLE products ADD COLUMN IF NOT EXISTS points_enabled BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE products ADD COLUMN IF NOT EXISTS points_price BIGINT CHECK (points_price > 0);
ALTER TABLE products ADD COLUMN IF NOT EXISTS points_version BIGINT NOT NULL DEFAULT 0;

CREATE TABLE IF NOT EXISTS point_redemptions (
    order_id BIGINT PRIMARY KEY REFERENCES orders(id),
    user_id BIGINT NOT NULL REFERENCES users(id),
    merchant_id BIGINT NOT NULL REFERENCES merchants(id),
    product_id BIGINT NOT NULL REFERENCES products(id),
    product_name VARCHAR(50) NOT NULL,
    quantity INTEGER NOT NULL CHECK(quantity > 0),
    unit_points BIGINT NOT NULL CHECK(unit_points > 0),
    total_points BIGINT NOT NULL CHECK(total_points = unit_points * quantity),
    spend_id BIGINT NOT NULL UNIQUE REFERENCES point_entries(id),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS redemption_customer ON point_redemptions(user_id,created_at,order_id);
CREATE INDEX IF NOT EXISTS redemption_merchant ON point_redemptions(merchant_id,created_at,order_id);
