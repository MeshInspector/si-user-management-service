ALTER TABLE role_template_permissions
    DROP CONSTRAINT IF EXISTS fk_role_template_permission_permission;

ALTER TABLE role_template_permissions
    DROP CONSTRAINT IF EXISTS fk_role_template_permission_role_template;

-- Add the foreign key constraints with ON DELETE CASCADE
ALTER TABLE role_template_permissions
    ADD CONSTRAINT fk_role_template_permission_permission
    FOREIGN KEY (permission_id) REFERENCES permissions (id) ON DELETE CASCADE;

ALTER TABLE role_template_permissions
    ADD CONSTRAINT fk_role_template_permission_role_template
    FOREIGN KEY (role_template_id) REFERENCES role_templates (id) ON DELETE CASCADE;
