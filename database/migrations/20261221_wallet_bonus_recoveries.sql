BEGIN;

-- Amounts withheld from withdrawal proceeds for previously spent bonus, in cents.
CREATE TABLE IF NOT EXISTS wallet_bonus_recoveries (
 withdrawal_id VARCHAR(64) NOT NULL,
 lot_id BIGINT NOT NULL,
 order_id BIGINT NOT NULL,
 amount BIGINT NOT NULL CHECK(amount>0),
 refunded BIGINT NOT NULL DEFAULT 0 CHECK(refunded BETWEEN 0 AND amount),
 PRIMARY KEY(withdrawal_id,lot_id,order_id),
 FOREIGN KEY(withdrawal_id,lot_id) REFERENCES wallet_reservations(withdrawal_id,lot_id),
 FOREIGN KEY(order_id,lot_id) REFERENCES wallet_bonus_spend(order_id,lot_id)
);
CREATE INDEX IF NOT EXISTS wallet_recovery_spend ON wallet_bonus_recoveries(lot_id,order_id);

-- Older withdrawals did not store the order allocation. Only backfill an
-- unambiguous single lot and single outstanding spend. Never re-credit balances.
WITH single_lot AS (
 SELECT withdrawal_id,MIN(lot_id) AS lot_id FROM wallet_reservations
 GROUP BY withdrawal_id HAVING COUNT(*)=1
), single_spend AS (
 SELECT lot_id,MIN(order_id) AS order_id FROM wallet_bonus_spend
 GROUP BY lot_id HAVING COUNT(*)=1 AND MAX(restored)=0
), candidates AS (
 SELECT w.id AS withdrawal_id,l.lot_id,s.order_id,w.amount-w.fee-w.net AS amount,
        SUM(w.amount-w.fee-w.net) OVER (PARTITION BY l.lot_id) AS total
 FROM wallet_withdrawals w JOIN single_lot l ON l.withdrawal_id=w.id
 JOIN single_spend s ON s.lot_id=l.lot_id
 WHERE w.status IN ('PENDING','SUCCEEDED') AND w.amount-w.fee>w.net
)
INSERT INTO wallet_bonus_recoveries(withdrawal_id,lot_id,order_id,amount)
SELECT c.withdrawal_id,c.lot_id,c.order_id,c.amount
FROM candidates c JOIN wallet_bonus_spend b ON b.order_id=c.order_id AND b.lot_id=c.lot_id
JOIN wallet_payments p ON p.order_id=b.order_id
JOIN wallet_transactions t ON t.id=p.tx_id
JOIN wallet_withdrawals w ON w.id=c.withdrawal_id
WHERE c.total<=b.spent AND t.created_at<=w.created_at
AND NOT EXISTS (SELECT 1 FROM wallet_bonus_recoveries r WHERE r.withdrawal_id=c.withdrawal_id)
ON CONFLICT DO NOTHING;
COMMIT;
