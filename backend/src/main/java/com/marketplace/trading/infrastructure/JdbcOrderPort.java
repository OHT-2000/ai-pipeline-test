package com.marketplace.trading.infrastructure;

import com.marketplace.trading.application.OrderPort;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcOrderPort implements OrderPort {

    private final JdbcTemplate jdbc;

    public JdbcOrderPort(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public UUID createForSale(UUID listingId, UUID buyerId, long amountMinor, String currency) {
        jdbc.update("""
                insert into marketplace_order (listing_id, buyer_id, seller_id, origin, item_price_minor,
                    fee_minor, total_minor, currency, status, payment_due_at)
                select l.id, ?, l.seller_id, 'AUCTION_WIN', ?, 0, ?, ?, 'AWAITING_PAYMENT',
                       now() + interval '48 hours'
                from listing l where l.id = ?
                on conflict (listing_id) do nothing
                """, buyerId, amountMinor, amountMinor, currency, listingId);
        List<UUID> ids = jdbc.queryForList("select id from marketplace_order where listing_id = ?",
                UUID.class, listingId);
        return ids.isEmpty() ? null : ids.get(0);
    }
}
