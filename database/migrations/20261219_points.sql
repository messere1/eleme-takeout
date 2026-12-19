CREATE SEQUENCE IF NOT EXISTS point_ids START WITH 100;

CREATE TABLE IF NOT EXISTS point_rules (
    rule_id BIGINT NOT NULL, version INT NOT NULL,
    kind VARCHAR(12) NOT NULL, channel VARCHAR(32) NOT NULL,
    enabled BOOLEAN NOT NULL, priority INT NOT NULL,
    effective_from TIMESTAMP WITH TIME ZONE NOT NULL,
    effective_to TIMESTAMP WITH TIME ZONE NOT NULL,
    recorded_at TIMESTAMP WITH TIME ZONE NOT NULL,
    fixed_points INT, points_per_yuan INT NOT NULL, valid_days INT, max_discount_bps INT,
    creator BIGINT, request_key VARCHAR(128),
    PRIMARY KEY(rule_id, version), UNIQUE(creator, request_key),
    CHECK(effective_from < effective_to)
);

INSERT INTO point_rules(rule_id,version,kind,channel,enabled,priority,effective_from,effective_to,
    recorded_at,fixed_points,points_per_yuan,valid_days,max_discount_bps)
SELECT 1,1,'EARN','ORDER_COMPLETED',TRUE,0,'2000-01-01 00:00:00+00','2100-01-01 00:00:00+00',
    '2000-01-01 00:00:00+00',0,1,365,NULL WHERE NOT EXISTS (SELECT 1 FROM point_rules WHERE rule_id=1);
INSERT INTO point_rules(rule_id,version,kind,channel,enabled,priority,effective_from,effective_to,
    recorded_at,fixed_points,points_per_yuan,valid_days,max_discount_bps)
SELECT 2,1,'REDEEM','ORDER_CHECKOUT',TRUE,0,'2000-01-01 00:00:00+00','2100-01-01 00:00:00+00',
    '2000-01-01 00:00:00+00',NULL,100,NULL,2000 WHERE NOT EXISTS (SELECT 1 FROM point_rules WHERE rule_id=2);

CREATE TABLE IF NOT EXISTS point_accounts (
    user_id BIGINT PRIMARY KEY REFERENCES users(id),
    pending_offset_points BIGINT NOT NULL DEFAULT 0 CHECK(pending_offset_points >= 0)
);

CREATE TABLE IF NOT EXISTS point_entries (
    id BIGINT PRIMARY KEY, user_id BIGINT NOT NULL REFERENCES point_accounts(user_id),
    type VARCHAR(12) NOT NULL, delta BIGINT NOT NULL, balance_after BIGINT NOT NULL,
    business_id VARCHAR(128) NOT NULL, rule_id BIGINT, rule_version INT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    UNIQUE(user_id,type,business_id),
    FOREIGN KEY(rule_id,rule_version) REFERENCES point_rules(rule_id,version)
);
CREATE INDEX IF NOT EXISTS point_history ON point_entries(user_id,created_at,id);

CREATE TABLE IF NOT EXISTS point_lots (
    id BIGINT PRIMARY KEY, user_id BIGINT NOT NULL REFERENCES point_accounts(user_id),
    source_entry_id BIGINT NOT NULL UNIQUE REFERENCES point_entries(id),
    granted_points BIGINT NOT NULL, remaining_points BIGINT NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CHECK(remaining_points BETWEEN 0 AND granted_points)
);
CREATE INDEX IF NOT EXISTS point_expiry ON point_lots(user_id,expires_at,id);

CREATE TABLE IF NOT EXISTS point_allocations (
    spend_entry_id BIGINT NOT NULL REFERENCES point_entries(id),
    lot_id BIGINT NOT NULL REFERENCES point_lots(id),
    used_points BIGINT NOT NULL CHECK(used_points > 0),
    returned_points BIGINT NOT NULL DEFAULT 0 CHECK(returned_points BETWEEN 0 AND used_points),
    PRIMARY KEY(spend_entry_id,lot_id)
);
