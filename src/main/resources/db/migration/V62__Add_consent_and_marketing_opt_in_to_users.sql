ALTER TABLE "users"
    ADD COLUMN is_consent_accepted     BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN marketing_emails_opt_in BOOLEAN NOT NULL DEFAULT TRUE;
