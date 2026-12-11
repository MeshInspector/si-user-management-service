CREATE INDEX idx_roles_template_id ON roles(role_template_id) WHERE role_template_id IS NOT NULL;
CREATE INDEX idx_roles_auto_upgrade ON roles(auto_upgrade_permission_list) WHERE auto_upgrade_permission_list = TRUE;
