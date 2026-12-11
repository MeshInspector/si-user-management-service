INSERT INTO permissions (uid, name, code, description, disabled, system_permission, created_by)
SELECT gen_random_uuid(), 'CMS Cases Unlock', 'cms_cases_unlock', 'Allows unlocking cases in CMS', false, false, 1
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'cms_cases_unlock');
