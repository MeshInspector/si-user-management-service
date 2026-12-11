INSERT INTO role_templates (uid, role_name, role_description, disabled, auto_assign_to_users,
                            auto_assign_to_groups, auto_upgrade_permission_list, default_role, system_role, priority)
SELECT gen_random_uuid(), 'Service User',
       'Role for API integrations: granted to the service user created together with an API key', false, false,
       false, true, false, false, 750
WHERE NOT EXISTS (SELECT 1 FROM role_templates WHERE role_name = 'Service User');

INSERT INTO role_template_permissions (role_template_id, permission_id)
SELECT service_user.id, rtp.permission_id
FROM role_templates service_user
JOIN role_templates technician ON technician.role_name = 'Technician'
JOIN role_template_permissions rtp ON rtp.role_template_id = technician.id
WHERE service_user.role_name = 'Service User'
ON CONFLICT ON CONSTRAINT uq_role_template_permission DO NOTHING;
