-- The moment the member submitted a photo, kept beside the moment the server stored it (B30).
ALTER TABLE issue_photos
    ADD COLUMN submitted_at TIMESTAMPTZ;

UPDATE issue_photos SET submitted_at = created_at;

ALTER TABLE issue_photos
    ALTER COLUMN submitted_at SET DEFAULT now(),
    ALTER COLUMN submitted_at SET NOT NULL;

COMMENT ON COLUMN issue_photos.submitted_at IS
    'When the member submitted the photo in the app, by the phone''s own clock; the time of the upload when the app sent none. Only the photo check uses it.';

-- Rollback:
-- ALTER TABLE issue_photos DROP COLUMN submitted_at;
