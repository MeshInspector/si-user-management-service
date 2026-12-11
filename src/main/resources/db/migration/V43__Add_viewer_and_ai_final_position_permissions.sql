-- Insert new permission "Viewer Allow Edit"
INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Viewer Allow Edit', 'viewer_allow_edit', 'Allows editing in viewer', false, false, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'viewer_allow_edit');
-- Add permission to Default Role template
INSERT INTO role_template_permissions (
    role_template_id,
    permission_id
)
SELECT
    (SELECT id FROM role_templates WHERE role_name = 'Default Role' LIMIT 1),
    (SELECT id FROM permissions WHERE code = 'viewer_allow_edit' LIMIT 1)
WHERE NOT EXISTS (
    SELECT 1 FROM role_template_permissions rtp
    WHERE rtp.role_template_id = (SELECT id FROM role_templates WHERE role_name = 'Default Role' LIMIT 1)
      AND rtp.permission_id = (SELECT id FROM permissions WHERE code = 'viewer_allow_edit' LIMIT 1)
);
-- Add permission to all roles that reference Default Role template
INSERT INTO role_permissions (
    role_id,
    permission_id,
    created_by
)
SELECT
    r.id,
    (SELECT id FROM permissions WHERE code = 'viewer_allow_edit' LIMIT 1),
    1
FROM roles r
INNER JOIN role_templates rt ON r.role_template_id = rt.id
WHERE rt.role_name = 'Default Role'
  AND NOT EXISTS (
    SELECT 1 FROM role_permissions rp
    WHERE rp.role_id = r.id
      AND rp.permission_id = (SELECT id FROM permissions WHERE code = 'viewer_allow_edit' LIMIT 1)
  );

-- Insert new permission "Viewer Allow Reject"
INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Viewer Allow Reject', 'viewer_allow_reject', 'Allows rejecting in viewer', false, false, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'viewer_allow_reject');
-- Add permission to Default Role template
INSERT INTO role_template_permissions (
    role_template_id,
    permission_id
)
SELECT
    (SELECT id FROM role_templates WHERE role_name = 'Default Role' LIMIT 1),
    (SELECT id FROM permissions WHERE code = 'viewer_allow_reject' LIMIT 1)
WHERE NOT EXISTS (
    SELECT 1 FROM role_template_permissions rtp
    WHERE rtp.role_template_id = (SELECT id FROM role_templates WHERE role_name = 'Default Role' LIMIT 1)
      AND rtp.permission_id = (SELECT id FROM permissions WHERE code = 'viewer_allow_reject' LIMIT 1)
);
-- Add permission to all roles that reference Default Role template
INSERT INTO role_permissions (
    role_id,
    permission_id,
    created_by
)
SELECT
    r.id,
    (SELECT id FROM permissions WHERE code = 'viewer_allow_reject' LIMIT 1),
    1
FROM roles r
INNER JOIN role_templates rt ON r.role_template_id = rt.id
WHERE rt.role_name = 'Default Role'
  AND NOT EXISTS (
    SELECT 1 FROM role_permissions rp
    WHERE rp.role_id = r.id
      AND rp.permission_id = (SELECT id FROM permissions WHERE code = 'viewer_allow_reject' LIMIT 1)
  );

-- Insert new permission "Viewer Allow Approve"
INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Viewer Allow Approve', 'viewer_allow_approve', 'Allows approving in viewer', false, false, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'viewer_allow_approve');
-- Add permission to Default Role template
INSERT INTO role_template_permissions (
    role_template_id,
    permission_id
)
SELECT
    (SELECT id FROM role_templates WHERE role_name = 'Default Role' LIMIT 1),
    (SELECT id FROM permissions WHERE code = 'viewer_allow_approve' LIMIT 1)
