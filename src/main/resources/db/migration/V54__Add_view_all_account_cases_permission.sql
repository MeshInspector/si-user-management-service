-- Create the "View All Account Cases" permission and grant it to the Technician role template
-- (formerly Default Role, renamed in V53) and every role materialized from it.

INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'View All Account Cases', 'view_all_account_cases',
       'Allows viewing all cases within the account', false, false, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'view_all_account_cases');

INSERT INTO role_template_permissions (
    role_template_id,
    permission_id
)
SELECT
    (SELECT id FROM role_templates WHERE role_name = 'Technician' LIMIT 1),
    (SELECT id FROM permissions WHERE code = 'view_all_account_cases' LIMIT 1)
WHERE NOT EXISTS (
    SELECT 1 FROM role_template_permissions rtp
    WHERE rtp.role_template_id = (SELECT id FROM role_templates WHERE role_name = 'Technician' LIMIT 1)
      AND rtp.permission_id = (SELECT id FROM permissions WHERE code = 'view_all_account_cases' LIMIT 1)
);

INSERT INTO role_permissions (
    role_id,
    permission_id,
    created_by
)
SELECT
    r.id,
    (SELECT id FROM permissions WHERE code = 'view_all_account_cases' LIMIT 1),
    1
FROM roles r
INNER JOIN role_templates rt ON r.role_template_id = rt.id
WHERE rt.role_name = 'Technician'
  AND NOT EXISTS (
    SELECT 1 FROM role_permissions rp
    WHERE rp.role_id = r.id
      AND rp.permission_id = (SELECT id FROM permissions WHERE code = 'view_all_account_cases' LIMIT 1)
  );
