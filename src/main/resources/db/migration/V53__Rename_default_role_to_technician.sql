UPDATE role_templates
SET role_name = 'Technician'
WHERE role_name = 'Default Role';

UPDATE roles
SET name = 'Technician'
WHERE name = 'Default Role';
