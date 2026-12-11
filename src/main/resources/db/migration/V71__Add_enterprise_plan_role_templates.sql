ALTER TABLE role_templates ADD COLUMN plan_code VARCHAR(64);

INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Manage Regions', 'can_manage_regions',
       'Allows managing regions for the own account', false, false, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'can_manage_regions');

INSERT INTO role_templates (uid, role_name, role_description, disabled, auto_assign_to_users,
                            auto_assign_to_groups, auto_upgrade_permission_list, default_role, system_role, priority,
                            app_name, client_editable, plan_code)
SELECT gen_random_uuid(), 'Region Administrator',
       'Allows managing regions for the own account', false, false,
       false, true, true, false, 0, 'SMILEINSPECTOR', false, 'enterprise'
WHERE NOT EXISTS (SELECT 1 FROM role_templates WHERE role_name = 'Region Administrator');

INSERT INTO role_template_permissions (role_template_id, permission_id)
SELECT rt.id, p.id
FROM role_templates rt
JOIN permissions p ON p.code = 'can_manage_regions'
WHERE rt.role_name = 'Region Administrator'
ON CONFLICT ON CONSTRAINT uq_role_template_permission DO NOTHING;

UPDATE role_templates
SET plan_code = 'enterprise',
    default_role = TRUE
WHERE role_name IN ('Webhook Administrator', 'Manage External IDP', 'Region Administrator');

UPDATE role_templates
SET app_name = 'SMILEINSPECTOR'
WHERE app_name IS DISTINCT FROM 'SMILEINSPECTOR';
