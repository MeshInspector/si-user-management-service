INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Manage External IDP', 'manage_external_idp', 'Allows managing external identity providers', false, false, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'manage_external_idp');