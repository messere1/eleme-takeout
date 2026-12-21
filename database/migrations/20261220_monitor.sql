CREATE TABLE IF NOT EXISTS api_alert_rule (
    id VARCHAR(36) PRIMARY KEY,
    version BIGINT NOT NULL,
    method VARCHAR(12) NOT NULL,
    route VARCHAR(512) NOT NULL,
    metric VARCHAR(32) NOT NULL,
    threshold INTEGER NOT NULL,
    cooldown INTEGER NOT NULL,
    channels VARCHAR(256) NOT NULL,
    enabled BOOLEAN NOT NULL,
    active_key VARCHAR(600) UNIQUE,
    effective_sec BIGINT NOT NULL,
    last_sec BIGINT
);

CREATE TABLE IF NOT EXISTS api_alert_creation (
    admin_id BIGINT NOT NULL,
    request_key VARCHAR(128) NOT NULL,
    payload TEXT NOT NULL,
    result_json TEXT NOT NULL,
    PRIMARY KEY (admin_id, request_key)
);

CREATE TABLE IF NOT EXISTS api_alert_event (
    id VARCHAR(36) PRIMARY KEY,
    rule_id VARCHAR(36) NOT NULL REFERENCES api_alert_rule(id),
    method VARCHAR(12) NOT NULL,
    route VARCHAR(512) NOT NULL,
    metric VARCHAR(32) NOT NULL,
    observed BIGINT NOT NULL,
    threshold INTEGER NOT NULL,
    triggered_sec BIGINT NOT NULL
);
CREATE INDEX IF NOT EXISTS api_alert_event_time ON api_alert_event(triggered_sec, id);

CREATE TABLE IF NOT EXISTS api_alert_delivery (
    event_id VARCHAR(36) NOT NULL REFERENCES api_alert_event(id),
    channel VARCHAR(32) NOT NULL,
    status VARCHAR(12) NOT NULL,
    attempts INTEGER NOT NULL,
    attempted_sec BIGINT,
    PRIMARY KEY (event_id, channel)
);
CREATE INDEX IF NOT EXISTS api_delivery_pending ON api_alert_delivery(status, attempts);
