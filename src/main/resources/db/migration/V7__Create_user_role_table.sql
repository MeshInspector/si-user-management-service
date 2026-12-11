CREATE TABLE "user_roles" (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    created_when TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by BIGINT
);

ALTER TABLE "user_roles" ADD CONSTRAINT fk_user_role_user
    FOREIGN KEY (user_id) REFERENCES "users" (id);

ALTER TABLE "user_roles" ADD CONSTRAINT fk_user_role_role
    FOREIGN KEY (role_id) REFERENCES "roles" (id);

ALTER TABLE "user_roles" ADD CONSTRAINT uq_user_role
    UNIQUE (user_id, role_id);

ALTER TABLE "user_roles" ADD CONSTRAINT fk_user_roles_created_by
    FOREIGN KEY (created_by) REFERENCES "users" (id);
