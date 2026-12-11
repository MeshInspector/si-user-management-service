ALTER TABLE "users"
    ALTER COLUMN created_when TYPE TIMESTAMP,
    ALTER COLUMN updated_when TYPE TIMESTAMP;

ALTER TABLE "accounts" 
    ALTER COLUMN created_when TYPE TIMESTAMP,
    ALTER COLUMN updated_when TYPE TIMESTAMP;

ALTER TABLE "groups" 
    ALTER COLUMN created_when TYPE TIMESTAMP,
    ALTER COLUMN updated_when TYPE TIMESTAMP;

ALTER TABLE "roles" 
    ALTER COLUMN created_when TYPE TIMESTAMP,
    ALTER COLUMN updated_when TYPE TIMESTAMP;

ALTER TABLE "permissions" 
    ALTER COLUMN created_when TYPE TIMESTAMP,
    ALTER COLUMN updated_when TYPE TIMESTAMP;

ALTER TABLE "user_groups" 
    ALTER COLUMN created_when TYPE TIMESTAMP;

ALTER TABLE "user_roles" 
    ALTER COLUMN created_when TYPE TIMESTAMP;

ALTER TABLE "group_roles" 
    ALTER COLUMN created_when TYPE TIMESTAMP;

ALTER TABLE "role_permissions" 
    ALTER COLUMN created_when TYPE TIMESTAMP;