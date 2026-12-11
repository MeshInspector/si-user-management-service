ALTER TABLE "account_billing_state"
    ADD COLUMN plan_name VARCHAR(255);

UPDATE "account_billing_state"
SET plan_name = CASE
    WHEN plan_code = 'TRIAL' THEN 'Trial'
    WHEN plan_code = 'BETA' THEN 'Beta'
    WHEN plan_code = 'pay_as_you_go' THEN 'Pay As You Go'
    ELSE plan_code
END;

ALTER TABLE "account_billing_state"
    ALTER COLUMN plan_name SET NOT NULL;
