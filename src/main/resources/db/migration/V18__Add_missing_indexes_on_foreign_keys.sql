-- Add missing indexes on foreign keys to speed up joins
CREATE INDEX idx_user_groups_group_id ON "user_groups" (group_id);
CREATE INDEX idx_user_roles_role_id ON "user_roles" (role_id);
CREATE INDEX idx_group_roles_role_id ON "group_roles" (role_id);
CREATE INDEX idx_role_permissions_permission_id ON "role_permissions" (permission_id);