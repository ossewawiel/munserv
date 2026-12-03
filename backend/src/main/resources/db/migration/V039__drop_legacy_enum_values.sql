-- V039__drop_legacy_enum_values.sql
-- Description: issue_type and member_status hold only the values of the Kotlin enums (#61)
-- Author: Claude
-- Date: 2026-12-03
-- Rollback: not reversible for data; recreate the old types with the V028 pattern (new type, ALTER COLUMN USING, drop old, rename) adding back 'graffiti', 'road_damage' and 'pending'

-- Postgres cannot remove an enum value, so each type is replaced by a new one.

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM issues WHERE type = 'graffiti') THEN
        RAISE EXCEPTION 'V039 refused: issues of type graffiti exist; reclassify them by hand first (#61)';
    END IF;
END $$;

UPDATE members SET status = 'pending_approval' WHERE status = 'pending';

CREATE TYPE issue_type_new AS ENUM (
    'pothole', 'water_leak', 'sewage_leak', 'traffic_light', 'street_light', 'illegal_dumping', 'other'
);
ALTER TABLE issues ALTER COLUMN type TYPE issue_type_new USING type::text::issue_type_new;
DROP TYPE issue_type;
ALTER TYPE issue_type_new RENAME TO issue_type;

CREATE TYPE member_status_new AS ENUM ('pending_approval', 'active', 'suspended', 'deleted');
ALTER TABLE members ALTER COLUMN status DROP DEFAULT;
ALTER TABLE members ALTER COLUMN status TYPE member_status_new USING status::text::member_status_new;
ALTER TABLE members ALTER COLUMN status SET DEFAULT 'active';
DROP TYPE member_status;
ALTER TYPE member_status_new RENAME TO member_status;
