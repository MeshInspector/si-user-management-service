CREATE TABLE "group_roles" (
    id BIGSERIAL PRIMARY KEY,
    group_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    created_when TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by BIGINT
);

ALTER TABLE "group_roles" ADD CONSTRAINT fk_group_role_group
    FOREIGN KEY (group_id) REFERENCES "groups" (id);

ALTER TABLE "group_roles" ADD CONSTRAINT fk_group_role_role
    FOREIGN KEY (role_id) REFERENCES "roles" (id);

ALTER TABLE "group_roles" ADD CONSTRAINT uq_group_role
    UNIQUE (group_id, role_id);

ALTER TABLE "group_roles" ADD CONSTRAINT fk_group_roles_created_by
    FOREIGN KEY (created_by) REFERENCES "users" (id);
