UPDATE account_billing_state
SET balance_snapshot = 0
WHERE balance_snapshot IS NULL;

ALTER TABLE account_billing_state
    ALTER COLUMN balance_snapshot SET DEFAULT 0,
    ALTER COLUMN balance_snapshot SET NOT NULL;
