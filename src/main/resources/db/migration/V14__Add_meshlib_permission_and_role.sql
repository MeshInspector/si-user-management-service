
INSERT INTO permissions (
    id, uid, name, code, description, disabled, system_permission, created_when, updated_when, created_by
) VALUES (
    nextval('permissions_id_seq'), gen_random_uuid(), 'Use MeshLib', 'use-meshlib', 'Permission to use MeshLib functionality', false, true, now(), now(), 1
);

INSERT INTO roles (
    id, uid, name, account_id, description, disabled, system_role, created_when, updated_when, created_by, auto_assign_to_users, auto_assign_to_groups
) VALUES (
    nextval('roles_id_seq'), gen_random_uuid(), 'Default Meshlib Role', 1, 'Default role for MeshLib users', false, true, now(), now(), 1, true, false
);

INSERT INTO role_permissions (
    id, role_id, permission_id, created_when, created_by
) 
SELECT 
    nextval('role_permissions_id_seq'), 
    (SELECT id FROM roles WHERE name = 'Default Meshlib Role' AND account_id = 1), 
    (SELECT id FROM permissions WHERE code = 'use-meshlib'), 
    now(), 
    1;
