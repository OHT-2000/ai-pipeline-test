-- FEAT-010: reports, moderator actions and the audit trail that proves them.

CREATE TABLE report (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    listing_id       UUID NOT NULL REFERENCES listing (id) ON DELETE CASCADE,
    reporter_id      UUID NOT NULL REFERENCES app_user (id),
    reason_code      TEXT NOT NULL CHECK (reason_code IN
                        ('PROHIBITED_ITEM', 'FRAUD', 'MISLEADING', 'OFFENSIVE', 'SPAM', 'OTHER')),
    details          TEXT CHECK (details IS NULL OR char_length(details) <= 2000),
    status           TEXT NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'ACTIONED', 'DISMISSED')),
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    resolved_at      TIMESTAMPTZ,
    resolved_by      UUID REFERENCES app_user (id),
    resolution_notes TEXT,
    CONSTRAINT report_one_per_reporter UNIQUE (listing_id, reporter_id)
);

CREATE INDEX idx_report_status ON report (status, created_at);

CREATE TABLE moderation_action (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    actor_id    UUID NOT NULL REFERENCES app_user (id),
    action      TEXT NOT NULL CHECK (action IN ('HIDE', 'RESTORE', 'SUSPEND', 'UNSUSPEND', 'RESOLVE')),
    target_type TEXT NOT NULL CHECK (target_type IN ('LISTING', 'USER', 'REPORT')),
    target_id   UUID NOT NULL,
    reason_code TEXT,
    notes       TEXT,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_action_target ON moderation_action (target_type, target_id, created_at DESC);
