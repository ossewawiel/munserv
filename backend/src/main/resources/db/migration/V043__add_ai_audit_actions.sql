-- V043__add_ai_audit_actions.sql
-- Description: Audit actions for the pod's AI account
-- Story: B118

ALTER TYPE audit_action_type ADD VALUE 'AI_KEY_SAVED';
ALTER TYPE audit_action_type ADD VALUE 'AI_KEY_REMOVED';
ALTER TYPE audit_action_type ADD VALUE 'AI_LIMIT_CHANGED';
ALTER TYPE audit_action_type ADD VALUE 'AI_KEY_TESTED';

-- DOWN (rollback)
-- PostgreSQL cannot drop a value from an enum type.
