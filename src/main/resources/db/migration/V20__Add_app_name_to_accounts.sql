ALTER TABLE "accounts" ADD COLUMN app_name VARCHAR(255);

UPDATE "accounts" SET app_name = 'MESHINSPECTOR' WHERE app_name IS NULL;

ALTER TABLE "accounts" ALTER COLUMN app_name SET NOT NULL;