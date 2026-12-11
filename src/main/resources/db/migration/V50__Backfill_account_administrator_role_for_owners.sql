-- Backfill the "Account Administrator" role for accounts created before roles
-- were materialized from templates on account creation. Mirrors
-- AccountService.createAccountInitialRoles + UserService.assignDefaultRolesOnUser.

INSERT INTO roles (uid, name, description, account_id, disabled, system_role,
                   auto_assign_to_users, auto_assign_to_groups,
                   auto_upgrade_permission_list, role_template_id)
SELECT gen_random_uuid(), rt.role_name, rt.role_description, a.id, rt.disabled,
       rt.system_role, rt.auto_assign_to_users, rt.auto_assign_to_groups,
       rt.auto_upgrade_permission_list, rt.id
FROM accounts a
CROSS JOIN role_templates rt
WHERE rt.role_name = 'Account Administrator'
  AND NOT EXISTS (
      SELECT 1 FROM roles r
      WHERE r.account_id = a.id AND r.role_template_id = rt.id);

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, rtp.permission_id
FROM roles r
JOIN role_templates rt ON r.role_template_id = rt.id
JOIN role_template_permissions rtp ON rtp.role_template_id = rt.id
WHERE rt.role_name = 'Account Administrator'
ON CONFLICT ON CONSTRAINT uq_role_permission DO NOTHING;

INSERT INTO user_roles (user_id, role_id)
SELECT a.account_owner_id, r.id
FROM accounts a
JOIN users u ON u.id = a.account_owner_id
JOIN role_templates rt ON rt.role_name = 'Account Administrator'
JOIN roles r ON r.account_id = a.id AND r.role_template_id = rt.id
ON CONFLICT ON CONSTRAINT uq_user_role DO NOTHING;
