DROP INDEX IF EXISTS idx_role_template_uid;
CREATE UNIQUE INDEX idx_role_template_uid ON role_templates (uid);
