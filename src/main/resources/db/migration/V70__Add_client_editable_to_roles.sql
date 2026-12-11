ALTER TABLE role_templates ADD COLUMN client_editable BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE roles ADD COLUMN client_editable BOOLEAN NOT NULL DEFAULT TRUE;

UPDATE role_templates
SET client_editable = FALSE
WHERE role_name IN ('Account Owner', 'Sub-Account Manager', 'Manage External IDP', 'Webhook Administrator');

UPDATE roles r
SET client_editable = FALSE
FROM role_templates rt
WHERE r.role_template_id = rt.id
  AND rt.client_editable = FALSE;
