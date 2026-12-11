-- Revert the rename from V34
UPDATE permissions
SET code = 'allow_ai_segmenation'
WHERE code = 'allow_ai_segmentation';

-- Create a new permission with the correct spelling
INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Allow AI Segmentation', 'allow_ai_segmentation', 'Grants access to AI-driven segmentation API', false, true, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'allow_ai_segmentation');

INSERT INTO role_template_permissions (
    role_template_id,
    permission_id
)
SELECT
    (SELECT id FROM role_templates WHERE role_name = 'Default Role' LIMIT 1),
    (SELECT id FROM permissions WHERE code = 'allow_ai_segmentation' LIMIT 1)
WHERE NOT EXISTS (
    SELECT 1
    FROM role_template_permissions rtp
    JOIN role_templates rt ON rtp.role_template_id = rt.id
    JOIN permissions p ON rtp.permission_id = p.id
    WHERE rt.role_name = 'Default Role' AND p.code = 'allow_ai_segmentation'
);

INSERT INTO role_permissions (
    role_id,
    permission_id,
    created_when,
    created_by
)
SELECT
    r.id,
    (SELECT id FROM permissions WHERE code = 'allow_ai_segmentation' LIMIT 1),
    now(),
    1
FROM roles r
WHERE r.name = 'Default Role'
AND NOT EXISTS (
    SELECT 1
    FROM role_permissions rp
    WHERE rp.role_id = r.id
    AND rp.permission_id = (SELECT id FROM permissions WHERE code = 'allow_ai_segmentation' LIMIT 1)
);
