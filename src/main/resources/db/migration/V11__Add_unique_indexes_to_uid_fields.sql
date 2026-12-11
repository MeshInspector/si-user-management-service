-- Remove old indexes and add unique indexes to uid fields in various tables

DROP INDEX IF EXISTS idx_users_uid;
CREATE UNIQUE INDEX idx_users_uid ON "users" (uid);

DROP INDEX IF EXISTS idx_accounts_uid;
CREATE UNIQUE INDEX idx_accounts_uid ON "accounts" (uid);

DROP INDEX IF EXISTS idx_groups_uid;
CREATE UNIQUE INDEX idx_groups_uid ON "groups" (uid);

DROP INDEX IF EXISTS idx_roles_uid;
CREATE UNIQUE INDEX idx_roles_uid ON "roles" (uid);

DROP INDEX IF EXISTS idx_permissions_uid;
CREATE UNIQUE INDEX idx_permissions_uid ON "permissions" (uid);