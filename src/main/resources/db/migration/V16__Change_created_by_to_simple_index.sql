-- Drop foreign key constraints on created_by fields (important for performance)
ALTER TABLE "users" DROP CONSTRAINT fk_users_created_by;
ALTER TABLE "accounts" DROP CONSTRAINT fk_accounts_created_by;
ALTER TABLE "groups" DROP CONSTRAINT fk_groups_created_by;
ALTER TABLE "roles" DROP CONSTRAINT fk_roles_created_by;
ALTER TABLE "permissions" DROP CONSTRAINT fk_permissions_created_by;
ALTER TABLE "user_groups" DROP CONSTRAINT fk_user_groups_created_by;
ALTER TABLE "user_roles" DROP CONSTRAINT fk_user_roles_created_by;
ALTER TABLE "group_roles" DROP CONSTRAINT fk_group_roles_created_by;
ALTER TABLE "role_permissions" DROP CONSTRAINT fk_role_permissions_created_by;

-- Create simple indexes on created_by fields
CREATE INDEX idx_users_created_by ON "users" (created_by);
CREATE INDEX idx_accounts_created_by ON "accounts" (created_by);
CREATE INDEX idx_groups_created_by ON "groups" (created_by);
CREATE INDEX idx_roles_created_by ON "roles" (created_by);
CREATE INDEX idx_permissions_created_by ON "permissions" (created_by);
CREATE INDEX idx_user_groups_created_by ON "user_groups" (created_by);
CREATE INDEX idx_user_roles_created_by ON "user_roles" (created_by);
CREATE INDEX idx_group_roles_created_by ON "group_roles" (created_by);
CREATE INDEX idx_role_permissions_created_by ON "role_permissions" (created_by);