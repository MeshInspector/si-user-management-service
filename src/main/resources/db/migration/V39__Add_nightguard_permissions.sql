-- Insert new permission "Workflow Nightguard Export"
INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Workflow Nightguard Export', 'workflow_nightguard_export', 'Allows Nightguard Export', false, true, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'workflow_nightguard_export');

-- Add permission to Default Role template
INSERT INTO role_template_permissions (
    role_template_id,
    permission_id
)
SELECT
    (SELECT id FROM role_templates WHERE role_name = 'Default Role' LIMIT 1),
    (SELECT id FROM permissions WHERE code = 'workflow_nightguard_export' LIMIT 1)
WHERE NOT EXISTS (
    SELECT 1 FROM role_template_permissions rtp
    WHERE rtp.role_template_id = (SELECT id FROM role_templates WHERE role_name = 'Default Role' LIMIT 1)
      AND rtp.permission_id = (SELECT id FROM permissions WHERE code = 'workflow_nightguard_export' LIMIT 1)
);

-- Add permission to all roles that reference Default Role template
INSERT INTO role_permissions (
    role_id,
    permission_id,
    created_by
)
SELECT
    r.id,
    (SELECT id FROM permissions WHERE code = 'workflow_nightguard_export' LIMIT 1),
    1
FROM roles r
INNER JOIN role_templates rt ON r.role_template_id = rt.id
WHERE rt.role_name = 'Default Role'
  AND NOT EXISTS (
    SELECT 1 FROM role_permissions rp
    WHERE rp.role_id = r.id
      AND rp.permission_id = (SELECT id FROM permissions WHERE code = 'workflow_nightguard_export' LIMIT 1)
  );

-- Insert new permission "Allow Nightguard Workflow"
INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Allow Nightguard Workflow', 'allow_nightguard_workflow', 'Allow Nightguard Product and Workflow', false, true, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'allow_nightguard_workflow');

-- Add permission to Default Role template
INSERT INTO role_template_permissions (
    role_template_id,
    permission_id
)
SELECT
    (SELECT id FROM role_templates WHERE role_name = 'Default Role' LIMIT 1),
    (SELECT id FROM permissions WHERE code = 'allow_nightguard_workflow' LIMIT 1)
WHERE NOT EXISTS (
    SELECT 1 FROM role_template_permissions rtp
    WHERE rtp.role_template_id = (SELECT id FROM role_templates WHERE role_name = 'Default Role' LIMIT 1)
      AND rtp.permission_id = (SELECT id FROM permissions WHERE code = 'allow_nightguard_workflow' LIMIT 1)
);

-- Add permission to all roles that reference Default Role template
INSERT INTO role_permissions (
    role_id,
    permission_id,
    created_by
)
SELECT
    r.id,
    (SELECT id FROM permissions WHERE code = 'allow_nightguard_workflow' LIMIT 1),
    1
FROM roles r
INNER JOIN role_templates rt ON r.role_template_id = rt.id
WHERE rt.role_name = 'Default Role'
  AND NOT EXISTS (
    SELECT 1 FROM role_permissions rp
    WHERE rp.role_id = r.id
      AND rp.permission_id = (SELECT id FROM permissions WHERE code = 'allow_nightguard_workflow' LIMIT 1)
  );