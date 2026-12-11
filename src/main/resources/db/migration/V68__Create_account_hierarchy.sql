CREATE TABLE account_hierarchy (
    id BIGSERIAL PRIMARY KEY,
    parent_account_id BIGINT NOT NULL,
    child_account_id BIGINT NOT NULL,
    created_when TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by BIGINT NOT NULL,
    CONSTRAINT fk_account_hierarchy_parent FOREIGN KEY (parent_account_id) REFERENCES accounts (id),
    CONSTRAINT fk_account_hierarchy_child FOREIGN KEY (child_account_id) REFERENCES accounts (id) ON DELETE CASCADE,
    CONSTRAINT uq_account_hierarchy_child UNIQUE (child_account_id),
    CONSTRAINT chk_account_hierarchy_not_self CHECK (parent_account_id <> child_account_id)
);

CREATE INDEX idx_account_hierarchy_parent_account_id ON account_hierarchy (parent_account_id);

INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Manage Sub-Accounts', 'manage_sub_accounts',
       'Allows creating sub-accounts under the own account and listing them', false, false, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'manage_sub_accounts');

INSERT INTO role_templates (uid, role_name, role_description, disabled, auto_assign_to_users,
                            auto_assign_to_groups, auto_upgrade_permission_list, default_role, system_role, priority,
                            app_name)
SELECT gen_random_uuid(), 'Sub-Account Manager',
       'Allows creating sub-accounts under the own account', false, false,
       false, true, false, false, 0, NULL
WHERE NOT EXISTS (SELECT 1 FROM role_templates WHERE role_name = 'Sub-Account Manager');

INSERT INTO role_template_permissions (role_template_id, permission_id)
SELECT rt.id, p.id
FROM role_templates rt
JOIN permissions p ON p.code = 'manage_sub_accounts'
WHERE rt.role_name = 'Sub-Account Manager'
ON CONFLICT ON CONSTRAINT uq_role_template_permission DO NOTHING;
