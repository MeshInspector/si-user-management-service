INSERT INTO role_templates (
    uid,
    role_name,
    role_description,
    disabled,
    auto_assign_to_users,
    auto_assign_to_groups,
    auto_upgrade_permission_list,
    default_role,
    system_role
) VALUES (
    gen_random_uuid(),
    'Manage External IDP',
    'Allows managing external identity providers for the account',
    false,
    false,
    false,
    false,
    false,
    false
);

INSERT INTO role_template_permissions (
    role_template_id,
    permission_id
)
SELECT
    (SELECT id FROM role_templates WHERE role_name = 'Manage External IDP' LIMIT 1),
    (SELECT id FROM permissions WHERE code = 'manage_external_idp' LIMIT 1);