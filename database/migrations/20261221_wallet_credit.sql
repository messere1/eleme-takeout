BEGIN;
ALTER TABLE wallets ALTER COLUMN grace_days SET DEFAULT 30;
-- Preserve explicitly configured policies and all dates already recorded on debts.
UPDATE wallets w SET grace_days=30, version=version+1
WHERE w.grace_days=7 AND NOT EXISTS (
 SELECT 1 FROM wallet_audit a WHERE a.target=w.id AND a.action='CREDIT_POLICY'
);
ALTER TABLE wallets ADD COLUMN IF NOT EXISTS credit_reward BIGINT NOT NULL DEFAULT 0 CHECK(credit_reward>=0 AND credit_reward<=credit_limit);
ALTER TABLE wallet_debts ADD COLUMN IF NOT EXISTS original_principal BIGINT;
ALTER TABLE wallet_debts ADD COLUMN IF NOT EXISTS reward_granted BIGINT NOT NULL DEFAULT 0 CHECK(reward_granted>=0);
-- Preserve the original credit and historical due dates.
UPDATE wallet_debts d SET original_principal=COALESCE(
 (SELECT p.credit FROM wallet_payments p WHERE p.order_id=d.order_id),d.outstanding)
WHERE d.original_principal IS NULL;
ALTER TABLE wallet_debts ALTER COLUMN original_principal SET NOT NULL;
COMMIT;
