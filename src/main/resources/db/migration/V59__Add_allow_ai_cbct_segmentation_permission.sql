-- Insert new permission "Allow AI CBCT Segmentation"
INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Allow AI CBCT Segmentation', 'allow_ai_cbct_segmentation', 'Grants access to AI-driven CBCT segmentation API', false, true, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'allow_ai_cbct_segmentation');

-- Grant to the Technician (formerly Default Role), Doctor, Account Owner and
-- Account Administrator role templates -- mirrors allow_ai_segmentation's distribution.
INSERT INTO role_template_permissions (role_template_id, permission_id)
SELECT rt.id, (SELECT id FROM permissions WHERE code = 'allow_ai_cbct_segmentation' LIMIT 1)
FROM role_templates rt
WHERE rt.role_name IN ('Technician', 'Doctor', 'Account Owner', 'Account Administrator')
ON CONFLICT ON CONSTRAINT uq_role_template_permission DO NOTHING;

-- Grant to every materialized role of those templates.
INSERT INTO role_permissions (role_id, permission_id, created_by)
SELECT r.id, (SELECT id FROM permissions WHERE code = 'allow_ai_cbct_segmentation' LIMIT 1), 1
FROM roles r
JOIN role_templates rt ON r.role_template_id = rt.id
WHERE rt.role_name IN ('Technician', 'Doctor', 'Account Owner', 'Account Administrator')
ON CONFLICT ON CONSTRAINT uq_role_permission DO NOTHING;
