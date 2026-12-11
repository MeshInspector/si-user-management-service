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
    'ADMIN',
    'System administrator role with full access to all features',
    false,
    false,
    false,
    true,
    false,
    true
);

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
    'Account Administrator',
    'Allows account management',
    false,
    false,
    false,
    true,
    true,
    false
);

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
    'Default Role',
    'Default role automatically assigned to new users within the account',
    false,
    true,
    false,
    true,
    true,
    false
);


INSERT INTO role_template_permissions (
    role_template_id,
    permission_id
)
SELECT
    (SELECT id FROM role_templates WHERE role_name = 'ADMIN' LIMIT 1),
    (SELECT id FROM permissions WHERE code = 'root_admin' LIMIT 1);


INSERT INTO role_template_permissions (
    role_template_id,
    permission_id
)
SELECT
    (SELECT id FROM role_templates WHERE role_name = 'Account Administrator' LIMIT 1),
    (SELECT id FROM permissions WHERE code = 'account_admin' LIMIT 1);


INSERT INTO role_template_permissions (
    role_template_id,
    permission_id
)
SELECT
    rt.id,
    p.id
FROM
    (SELECT id FROM role_templates WHERE role_name = 'Default Role' LIMIT 1) rt
CROSS JOIN
    permissions p
WHERE p.code IN (
    'workflow_articulation',
    'allow_ai_articulation',
    'workflow_fi_pos',
    'allow_create_new_case',
    'allow_export_to_cms',
    'workflow_retainer_export',
    'allow_ai_segmenation',
    'workflow_veneer_trim_line',
    'workflow_veneer_generation',
    'use-meshlib',
    'workflow_facial_occlusal_setup',
    'allow_retainer_workflow',
    'workflow_export',
    'cms_cases_read',
    'workflow_segmentation',
    'allow_open_case',
    'workflow_match_teeth',
    'cms_cases_write',
    'allow_save_case',
    'workflow_staging'
);
