ALTER TABLE "account_billing_state"
    ADD COLUMN can_perform_billable_operations BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE "account_billing_state"
SET can_perform_billable_operations = (access_status = 'ACTIVE');
