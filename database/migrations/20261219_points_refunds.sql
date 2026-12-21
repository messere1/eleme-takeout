-- 抵扣金额为支付时快照。历史未知金额保持 NULL，不能套用当前规则。
ALTER TABLE point_allocations ADD COLUMN IF NOT EXISTS discount_amount DECIMAL(18,2);
ALTER TABLE point_allocations ADD COLUMN IF NOT EXISTS recovered_points BIGINT NOT NULL DEFAULT 0;
ALTER TABLE point_allocations ADD COLUMN IF NOT EXISTS recovered_amount DECIMAL(18,2) NOT NULL DEFAULT 0;

CREATE TABLE IF NOT EXISTS point_reward_events (
    order_id BIGINT PRIMARY KEY, user_id BIGINT NOT NULL REFERENCES users(id),
    paid DECIMAL(18,2) NOT NULL CHECK(paid > 0), occurred_at TIMESTAMP WITH TIME ZONE NOT NULL,
    state VARCHAR(12) NOT NULL DEFAULT 'PENDING', attempts INT NOT NULL DEFAULT 0,
    next_attempt TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS point_event_due ON point_reward_events(state,next_attempt);

CREATE TABLE IF NOT EXISTS point_refunds (
    refund_id BIGINT PRIMARY KEY, order_id BIGINT NOT NULL, user_id BIGINT NOT NULL REFERENCES users(id),
    paid DECIMAL(18,2) NOT NULL, amount DECIMAL(18,2) NOT NULL CHECK(amount > 0 AND amount <= paid),
    returned BIGINT NOT NULL, revoked BIGINT NOT NULL,
    recovered DECIMAL(18,2) NOT NULL, credit DECIMAL(18,2) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS point_refund_order ON point_refunds(order_id);
