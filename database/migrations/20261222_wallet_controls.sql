BEGIN;
ALTER TABLE wallets ADD COLUMN IF NOT EXISTS opening_principal BIGINT;
UPDATE wallets SET opening_principal=principal WHERE opening_principal IS NULL;
ALTER TABLE wallets ALTER COLUMN opening_principal SET DEFAULT 0;
ALTER TABLE wallets ALTER COLUMN opening_principal SET NOT NULL;
CREATE TABLE IF NOT EXISTS wallet_principal_entries (
 wallet_id VARCHAR(64) NOT NULL REFERENCES wallets(id), tx_id VARCHAR(64) NOT NULL REFERENCES wallet_transactions(id),
 delta BIGINT NOT NULL, PRIMARY KEY(wallet_id,tx_id)
);
CREATE TABLE IF NOT EXISTS wallet_checks (
 wallet_id VARCHAR(64) PRIMARY KEY REFERENCES wallets(id), checked_at TIMESTAMP WITH TIME ZONE NOT NULL,
 issues VARCHAR(512) NOT NULL
);
CREATE TABLE IF NOT EXISTS merchant_wallet_risk (
 wallet_id VARCHAR(64) PRIMARY KEY REFERENCES wallets(id), cycle_start TIMESTAMP WITH TIME ZONE NOT NULL,
 debt_limit BIGINT NOT NULL CHECK(debt_limit>=0), breached_at TIMESTAMP WITH TIME ZONE,
 suspend_at TIMESTAMP WITH TIME ZONE
);
ALTER TABLE wallet_lots ADD COLUMN IF NOT EXISTS bonus_group VARCHAR(64);
ALTER TABLE wallet_payments ADD COLUMN IF NOT EXISTS bonus_group VARCHAR(64);
ALTER TABLE wallet_withdrawals ADD COLUMN IF NOT EXISTS bonus_group VARCHAR(64);
CREATE INDEX IF NOT EXISTS wallet_group_pay ON wallet_payments(bonus_group);
CREATE INDEX IF NOT EXISTS wallet_group_withdraw ON wallet_withdrawals(bonus_group,status);
-- 将升级前尚存赠金作为一个期初池，仅计算对应充值开始后的订单和成功提现。
UPDATE wallet_lots SET bonus_group=wallet_id WHERE reward_left>0 AND bonus_group IS NULL;
UPDATE wallet_payments p SET bonus_group=t.sender FROM wallet_transactions t
WHERE p.tx_id=t.id AND p.bonus_group IS NULL AND EXISTS (
 SELECT 1 FROM wallet_lots l JOIN wallet_transactions r ON r.id=l.source_id
 WHERE l.bonus_group=t.sender AND r.created_at<=t.created_at);
UPDATE wallet_withdrawals w SET bonus_group=w.wallet_id WHERE w.bonus_group IS NULL AND EXISTS (
 SELECT 1 FROM wallet_lots l JOIN wallet_transactions r ON r.id=l.source_id
 WHERE l.bonus_group=w.wallet_id AND r.created_at<=w.created_at);
COMMIT;
