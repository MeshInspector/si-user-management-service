INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Account Administrator', 'account_admin', 'Allows account management', false, true, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'account_admin');
