-- "One service user per account" is an invariant ApiIntegrationService only holds with a check-then-insert:
-- two concurrent integration creations both read no row under READ COMMITTED and both insert, and
-- findByAccountIdAndServiceUser then returns whichever row the planner picks.

-- Demote rather than delete any extra service user an earlier race already created: rows may be referenced
-- by issued tokens and by role and group assignments, so they stay as ordinary users for an operator to sort out.
UPDATE users u
SET service_user = FALSE
WHERE u.service_user
  AND u.id <> (
      SELECT MIN(s.id)
      FROM users s
      WHERE s.account_id = u.account_id
        AND s.service_user
  );

CREATE UNIQUE INDEX idx_users_account_id_service_user ON users (account_id) WHERE service_user;
