
-- 1. Technician must no longer be auto-assigned to users, nor handed to account owners
--    as a default role — its permissions now live on Account Owner / Account Administrator.
UPDATE role_templates
SET auto_assign_to_users = false,
    default_role = false
WHERE role_name = 'Technician';

UPDATE roles r
SET auto_assign_to_users = false
FROM role_templates rt
WHERE r.role_template_id = rt.id
  AND rt.role_name = 'Technician';

-- 2. Copy the Technician template's permissions onto the Account Owner and
--    Account Administrator templates.
INSERT INTO role_template_permissions (role_template_id, permission_id)
SELECT dst.id, tech_rtp.permission_id
FROM role_templates dst
JOIN role_templates tech ON tech.role_name = 'Technician'
JOIN role_template_permissions tech_rtp ON tech_rtp.role_template_id = tech.id
WHERE dst.role_name IN ('Account Owner', 'Account Administrator')
ON CONFLICT ON CONSTRAINT uq_role_template_permission DO NOTHING;

-- 3. Copy each account's Technician role permissions onto that same account's
--    Account Owner and Account Administrator roles.
INSERT INTO role_permissions (role_id, permission_id, created_by)
SELECT dst.id, tech_rp.permission_id, 1
FROM roles dst
JOIN role_templates dst_rt ON dst.role_template_id = dst_rt.id
    AND dst_rt.role_name IN ('Account Owner', 'Account Administrator')
JOIN roles tech ON tech.account_id = dst.account_id
JOIN role_templates tech_rt ON tech.role_template_id = tech_rt.id
    AND tech_rt.role_name = 'Technician'
JOIN role_permissions tech_rp ON tech_rp.role_id = tech.id
ON CONFLICT ON CONSTRAINT uq_role_permission DO NOTHING;
