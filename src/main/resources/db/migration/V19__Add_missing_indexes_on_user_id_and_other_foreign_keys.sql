-- Add missing indexes on foreign keys to speed up joins
CREATE INDEX idx_user_roles_user_id ON "user_roles" (user_id);
CREATE INDEX idx_user_groups_user_id ON "user_groups" (user_id);
CREATE INDEX idx_group_roles_group_id ON "group_roles" (group_id);
CREATE INDEX idx_role_permissions_role_id ON "role_permissions" (role_id);