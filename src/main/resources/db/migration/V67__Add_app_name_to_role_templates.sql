ALTER TABLE role_templates
    ADD COLUMN app_name VARCHAR(32);

UPDATE role_templates
SET app_name = 'SMILEINSPECTOR';

CREATE TEMP TABLE roles_to_delete ON COMMIT DROP AS
SELECT r.id
FROM roles r
JOIN accounts a ON a.id = r.account_id
WHERE a.app_name = 'MESHINSPECTOR'
  AND NOT a.system_account
  AND (SELECT COUNT(*) FROM users u WHERE u.account_id = a.id) = 1
  AND NOT EXISTS (
      SELECT 1
      FROM role_permissions rp
      JOIN permissions p ON p.id = rp.permission_id
      WHERE rp.role_id = r.id
        AND p.code = 'root_admin'
  );

DELETE FROM user_roles WHERE role_id IN (SELECT id FROM roles_to_delete);
DELETE FROM group_roles WHERE role_id IN (SELECT id FROM roles_to_delete);
DELETE FROM role_permissions WHERE role_id IN (SELECT id FROM roles_to_delete);
DELETE FROM roles WHERE id IN (SELECT id FROM roles_to_delete);
