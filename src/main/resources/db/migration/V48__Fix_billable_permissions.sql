UPDATE "permissions"
SET billable = FALSE
WHERE code IN (
    'allow_ai_segmenation',
    'allow_ai_segmentation',
    'allow_ai_articulation',
    'allow_ai_final_position',
    'permission_allow_ai_final_position',
    'allow_export_to_cms'
);

UPDATE "permissions"
SET billable = TRUE
WHERE code IN (
    'workflow_export',
    'allow_create_new_case'
);
