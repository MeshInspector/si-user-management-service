INSERT INTO accounts (
    id, uid, account_name, account_owner_id, disabled, created_when, updated_when, created_by, system_account
) VALUES (
    1, gen_random_uuid(), 'MeshLib', NULL, false, now(), now(), NULL, true
);

INSERT INTO users (
    id, uid, first_name, last_name, email, disabled, created_when, updated_when, created_by, account_id, "system_user"
) VALUES (
    1, gen_random_uuid(), 'Admin', 'User', 'admin@example.com', false, now(), now(), NULL, 1, true
);

UPDATE accounts SET account_owner_id = 1 WHERE id = 1;

INSERT INTO roles (
    id, uid, name, account_id, description, disabled, system_role, created_when, updated_when, created_by
) VALUES (
    1, gen_random_uuid(), 'ADMIN', 1, 'Administrator role with full access', false, true, now(), now(), 1
);

INSERT INTO permissions (
    id, uid, name, code, description, disabled, system_permission, created_when, updated_when, created_by
) VALUES (
    1, gen_random_uuid(), 'Root Admin', 'root_admin', 'Root administrator permission with full access', false, true, now(), now(), 1
);

INSERT INTO role_permissions (
    id, role_id, permission_id, created_when, created_by
) VALUES (
    1, 1, 1, now(), 1
);

INSERT INTO user_roles (
    id, user_id, role_id, created_when, created_by
) VALUES (
    1, 1, 1, now(), 1
);

-- Update sequences to skip the manually inserted IDs
SELECT setval('users_id_seq', (SELECT MAX(id) FROM users));
SELECT setval('accounts_id_seq', (SELECT MAX(id) FROM accounts));
SELECT setval('roles_id_seq', (SELECT MAX(id) FROM roles));
SELECT setval('permissions_id_seq', (SELECT MAX(id) FROM permissions));
SELECT setval('role_permissions_id_seq', (SELECT MAX(id) FROM role_permissions));
SELECT setval('user_roles_id_seq', (SELECT MAX(id) FROM user_roles));
