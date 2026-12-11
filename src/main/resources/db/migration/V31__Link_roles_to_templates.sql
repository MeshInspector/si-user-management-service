UPDATE roles r
SET role_template_id = rt.id
FROM (
    SELECT id
    FROM role_templates
    WHERE role_name = 'Default Role'
    LIMIT 1
) rt
WHERE r.role_template_id IS NULL
  AND r.name = 'Default Role';

UPDATE roles r
SET role_template_id = rt.id
FROM (
    SELECT id
    FROM role_templates
    WHERE role_name = 'Account Administrator'
    LIMIT 1
) rt
WHERE r.role_template_id IS NULL
  AND r.name = 'Account Administrator';

UPDATE roles r
SET role_template_id = rt.id
FROM (
    SELECT id
    FROM role_templates
    WHERE role_name = 'ADMIN'
    LIMIT 1
) rt
WHERE r.role_template_id IS NULL
  AND r.name = 'ADMIN';
