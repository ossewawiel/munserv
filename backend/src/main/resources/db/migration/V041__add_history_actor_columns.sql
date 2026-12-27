-- FIX255 (#255): name the ground admin or the support grant that changed an issue's state.
-- Old rows are not backfilled: they do not say who acted.
--
-- Rollback:
--   ALTER TABLE issue_state_history DROP CONSTRAINT ck_issue_state_history_one_actor;
--   ALTER TABLE issue_state_history DROP COLUMN changed_by_member_id, DROP COLUMN changed_by_grant_id;

ALTER TABLE issue_state_history
    ADD COLUMN changed_by_member_id UUID NULL REFERENCES members(id) ON DELETE SET NULL,
    ADD COLUMN changed_by_grant_id UUID NULL REFERENCES support_grants(id) ON DELETE SET NULL;

ALTER TABLE issue_state_history
    ADD CONSTRAINT ck_issue_state_history_one_actor
        CHECK (num_nonnulls(changed_by, changed_by_member_id, changed_by_grant_id) <= 1);

COMMENT ON COLUMN issue_state_history.changed_by_member_id IS
    'Ground admin whose verification answer moved the issue. NULL when another actor or none made the change, or the member was deleted.';
COMMENT ON COLUMN issue_state_history.changed_by_grant_id IS
    'Support grant under which the change was made. NULL when another actor or none made the change, or the grant was deleted.';
