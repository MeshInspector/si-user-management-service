CREATE TABLE "user_groups" (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL,
    group_id BIGINT NOT NULL,
    created_when TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by BIGINT
);

ALTER TABLE "user_groups" ADD CONSTRAINT fk_user_group_user
    FOREIGN KEY (user_id) REFERENCES "users" (id);

ALTER TABLE "user_groups" ADD CONSTRAINT fk_user_group_group
    FOREIGN KEY (group_id) REFERENCES "groups" (id);

ALTER TABLE "user_groups" ADD CONSTRAINT uq_user_group
    UNIQUE (user_id, group_id);

ALTER TABLE "user_groups" ADD CONSTRAINT fk_user_groups_created_by
    FOREIGN KEY (created_by) REFERENCES "users" (id);
