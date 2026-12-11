ALTER TABLE role_templates
    ADD COLUMN priority INTEGER NOT NULL DEFAULT 0;

ALTER TABLE roles
    ADD COLUMN priority INTEGER NOT NULL DEFAULT 0; -- All custom roles will have lower priority

UPDATE role_templates
SET priority = CASE role_name
    WHEN 'ADMIN'                 THEN 1000
    WHEN 'Account Owner'         THEN 950
    WHEN 'Account Administrator' THEN 900
    WHEN 'Technician'            THEN 850
    WHEN 'Doctor'                THEN 800
END
WHERE role_name IN ('ADMIN', 'Account Owner', 'Account Administrator', 'Technician', 'Doctor');

UPDATE roles r
SET priority = rt.priority
FROM role_templates rt
WHERE r.role_template_id = rt.id;

CREATE INDEX idx_roles_priority ON roles (priority);
