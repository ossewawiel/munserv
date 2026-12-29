-- A photo row holds file names. The link is built from the pod's public address when it is read.
ALTER TABLE issue_photos RENAME COLUMN url TO file_name;
ALTER TABLE issue_photos RENAME COLUMN thumbnail_url TO thumbnail_file_name;
UPDATE issue_photos SET file_name = regexp_replace(file_name, '^.*/', ''),
                        thumbnail_file_name = regexp_replace(thumbnail_file_name, '^.*/', '');

-- Rollback (the old host is not kept; put the address of the pod in its place):
-- UPDATE issue_photos SET file_name = $$<public address>/uploads/$$ || file_name,
--                         thumbnail_file_name = $$<public address>/uploads/$$ || thumbnail_file_name;
-- ALTER TABLE issue_photos RENAME COLUMN file_name TO url;
-- ALTER TABLE issue_photos RENAME COLUMN thumbnail_file_name TO thumbnail_url;
