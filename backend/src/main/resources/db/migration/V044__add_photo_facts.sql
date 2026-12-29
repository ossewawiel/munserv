-- The time and place that the camera wrote into a photo, kept beside it (B20).
ALTER TABLE issue_photos
    ADD COLUMN taken_at TIMESTAMPTZ NULL,
    ADD COLUMN taken_location GEOGRAPHY(POINT, 4326) NULL;

COMMENT ON COLUMN issue_photos.taken_at IS
    'When the camera says the photo was taken. Null when the file held no readable time, or the photo predates this column. Only the photo check reads it.';
COMMENT ON COLUMN issue_photos.taken_location IS
    'Where the camera says the photo was taken. Null when the file held no readable place (many phones leave it out), or the photo predates this column. Only the photo check reads it.';

-- Rollback:
-- ALTER TABLE issue_photos DROP COLUMN taken_at, DROP COLUMN taken_location;
