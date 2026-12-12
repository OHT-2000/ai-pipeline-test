-- FEAT-011: marketing banners with scheduling and aggregated daily counters.

CREATE TABLE banner (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    title       TEXT NOT NULL CHECK (char_length(title) BETWEEN 1 AND 120),
    media_id    UUID REFERENCES media_upload (id),
    image_url   TEXT NOT NULL CHECK (image_url LIKE 'https://%' OR image_url LIKE '/%'),
    alt_text    TEXT NOT NULL CHECK (char_length(alt_text) >= 5),
    target_url  TEXT NOT NULL CHECK (target_url LIKE 'https://%'),
    slot        TEXT NOT NULL CHECK (slot IN ('HOME_HERO', 'CATALOG_SIDE', 'LISTING_DETAIL')),
    starts_at   TIMESTAMPTZ NOT NULL,
    ends_at     TIMESTAMPTZ NOT NULL,
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    version     INT NOT NULL DEFAULT 1,
    created_by  UUID REFERENCES app_user (id),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at  TIMESTAMPTZ,
    CONSTRAINT banner_window CHECK (ends_at > starts_at)
);

CREATE INDEX idx_banner_slot ON banner (slot, starts_at, ends_at) WHERE deleted_at IS NULL;

CREATE TABLE banner_daily_stat (
    banner_id   UUID NOT NULL REFERENCES banner (id) ON DELETE CASCADE,
    day         DATE NOT NULL,
    impressions INT NOT NULL DEFAULT 0 CHECK (impressions >= 0),
    clicks      INT NOT NULL DEFAULT 0 CHECK (clicks >= 0),
    PRIMARY KEY (banner_id, day)
);
