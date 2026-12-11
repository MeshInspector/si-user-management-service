-- Insert default permissions (we need them everywhere and rely on them)

-- allow_ai_segmenation
INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Allow AI Segmentation', 'allow_ai_segmenation', 'Grants access to AI-driven segmentation tools', false, true, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'allow_ai_segmenation');

-- allow_ai_articulation
INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Allow AI Articulation', 'allow_ai_articulation', 'Grants access to AI articulation features', false, true, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'allow_ai_articulation');

-- use-meshlib
INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Use MeshLib', 'use-meshlib', 'Permission to use MeshLib functionality', false, true, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'use-meshlib');

-- workflow_facial_occlusal_setup
INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Workflow: Facial & Occlusal Setup', 'workflow_facial_occlusal_setup', 'Allows performing facial and occlusal setup steps', false, true, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'workflow_facial_occlusal_setup');

-- workflow_segmentation
INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Workflow: Segmentation', 'workflow_segmentation', 'Allows performing segmentation workflow steps', false, true, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'workflow_segmentation');

-- workflow_articulation
INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Workflow: Articulation', 'workflow_articulation', 'Allows performing articulation workflow steps', false, true, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'workflow_articulation');

-- workflow_match_teeth
INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Workflow: Match Teeth', 'workflow_match_teeth', 'Allows matching teeth within the workflow', false, true, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'workflow_match_teeth');

-- workflow_fi_pos
INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Workflow: FI POS', 'workflow_fi_pos', 'Allows performing the FI POS step in the workflow', false, true, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'workflow_fi_pos');

-- workflow_staging
INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Workflow: Staging', 'workflow_staging', 'Allows staging steps in the workflow', false, true, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'workflow_staging');

-- workflow_export
INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Workflow: Export', 'workflow_export', 'Allows exporting results from the workflow', false, true, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'workflow_export');

-- workflow_veneer_trim_line
INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Workflow: Veneer Trim Line', 'workflow_veneer_trim_line', 'Allows creating and editing veneer trim lines', false, true, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'workflow_veneer_trim_line');

-- workflow_veneer_generation
INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Workflow: Veneer Generation', 'workflow_veneer_generation', 'Allows generating veneers within the workflow', false, true, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'workflow_veneer_generation');

-- allow_open_case
INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Allow Open Case', 'allow_open_case', 'Allows opening cases', false, true, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'allow_open_case');

-- allow_create_new_case
INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Allow Create New Case', 'allow_create_new_case', 'Allows creating new cases', false, true, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'allow_create_new_case');

-- allow_save_case
INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Allow Save Case', 'allow_save_case', 'Allows saving case changes', false, true, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'allow_save_case');

-- cms_cases_read
INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'CMS Cases Read', 'cms_cases_read', 'Allows reading cases in CMS', false, true, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'cms_cases_read');

-- cms_cases_write
INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'CMS Cases Write', 'cms_cases_write', 'Allows creating and modifying cases in CMS', false, true, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'cms_cases_write');
