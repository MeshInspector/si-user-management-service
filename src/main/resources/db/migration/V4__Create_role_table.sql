CREATE TABLE "roles" (
    id BIGSERIAL PRIMARY KEY,
    uid UUID NOT NULL,
    name VARCHAR(255) NOT NULL,
    account_id BIGINT NOT NULL,
    description VARCHAR(1000),
    disabled BOOLEAN NOT NULL DEFAULT FALSE,
    system_role BOOLEAN NOT NULL DEFAULT FALSE,
    created_when TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_when TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by BIGINT
);

CREATE INDEX idx_roles_uid ON "roles" (uid);
CREATE INDEX idx_roles_disabled ON "roles" (disabled);

ALTER TABLE "roles" ADD CONSTRAINT fk_role_account
    FOREIGN KEY (account_id) REFERENCES "accounts" (id);

ALTER TABLE "roles" ADD CONSTRAINT fk_roles_created_by
    FOREIGN KEY (created_by) REFERENCES "users" (id);
