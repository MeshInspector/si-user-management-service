UPDATE roles r
SET priority = rt.priority
FROM role_templates rt
WHERE r.role_template_id = rt.id
  AND r.priority = 0;
