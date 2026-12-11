CREATE TABLE "role_permissions" (
    id BIGSERIAL PRIMARY KEY,
    role_id BIGINT NOT NULL,
    permission_id BIGINT NOT NULL,
    created_when TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by BIGINT
);

ALTER TABLE "role_permissions" ADD CONSTRAINT fk_role_permission_role
    FOREIGN KEY (role_id) REFERENCES "roles" (id);

ALTER TABLE "role_permissions" ADD CONSTRAINT fk_role_permission_permission
    FOREIGN KEY (permission_id) REFERENCES "permissions" (id);

ALTER TABLE "role_permissions" ADD CONSTRAINT uq_role_permission
    UNIQUE (role_id, permission_id);

ALTER TABLE "role_permissions" ADD CONSTRAINT fk_role_permissions_created_by
    FOREIGN KEY (created_by) REFERENCES "users" (id);
