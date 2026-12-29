-- A photo row holds file names. The link is built from the pod's public address when it is read.
ALTER TABLE issue_photos RENAME COLUMN url TO file_name;
ALTER TABLE issue_photos RENAME COLUMN thumbnail_url TO thumbnail_file_name;
UPDATE issue_photos SET file_name = regexp_replace(file_name, '^.*/', ''),
                        thumbnail_file_name = regexp_replace(thumbnail_file_name, '^.*/', '');
