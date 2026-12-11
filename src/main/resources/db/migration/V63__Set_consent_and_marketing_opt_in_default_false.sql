ALTER TABLE "users"
    ALTER COLUMN is_consent_accepted SET DEFAULT FALSE,
    ALTER COLUMN marketing_emails_opt_in SET DEFAULT FALSE;
