INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Workflow Retainer Export', 'workflow_retainer_export', 'Allows exporting retainer data', false, true, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'workflow_retainer_export');

INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Allow Retainer Workflow', 'allow_retainer_workflow', 'Allows performing retainer workflow steps', false, true, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'allow_retainer_workflow');

INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Allow exporting Case to CMS', 'allow_export_to_cms', 'Allows exporting cases to CMS', false, true, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'allow_export_to_cms');
