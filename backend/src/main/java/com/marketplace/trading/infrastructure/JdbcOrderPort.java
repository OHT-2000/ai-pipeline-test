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
                insert into marketplace_order (listing_id, buyer_id, amount_minor, currency)
                values (?, ?, ?, ?) on conflict (listing_id) do nothing
                """, listingId, buyerId, amountMinor, currency);
        List<UUID> ids = jdbc.queryForList("select id from marketplace_order where listing_id = ?",
                UUID.class, listingId);
        return ids.isEmpty() ? null : ids.get(0);
    }
}
