ALTER TABLE shops ADD COLUMN IF NOT EXISTS redemption_fee BIGINT NOT NULL DEFAULT 0 CHECK(redemption_fee BETWEEN 0 AND 9999999999);
ALTER TABLE point_redemptions ADD COLUMN IF NOT EXISTS delivery_fee BIGINT NOT NULL DEFAULT 0 CHECK(delivery_fee>=0);
ALTER TABLE point_redemptions ADD COLUMN IF NOT EXISTS delivery_refunded BIGINT NOT NULL DEFAULT 0 CHECK(delivery_refunded BETWEEN 0 AND delivery_fee);
