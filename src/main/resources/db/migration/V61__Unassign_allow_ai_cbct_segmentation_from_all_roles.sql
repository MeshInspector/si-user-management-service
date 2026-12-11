-- Keep the allow_ai_cbct_segmentation permission but unassign it from every role and
-- template (V59 granted it by default; it should not be assigned to any role).

DELETE FROM role_permissions
WHERE permission_id = (SELECT id FROM permissions WHERE code = 'allow_ai_cbct_segmentation' LIMIT 1);

DELETE FROM role_template_permissions
WHERE permission_id = (SELECT id FROM permissions WHERE code = 'allow_ai_cbct_segmentation' LIMIT 1);
