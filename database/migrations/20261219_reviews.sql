CREATE TABLE IF NOT EXISTS order_reviews (
    id BIGINT PRIMARY KEY,
    order_id BIGINT NOT NULL UNIQUE REFERENCES orders(id),
    user_id BIGINT NOT NULL REFERENCES users(id),
    shop_id BIGINT NOT NULL REFERENCES shops(id),
    rating INT NOT NULL CHECK (rating BETWEEN 1 AND 5),
    content VARCHAR(500) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    reward_state VARCHAR(12) NOT NULL DEFAULT 'PENDING',
    attempts INT NOT NULL DEFAULT 0,
    next_attempt TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS review_shop_time ON order_reviews(shop_id,created_at,id);
CREATE INDEX IF NOT EXISTS review_reward_due ON order_reviews(reward_state,next_attempt);

INSERT INTO point_rules(rule_id,version,kind,channel,enabled,priority,effective_from,effective_to,
    recorded_at,fixed_points,points_per_yuan,valid_days,max_discount_bps)
SELECT 3,1,'EARN','REVIEW_PUBLISHED',TRUE,0,'2000-01-01 00:00:00+00','2100-01-01 00:00:00+00',
    '2000-01-01 00:00:00+00',5,0,365,NULL WHERE NOT EXISTS (SELECT 1 FROM point_rules WHERE rule_id=3);
