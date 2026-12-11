CREATE TABLE role_templates (
    id BIGSERIAL PRIMARY KEY,
    uid UUID NOT NULL,
    role_name VARCHAR(255) NOT NULL,
    role_description VARCHAR(1000),
    disabled BOOLEAN NOT NULL DEFAULT FALSE, -- created roles from this template will be disabled
    auto_assign_to_users BOOLEAN NOT NULL DEFAULT FALSE, -- auto-assign to new users in the account
    auto_assign_to_groups BOOLEAN NOT NULL DEFAULT FALSE, -- auto-assign to new groups in the account
    auto_upgrade_permission_list BOOLEAN NOT NULL DEFAULT FALSE, -- auto-upgrade permission list when the template changes
    default_role BOOLEAN NOT NULL DEFAULT FALSE, -- will be created on account creation and assigned on account owner
    system_role BOOLEAN NOT NULL DEFAULT FALSE, -- system role, cannot be deleted or modified
    created_when TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by BIGINT
);

CREATE TABLE role_template_permissions (
    id BIGSERIAL PRIMARY KEY,
    role_template_id BIGINT NOT NULL,
    permission_id BIGINT NOT NULL
);

ALTER TABLE role_template_permissions ADD CONSTRAINT fk_role_template_permission_role_template
    FOREIGN KEY (role_template_id) REFERENCES role_templates (id);

ALTER TABLE role_template_permissions ADD CONSTRAINT fk_role_template_permission_permission
    FOREIGN KEY (permission_id) REFERENCES permissions (id);

ALTER TABLE role_template_permissions ADD CONSTRAINT uq_role_template_permission
    UNIQUE (role_template_id, permission_id);

CREATE INDEX idx_role_template_permissions_permission_id
    ON role_template_permissions (permission_id);

CREATE INDEX idx_role_template_uid
    ON role_templates(uid);