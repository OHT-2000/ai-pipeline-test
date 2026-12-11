-- FEAT-005 selling: categories, listings, media and revisions (DB-007..DB-011).

CREATE TABLE category (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    slug       TEXT NOT NULL UNIQUE,
    name       TEXT NOT NULL,
    position   INT  NOT NULL DEFAULT 0,
    active     BOOLEAN NOT NULL DEFAULT TRUE
);

INSERT INTO category (slug, name, position) VALUES
    ('cameras', 'Cameras and optics', 10),
    ('furniture', 'Furniture', 20),
    ('books', 'Books and comics', 30),
    ('electronics', 'Electronics', 40),
    ('fashion', 'Fashion', 50);

CREATE TABLE listing (
    id                        UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    seller_id                 UUID NOT NULL REFERENCES app_user (id),
    category_id               UUID NOT NULL REFERENCES category (id),
    title                     TEXT NOT NULL,
    description               TEXT NOT NULL,
    condition                 TEXT NOT NULL,
    sale_mode                 TEXT NOT NULL,
    status                    TEXT NOT NULL,
    version                   INT  NOT NULL DEFAULT 0,
    price_amount_minor        BIGINT,
    price_currency            CHAR(3),
    auction_start_minor       BIGINT,
    auction_reserve_minor     BIGINT,
    auction_buy_now_minor     BIGINT,
    auction_increment_minor   BIGINT,
    auction_currency          CHAR(3),
    auction_ends_at           TIMESTAMPTZ,
    published_at              TIMESTAMPTZ,
    archived_at               TIMESTAMPTZ,
    suspended_reason_code     TEXT,
    created_at                TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at                TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT listing_title_len CHECK (char_length(title) BETWEEN 5 AND 120),
    CONSTRAINT listing_description_len CHECK (char_length(description) BETWEEN 20 AND 4000),
    CONSTRAINT listing_condition CHECK (condition IN ('NEW', 'LIKE_NEW', 'GOOD', 'FAIR', 'FOR_PARTS')),
    CONSTRAINT listing_sale_mode CHECK (sale_mode IN ('FIXED_PRICE', 'AUCTION')),
    CONSTRAINT listing_status CHECK (status IN ('DRAFT', 'ACTIVE', 'ARCHIVED', 'SUSPENDED', 'SOLD')),
    CONSTRAINT listing_price_positive CHECK (price_amount_minor IS NULL OR price_amount_minor > 0),
    CONSTRAINT listing_terms_match_mode CHECK (
        (sale_mode = 'FIXED_PRICE' AND price_amount_minor IS NOT NULL AND auction_start_minor IS NULL)
        OR (sale_mode = 'AUCTION' AND price_amount_minor IS NULL AND auction_start_minor IS NOT NULL))
);

CREATE INDEX idx_listing_seller ON listing (seller_id, status, updated_at DESC);
CREATE INDEX idx_listing_catalog ON listing (status, published_at DESC);

CREATE TABLE media_upload (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_id            UUID NOT NULL REFERENCES app_user (id),
    object_key          TEXT NOT NULL UNIQUE,
    content_type        TEXT NOT NULL,
    declared_size       BIGINT NOT NULL,
    actual_size         BIGINT,
    width               INT,
    height              INT,
    status              TEXT NOT NULL,
    listing_id          UUID REFERENCES listing (id),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    completed_at        TIMESTAMPTZ,
    CONSTRAINT media_status CHECK (status IN ('PENDING', 'READY', 'REJECTED'))
);

CREATE INDEX idx_media_owner ON media_upload (owner_id, status);

CREATE TABLE listing_image (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    listing_id  UUID NOT NULL REFERENCES listing (id) ON DELETE CASCADE,
    media_id    UUID NOT NULL UNIQUE REFERENCES media_upload (id),
    position    INT  NOT NULL,
    is_primary  BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT listing_image_position UNIQUE (listing_id, position)
);

CREATE UNIQUE INDEX listing_image_one_primary ON listing_image (listing_id) WHERE is_primary;

CREATE TABLE listing_revision (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    listing_id     UUID NOT NULL REFERENCES listing (id) ON DELETE CASCADE,
    actor_id       UUID NOT NULL REFERENCES app_user (id),
    change_summary TEXT NOT NULL,
    snapshot       JSONB NOT NULL,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_listing_revision_listing ON listing_revision (listing_id, created_at DESC);
