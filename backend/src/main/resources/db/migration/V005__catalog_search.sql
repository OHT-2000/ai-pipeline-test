-- FEAT-006: read-only catalog search. No existing column changes (DB-012).

ALTER TABLE listing
    ADD COLUMN search_vector tsvector
    GENERATED ALWAYS AS (to_tsvector('simple', coalesce(title, '') || ' ' || coalesce(description, ''))) STORED;

CREATE INDEX idx_listing_search_vector ON listing USING gin (search_vector);

-- Default browse order: newest first, only rows the catalog can show.
CREATE INDEX idx_listing_catalog_newest
    ON listing (published_at DESC, id DESC)
    WHERE status = 'ACTIVE';

CREATE INDEX idx_listing_catalog_category
    ON listing (category_id, published_at DESC)
    WHERE status = 'ACTIVE';

-- "Ending soon" needs the auction end time for live auctions only.
CREATE INDEX idx_listing_catalog_ending
    ON listing (auction_ends_at ASC, id)
    WHERE status = 'ACTIVE' AND sale_mode = 'AUCTION';

CREATE INDEX idx_listing_catalog_price
    ON listing ((coalesce(price_amount_minor, auction_start_minor)), id)
    WHERE status = 'ACTIVE';
