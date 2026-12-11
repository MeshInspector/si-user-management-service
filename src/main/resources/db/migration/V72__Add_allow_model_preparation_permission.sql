-- No role grants: assigned manually.
INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Allow Model Preparation', 'allow_model_preparation', 'Grants access to the model preparation API', false, true, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'allow_model_preparation');
