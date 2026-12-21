BEGIN;
-- 旧表的列级非负约束由 PostgreSQL 自动命名。
ALTER TABLE wallets DROP CONSTRAINT IF EXISTS wallets_principal_check;
ALTER TABLE wallets DROP CONSTRAINT IF EXISTS wallets_principal_by_role;
ALTER TABLE wallets ADD CONSTRAINT wallets_principal_by_role CHECK (owner_type='MERCHANT' OR principal>=0);
CREATE INDEX IF NOT EXISTS wallet_tx_release ON wallet_transactions(related_id,kind,created_at);
CREATE INDEX IF NOT EXISTS wallet_payment_merchant ON wallet_payments(merchant_id,order_id);
COMMIT;
