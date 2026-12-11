INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'Patient Case Read', 'patient_case_read', 'Allows reading patient cases', false, true, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'patient_case_read');
