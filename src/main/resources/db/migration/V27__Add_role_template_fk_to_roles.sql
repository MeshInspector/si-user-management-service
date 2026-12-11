ALTER TABLE roles ADD COLUMN role_template_id BIGINT;

ALTER TABLE roles ADD CONSTRAINT fk_roles_role_template
    FOREIGN KEY (role_template_id) REFERENCES role_templates (id)
    ON DELETE SET NULL;

CREATE INDEX idx_roles_role_template_id
    ON roles (role_template_id);