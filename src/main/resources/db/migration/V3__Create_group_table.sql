CREATE TABLE "groups" (
    id BIGSERIAL PRIMARY KEY,
    uid UUID NOT NULL,
    name VARCHAR(255) NOT NULL,
    account_id BIGINT NOT NULL,
    disabled BOOLEAN NOT NULL DEFAULT FALSE,
    created_when TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_when TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by BIGINT
);

CREATE INDEX idx_groups_uid ON "groups" (uid);
CREATE INDEX idx_groups_disabled ON "groups" (disabled);

ALTER TABLE "groups" ADD CONSTRAINT fk_group_account
    FOREIGN KEY (account_id) REFERENCES "accounts" (id);

ALTER TABLE "groups" ADD CONSTRAINT fk_groups_created_by
    FOREIGN KEY (created_by) REFERENCES "users" (id);
