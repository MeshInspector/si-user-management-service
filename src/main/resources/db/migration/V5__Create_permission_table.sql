CREATE TABLE "permissions" (
    id BIGSERIAL PRIMARY KEY,
    uid UUID NOT NULL,
    name VARCHAR(255) NOT NULL,
    code VARCHAR(100) NOT NULL,
    description VARCHAR(1000),
    disabled BOOLEAN NOT NULL DEFAULT FALSE,
    system_permission BOOLEAN NOT NULL DEFAULT FALSE,
    created_when TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_when TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by BIGINT
);

CREATE INDEX idx_permissions_uid ON "permissions" (uid);
CREATE INDEX idx_permissions_disabled ON "permissions" (disabled);

ALTER TABLE "permissions" ADD CONSTRAINT fk_permissions_created_by
    FOREIGN KEY (created_by) REFERENCES "users" (id);
