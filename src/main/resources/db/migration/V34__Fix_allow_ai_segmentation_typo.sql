-- Fix typo in permission code: allow_ai_segmenation -> allow_ai_segmentation
UPDATE permissions
SET code = 'allow_ai_segmentation'
WHERE code = 'allow_ai_segmenation';
