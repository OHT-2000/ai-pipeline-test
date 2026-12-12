-- FEAT-012: one row per scheduled job run, so a silent scheduler is visible.

CREATE TABLE IF NOT EXISTS scheduled_job_run (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    job_name      TEXT NOT NULL,
    started_at    TIMESTAMPTZ NOT NULL,
    finished_at   TIMESTAMPTZ NOT NULL,
    claimed_count INT NOT NULL DEFAULT 0 CHECK (claimed_count >= 0),
    failed_count  INT NOT NULL DEFAULT 0 CHECK (failed_count >= 0)
);

CREATE INDEX IF NOT EXISTS idx_job_run_name ON scheduled_job_run (job_name, started_at DESC);
