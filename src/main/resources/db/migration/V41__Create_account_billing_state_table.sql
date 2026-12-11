CREATE TABLE "account_billing_state" (
    account_id BIGINT PRIMARY KEY,
    plan_code VARCHAR(255) NOT NULL,
    plan_expiry_date TIMESTAMP WITH TIME ZONE,
    plan_status VARCHAR(255) NOT NULL,
    access_status VARCHAR(255) NOT NULL,
    balance_snapshot NUMERIC,
    created_when TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_when TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_account_billing_state_account FOREIGN KEY (account_id) REFERENCES "accounts" (id) ON DELETE CASCADE
);
