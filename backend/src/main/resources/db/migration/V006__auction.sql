-- FEAT-007: auction state, bids, orders created by a close, job runs and idempotency records.

ALTER TABLE listing DROP CONSTRAINT listing_status;
ALTER TABLE listing ADD CONSTRAINT listing_status
    CHECK (status IN ('DRAFT', 'ACTIVE', 'ARCHIVED', 'SUSPENDED', 'SOLD', 'EXPIRED'));

CREATE TABLE auction (
    listing_id           UUID PRIMARY KEY REFERENCES listing (id) ON DELETE CASCADE,
    status               TEXT NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'CLOSED_SOLD', 'CLOSED_UNSOLD')),
    start_price_minor    BIGINT NOT NULL CHECK (start_price_minor > 0),
    reserve_minor        BIGINT CHECK (reserve_minor IS NULL OR reserve_minor > 0),
    buy_now_minor        BIGINT CHECK (buy_now_minor IS NULL OR buy_now_minor > 0),
    increment_minor      BIGINT NOT NULL CHECK (increment_minor > 0),
    currency             CHAR(3) NOT NULL,
    ends_at              TIMESTAMPTZ NOT NULL,
    current_high_bid_id  UUID,
    bid_count            INT NOT NULL DEFAULT 0 CHECK (bid_count >= 0),
    closed_at            TIMESTAMPTZ,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT auction_buy_now_above_start CHECK (buy_now_minor IS NULL OR buy_now_minor >= start_price_minor),
    CONSTRAINT auction_reserve_above_start CHECK (reserve_minor IS NULL OR reserve_minor >= start_price_minor)
);

CREATE INDEX idx_auction_due ON auction (ends_at) WHERE status = 'OPEN';

CREATE TABLE bid (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    listing_id    UUID NOT NULL REFERENCES auction (listing_id) ON DELETE CASCADE,
    bidder_id     UUID NOT NULL REFERENCES app_user (id),
    amount_minor  BIGINT NOT NULL CHECK (amount_minor > 0),
    currency      CHAR(3) NOT NULL,
    status        TEXT NOT NULL CHECK (status IN ('ACTIVE', 'OUTBID', 'WON', 'LOST')),
    placed_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT bid_amount_unique UNIQUE (listing_id, amount_minor)
);

CREATE UNIQUE INDEX bid_one_active ON bid (listing_id) WHERE status = 'ACTIVE';
CREATE INDEX idx_bid_listing_placed ON bid (listing_id, placed_at DESC);

ALTER TABLE auction ADD CONSTRAINT auction_high_bid_fk
    FOREIGN KEY (current_high_bid_id) REFERENCES bid (id);

CREATE TABLE marketplace_order (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    listing_id    UUID NOT NULL UNIQUE REFERENCES listing (id),
    buyer_id      UUID NOT NULL REFERENCES app_user (id),
    amount_minor  BIGINT NOT NULL CHECK (amount_minor > 0),
    currency      CHAR(3) NOT NULL,
    status        TEXT NOT NULL DEFAULT 'PENDING_PAYMENT'
                  CHECK (status IN ('PENDING_PAYMENT', 'PAID', 'CANCELLED')),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
