ALTER TABLE accounts
    ADD COLUMN region VARCHAR(16) NOT NULL DEFAULT 'OTHER';

ALTER TABLE accounts
    ADD CONSTRAINT chk_accounts_region CHECK (region IN ('US', 'EUROPE', 'OTHER'));

ALTER TABLE users
    ADD COLUMN region_restricted_access BOOLEAN NOT NULL DEFAULT FALSE;
