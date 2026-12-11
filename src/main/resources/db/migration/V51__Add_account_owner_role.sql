-- Add the "account owner" permission + default-role template (new accounts get it via
-- createAccountInitialRoles/assignDefaultRolesOnUser); the backfill below covers existing accounts.

INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Account Owner', 'account_owner', 'Designates the owner of the account', false, true, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'account_owner');

INSERT INTO role_templates (uid, role_name, role_description, disabled, auto_assign_to_users,
                            auto_assign_to_groups, auto_upgrade_permission_list, default_role, system_role)
SELECT gen_random_uuid(), 'Account Owner', 'Designates the owner of the account', false, false,
       false, true, true, false
WHERE NOT EXISTS (SELECT 1 FROM role_templates WHERE role_name = 'Account Owner');

INSERT INTO role_template_permissions (role_template_id, permission_id)
SELECT rt.id, p.id
FROM role_templates rt
CROSS JOIN permissions p
WHERE rt.role_name = 'Account Owner' AND p.code = 'account_owner'
ON CONFLICT ON CONSTRAINT uq_role_template_permission DO NOTHING;

-- Backfill existing accounts (mirrors V50).
INSERT INTO roles (uid, name, description, account_id, disabled, system_role,
                   auto_assign_to_users, auto_assign_to_groups,
                   auto_upgrade_permission_list, role_template_id)
SELECT gen_random_uuid(), rt.role_name, rt.role_description, a.id, rt.disabled,
       rt.system_role, rt.auto_assign_to_users, rt.auto_assign_to_groups,
       rt.auto_upgrade_permission_list, rt.id
FROM accounts a
CROSS JOIN role_templates rt
WHERE rt.role_name = 'Account Owner'
  AND NOT EXISTS (
      SELECT 1 FROM roles r
      WHERE r.account_id = a.id AND r.role_template_id = rt.id);

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, rtp.permission_id
FROM roles r
JOIN role_templates rt ON r.role_template_id = rt.id
JOIN role_template_permissions rtp ON rtp.role_template_id = rt.id
WHERE rt.role_name = 'Account Owner'
ON CONFLICT ON CONSTRAINT uq_role_permission DO NOTHING;

INSERT INTO user_roles (user_id, role_id)
SELECT a.account_owner_id, r.id
FROM accounts a
JOIN users u ON u.id = a.account_owner_id
JOIN role_templates rt ON rt.role_name = 'Account Owner'
JOIN roles r ON r.account_id = a.id AND r.role_template_id = rt.id
ON CONFLICT ON CONSTRAINT uq_user_role DO NOTHING;
