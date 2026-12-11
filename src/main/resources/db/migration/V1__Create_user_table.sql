CREATE TABLE "users" (
    id BIGSERIAL PRIMARY KEY,
    uid UUID NOT NULL,
    first_name VARCHAR(255) NOT NULL,
    last_name VARCHAR(255) NOT NULL,
    email VARCHAR(255) NOT NULL,
    disabled BOOLEAN NOT NULL DEFAULT FALSE,
    created_when TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_when TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "system_user" BOOLEAN NOT NULL DEFAULT FALSE,
    created_by BIGINT,
    account_id BIGINT NOT NULL
);

CREATE INDEX idx_users_uid ON "users" (uid);
CREATE INDEX idx_users_disabled ON "users" (disabled);
ALTER TABLE "users" ADD CONSTRAINT fk_users_created_by FOREIGN KEY (created_by) REFERENCES "users" (id);
