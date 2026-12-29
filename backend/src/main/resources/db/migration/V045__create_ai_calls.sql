-- V045__create_ai_calls.sql
-- Description: One row for each call to the AI service: what it may cost and what it did cost
-- Story: B119

CREATE TABLE ai_calls (
    id                UUID PRIMARY KEY,
    pod_id            UUID NOT NULL REFERENCES pods(id),
    helper            VARCHAR(30) NOT NULL,
    model             VARCHAR(100) NOT NULL,
    -- The calendar day in the pod's time zone
    day               DATE NOT NULL,
    -- Billionths of a US dollar. cost_nano_usd stays NULL while the call runs, and when what it cost is unknown
    reserved_nano_usd BIGINT NOT NULL,
    cost_nano_usd     BIGINT,
    input_tokens      BIGINT,
    output_tokens     BIGINT,
    result            VARCHAR(20),
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_ai_calls_pod_day ON ai_calls (pod_id, day);

CREATE TRIGGER update_ai_calls_updated_at
    BEFORE UPDATE ON ai_calls
    FOR EACH ROW
    EXECUTE FUNCTION update_updated_at_column();

-- DOWN (rollback)
-- DROP TABLE ai_calls;
