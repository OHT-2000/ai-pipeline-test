-- FEAT-004 access control. The user_role table and its role index were created in V002 because identity
-- resolves roles; this migration adds the composite index used by the last-admin check.
CREATE INDEX IF NOT EXISTS idx_user_role_role_user ON user_role (role, user_id);
