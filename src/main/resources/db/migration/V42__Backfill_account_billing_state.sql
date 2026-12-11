WITH plan AS (
    SELECT
        a.id AS account_id,
        CASE WHEN a.account_name LIKE '%@meshinspector.com%' THEN 'BETA' ELSE 'TRIAL' END AS plan_code
    FROM accounts a
    WHERE NOT EXISTS (
        SELECT 1 FROM account_billing_state bs WHERE bs.account_id = a.id
    )
)
INSERT INTO account_billing_state (account_id, plan_code, plan_status, access_status)
SELECT
    account_id,
    plan_code,
    plan_code,
    'ACTIVE'
FROM plan;
