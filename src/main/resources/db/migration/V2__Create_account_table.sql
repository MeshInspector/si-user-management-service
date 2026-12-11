CREATE TABLE "accounts" (
    id BIGSERIAL PRIMARY KEY,
    uid UUID NOT NULL,
    account_name VARCHAR(255) NOT NULL,
    account_owner_id BIGINT,
    disabled BOOLEAN NOT NULL DEFAULT FALSE,
    created_when TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_when TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    system_account BOOLEAN NOT NULL DEFAULT FALSE,
    created_by BIGINT
);

CREATE INDEX idx_accounts_uid ON "accounts" (uid);
CREATE INDEX idx_accounts_disabled ON "accounts" (disabled);

ALTER TABLE "users" ADD CONSTRAINT fk_user_account
    FOREIGN KEY (account_id) REFERENCES "accounts" (id);

CREATE INDEX idx_accounts_owner_id ON "accounts" (account_owner_id);

ALTER TABLE "accounts" ADD CONSTRAINT fk_accounts_created_by
    FOREIGN KEY (created_by) REFERENCES "users" (id);
