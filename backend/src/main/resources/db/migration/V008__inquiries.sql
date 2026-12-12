-- FEAT-009: private buyer–seller threads. No email or phone is ever stored here.

CREATE TABLE inquiry_thread (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    listing_id  UUID NOT NULL REFERENCES listing (id) ON DELETE CASCADE,
    buyer_id    UUID NOT NULL REFERENCES app_user (id),
    seller_id   UUID NOT NULL REFERENCES app_user (id),
    status      TEXT NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'CLOSED')),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    closed_at   TIMESTAMPTZ,
    CONSTRAINT thread_one_per_buyer UNIQUE (listing_id, buyer_id),
    CONSTRAINT thread_parties_check CHECK (buyer_id <> seller_id)
);

CREATE INDEX idx_thread_buyer ON inquiry_thread (buyer_id, updated_at DESC);
CREATE INDEX idx_thread_seller ON inquiry_thread (seller_id, updated_at DESC);

CREATE TABLE inquiry_message (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    thread_id  UUID NOT NULL REFERENCES inquiry_thread (id) ON DELETE CASCADE,
    sender_id  UUID NOT NULL REFERENCES app_user (id),
    body       TEXT NOT NULL CHECK (char_length(body) BETWEEN 1 AND 2000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_message_thread ON inquiry_message (thread_id, created_at);
