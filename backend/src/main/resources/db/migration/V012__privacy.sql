-- FEAT-013: privacy requests, plus indexes for the retention job.

CREATE TABLE IF NOT EXISTS privacy_request (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id            UUID NOT NULL REFERENCES app_user (id),
    request_type       TEXT NOT NULL CHECK (request_type IN ('EXPORT', 'ERASURE')),
    status             TEXT NOT NULL CHECK (status IN ('REQUESTED', 'COMPLETED', 'CANCELLED', 'DEFERRED')),
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    completed_at       TIMESTAMPTZ,
    grace_ends_at      TIMESTAMPTZ,
    archive            BYTEA,
    archive_expires_at TIMESTAMPTZ,
    reason             TEXT
);

CREATE INDEX IF NOT EXISTS idx_privacy_user ON privacy_request (user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_privacy_open ON privacy_request (request_type, status);
CREATE UNIQUE INDEX IF NOT EXISTS uq_privacy_open_erasure ON privacy_request (user_id)
    WHERE request_type = 'ERASURE' AND status IN ('REQUESTED', 'DEFERRED');

CREATE INDEX IF NOT EXISTS idx_refresh_expires ON refresh_token (expires_at);
CREATE INDEX IF NOT EXISTS idx_login_attempt_time ON login_attempt (attempted_at);
CREATE INDEX IF NOT EXISTS idx_idempotency_created ON idempotency_key (created_at);
