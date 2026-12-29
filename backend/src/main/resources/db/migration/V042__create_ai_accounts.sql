-- V042__create_ai_accounts.sql
-- Description: The pod's own account at the AI provider: the encrypted key and the daily limit
-- Story: B118

CREATE TABLE ai_accounts (
    pod_id               UUID PRIMARY KEY REFERENCES pods(id),
    -- AES-256-GCM with AI_KEY_SECRET, which is not in the database
    key_ciphertext       BYTEA,
    key_nonce            BYTEA,
    key_last_four        VARCHAR(4),
    key_saved_at         TIMESTAMPTZ,
    key_refused_at       TIMESTAMPTZ,
    -- Billionths of a US dollar
    daily_limit_nano_usd BIGINT NOT NULL DEFAULT 1000000000,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT ai_accounts_key_whole_or_none
        CHECK (num_nulls(key_ciphertext, key_nonce, key_last_four, key_saved_at) IN (0, 4))
);

CREATE TRIGGER update_ai_accounts_updated_at
    BEFORE UPDATE ON ai_accounts
    FOR EACH ROW
    EXECUTE FUNCTION update_updated_at_column();

-- DOWN (rollback)
-- DROP TABLE ai_accounts;