WHERE NOT EXISTS (
    SELECT 1 FROM role_template_permissions rtp
    WHERE rtp.role_template_id = (SELECT id FROM role_templates WHERE role_name = 'Default Role' LIMIT 1)
      AND rtp.permission_id = (SELECT id FROM permissions WHERE code = 'viewer_allow_approve' LIMIT 1)
);
-- Add permission to all roles that reference Default Role template
INSERT INTO role_permissions (
    role_id,
    permission_id,
    created_by
)
SELECT
    r.id,
    (SELECT id FROM permissions WHERE code = 'viewer_allow_approve' LIMIT 1),
    1
FROM roles r
INNER JOIN role_templates rt ON r.role_template_id = rt.id
WHERE rt.role_name = 'Default Role'
  AND NOT EXISTS (
    SELECT 1 FROM role_permissions rp
    WHERE rp.role_id = r.id
      AND rp.permission_id = (SELECT id FROM permissions WHERE code = 'viewer_allow_approve' LIMIT 1)
  );

-- Insert new permission "Permission Allow AI Final Position"
INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Permission Allow AI Final Position', 'permission_allow_ai_final_position', 'Allows AI final position', false, false, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'permission_allow_ai_final_position');
-- Add permission to Default Role template
INSERT INTO role_template_permissions (
    role_template_id,
    permission_id
)
SELECT
    (SELECT id FROM role_templates WHERE role_name = 'Default Role' LIMIT 1),
    (SELECT id FROM permissions WHERE code = 'permission_allow_ai_final_position' LIMIT 1)
WHERE NOT EXISTS (
    SELECT 1 FROM role_template_permissions rtp
    WHERE rtp.role_template_id = (SELECT id FROM role_templates WHERE role_name = 'Default Role' LIMIT 1)
      AND rtp.permission_id = (SELECT id FROM permissions WHERE code = 'permission_allow_ai_final_position' LIMIT 1)
);
-- Add permission to all roles that reference Default Role template
INSERT INTO role_permissions (
    role_id,
    permission_id,
    created_by
)
SELECT
    r.id,
    (SELECT id FROM permissions WHERE code = 'permission_allow_ai_final_position' LIMIT 1),
    1
FROM roles r
INNER JOIN role_templates rt ON r.role_template_id = rt.id
WHERE rt.role_name = 'Default Role'
  AND NOT EXISTS (
    SELECT 1 FROM role_permissions rp
    WHERE rp.role_id = r.id
      AND rp.permission_id = (SELECT id FROM permissions WHERE code = 'permission_allow_ai_final_position' LIMIT 1)
  );

-- Insert new permission "Allow AI Final Position"
INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Allow AI Final Position', 'allow_ai_final_position', 'Allows AI final position', false, false, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'allow_ai_final_position');
-- Add permission to Default Role template
INSERT INTO role_template_permissions (
    role_template_id,
    permission_id
)
SELECT
    (SELECT id FROM role_templates WHERE role_name = 'Default Role' LIMIT 1),
    (SELECT id FROM permissions WHERE code = 'allow_ai_final_position' LIMIT 1)
WHERE NOT EXISTS (
    SELECT 1 FROM role_template_permissions rtp
    WHERE rtp.role_template_id = (SELECT id FROM role_templates WHERE role_name = 'Default Role' LIMIT 1)
      AND rtp.permission_id = (SELECT id FROM permissions WHERE code = 'allow_ai_final_position' LIMIT 1)
);
-- Add permission to all roles that reference Default Role template
INSERT INTO role_permissions (
    role_id,
    permission_id,
    created_by
)
SELECT
    r.id,
    (SELECT id FROM permissions WHERE code = 'allow_ai_final_position' LIMIT 1),
    1
FROM roles r
INNER JOIN role_templates rt ON r.role_template_id = rt.id
WHERE rt.role_name = 'Default Role'
  AND NOT EXISTS (
    SELECT 1 FROM role_permissions rp
    WHERE rp.role_id = r.id
      AND rp.permission_id = (SELECT id FROM permissions WHERE code = 'allow_ai_final_position' LIMIT 1)
  );