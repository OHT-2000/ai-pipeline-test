-- FEAT-008: orders become payable, with a simulated payment and an append-only ledger.

ALTER TABLE marketplace_order RENAME COLUMN amount_minor TO item_price_minor;

ALTER TABLE marketplace_order ADD COLUMN fee_minor BIGINT NOT NULL DEFAULT 0 CHECK (fee_minor >= 0);
ALTER TABLE marketplace_order ADD COLUMN total_minor BIGINT;
UPDATE marketplace_order SET total_minor = item_price_minor + fee_minor;
ALTER TABLE marketplace_order ALTER COLUMN total_minor SET NOT NULL;

ALTER TABLE marketplace_order ADD COLUMN seller_id UUID REFERENCES app_user (id);
UPDATE marketplace_order o SET seller_id = l.seller_id FROM listing l WHERE l.id = o.listing_id;
ALTER TABLE marketplace_order ALTER COLUMN seller_id SET NOT NULL;

ALTER TABLE marketplace_order ADD COLUMN origin TEXT NOT NULL DEFAULT 'BUY_NOW';
UPDATE marketplace_order o SET origin = CASE WHEN l.sale_mode = 'AUCTION' THEN 'AUCTION_WIN' ELSE 'BUY_NOW' END
    FROM listing l WHERE l.id = o.listing_id;

ALTER TABLE marketplace_order ADD COLUMN payment_due_at TIMESTAMPTZ;
UPDATE marketplace_order SET payment_due_at = created_at + INTERVAL '48 hours';
ALTER TABLE marketplace_order ALTER COLUMN payment_due_at SET NOT NULL;

ALTER TABLE marketplace_order ADD COLUMN paid_at TIMESTAMPTZ;
ALTER TABLE marketplace_order ADD COLUMN completed_at TIMESTAMPTZ;
ALTER TABLE marketplace_order ADD COLUMN cancelled_at TIMESTAMPTZ;

ALTER TABLE marketplace_order DROP CONSTRAINT marketplace_order_status_check;
UPDATE marketplace_order SET status = 'AWAITING_PAYMENT' WHERE status = 'PENDING_PAYMENT';
ALTER TABLE marketplace_order ADD CONSTRAINT marketplace_order_status_check
    CHECK (status IN ('AWAITING_PAYMENT', 'PAID', 'COMPLETED', 'CANCELLED', 'EXPIRED'));
ALTER TABLE marketplace_order ADD CONSTRAINT order_origin_check
    CHECK (origin IN ('BUY_NOW', 'AUCTION_WIN'));
ALTER TABLE marketplace_order ADD CONSTRAINT order_total_check
    CHECK (total_minor = item_price_minor + fee_minor);
ALTER TABLE marketplace_order ADD CONSTRAINT order_parties_check
    CHECK (buyer_id <> seller_id);

CREATE INDEX idx_order_buyer ON marketplace_order (buyer_id, created_at DESC);
CREATE INDEX idx_order_seller ON marketplace_order (seller_id, created_at DESC);
CREATE INDEX idx_order_payment_due ON marketplace_order (payment_due_at) WHERE status = 'AWAITING_PAYMENT';
CREATE INDEX idx_order_paid_at ON marketplace_order (paid_at) WHERE status = 'PAID';

CREATE TABLE payment (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id     UUID NOT NULL REFERENCES marketplace_order (id) ON DELETE CASCADE,
    provider     TEXT NOT NULL CHECK (provider IN ('SIMULATED')),
    status       TEXT NOT NULL CHECK (status IN ('CAPTURED')),
    reference    TEXT NOT NULL,
    amount_minor BIGINT NOT NULL CHECK (amount_minor >= 0),
    currency     CHAR(3) NOT NULL,
    captured_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX payment_one_captured ON payment (order_id) WHERE status = 'CAPTURED';

CREATE TABLE ledger_entry (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id     UUID NOT NULL REFERENCES marketplace_order (id) ON DELETE CASCADE,
    account      TEXT NOT NULL CHECK (account IN ('BUYER', 'SELLER', 'PLATFORM')),
    direction    TEXT NOT NULL CHECK (direction IN ('DEBIT', 'CREDIT')),
    amount_minor BIGINT NOT NULL CHECK (amount_minor >= 0),
    currency     CHAR(3) NOT NULL,
    description  TEXT,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ledger_entry_unique UNIQUE (order_id, account, direction)
);

CREATE TRIGGER ledger_entry_immutable BEFORE UPDATE OR DELETE ON ledger_entry
    FOR EACH ROW EXECUTE FUNCTION reject_mutation();
