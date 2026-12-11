INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Manage Webhook Configurations', 'manage_webhook_configurations',
       'Allows configuring webhooks for the own account', false, false, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'manage_webhook_configurations');

INSERT INTO role_templates (uid, role_name, role_description, disabled, auto_assign_to_users,
                            auto_assign_to_groups, auto_upgrade_permission_list, default_role, system_role, priority,
                            app_name)
SELECT gen_random_uuid(), 'Webhook Administrator',
       'Allows configuring webhooks for the own account', false, false,
       false, true, false, false, 0, NULL
WHERE NOT EXISTS (SELECT 1 FROM role_templates WHERE role_name = 'Webhook Administrator');

INSERT INTO role_template_permissions (role_template_id, permission_id)
SELECT rt.id, p.id
FROM role_templates rt
JOIN permissions p ON p.code = 'manage_webhook_configurations'
WHERE rt.role_name = 'Webhook Administrator'
ON CONFLICT ON CONSTRAINT uq_role_template_permission DO NOTHING;
