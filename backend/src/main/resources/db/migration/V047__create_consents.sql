-- Story B51 (#449): which privacy notice a member accepted.
--
-- Members who registered before this table have no row, and nothing writes one for them.
--
-- Rollback:
--   DROP TABLE consents;

CREATE TABLE consents (
    id UUID PRIMARY KEY,
    member_id UUID NOT NULL REFERENCES members(id) ON DELETE CASCADE,
    notice_version VARCHAR(40) NOT NULL,
    notice_language VARCHAR(2) NOT NULL CHECK (notice_language IN ('en', 'af', 'zu')),
    accepted_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_consents_member_version UNIQUE (member_id, notice_version)
);

COMMENT ON TABLE consents IS
    'The proof of which privacy notice a member accepted: version, language and time';
