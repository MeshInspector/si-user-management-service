INSERT INTO role_templates (uid, role_name, role_description, disabled, auto_assign_to_users,
                            auto_assign_to_groups, auto_upgrade_permission_list, default_role, system_role)
SELECT gen_random_uuid(), 'Doctor', 'Doctor role with the standard set of clinical permissions', false, false,
       false, true, true, false
WHERE NOT EXISTS (SELECT 1 FROM role_templates WHERE role_name = 'Doctor');

-- 2. Copy the Default Role template's permissions onto the Doctor template
INSERT INTO role_template_permissions (role_template_id, permission_id)
SELECT doctor.id, rtp.permission_id
FROM role_templates doctor
JOIN role_templates src ON src.role_name = 'Default Role'
JOIN role_template_permissions rtp ON rtp.role_template_id = src.id
WHERE doctor.role_name = 'Doctor'
ON CONFLICT ON CONSTRAINT uq_role_template_permission DO NOTHING;

-- 3. Materialize a Doctor role for every account (mirrors V51 backfill)
INSERT INTO roles (uid, name, description, account_id, disabled, system_role,
                   auto_assign_to_users, auto_assign_to_groups,
                   auto_upgrade_permission_list, role_template_id)
SELECT gen_random_uuid(), rt.role_name, rt.role_description, a.id, rt.disabled,
       rt.system_role, rt.auto_assign_to_users, rt.auto_assign_to_groups,
       rt.auto_upgrade_permission_list, rt.id
FROM accounts a
CROSS JOIN role_templates rt
WHERE rt.role_name = 'Doctor'
  AND NOT EXISTS (
      SELECT 1 FROM roles r
      WHERE r.account_id = a.id AND r.role_template_id = rt.id);

-- 4. Copy the Doctor template's permissions onto every Doctor role
INSERT INTO role_permissions (role_id, permission_id, created_by)
SELECT r.id, rtp.permission_id, 1
FROM roles r
JOIN role_templates rt ON r.role_template_id = rt.id AND rt.role_name = 'Doctor'
JOIN role_template_permissions rtp ON rtp.role_template_id = rt.id
ON CONFLICT ON CONSTRAINT uq_role_permission DO NOTHING;
