package com.marketplace.trading.infrastructure;

import com.marketplace.catalog.domain.BidView;
import com.marketplace.platform.money.Money;
import com.marketplace.catalog.application.BidHistoryPort;
import com.marketplace.trading.application.AuctionRepository;
import com.marketplace.trading.domain.AuctionState;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcAuctionRepository implements AuctionRepository, BidHistoryPort {

    private static final String LOCK = """
            select a.listing_id, l.seller_id, l.status as listing_status, a.status as auction_status,
                   a.start_price_minor, a.reserve_minor, a.buy_now_minor, a.increment_minor, a.currency,
                   a.ends_at, a.current_high_bid_id, a.bid_count,
                   (select b.amount_minor from bid b where b.id = a.current_high_bid_id) as current_high_minor
            from auction a join listing l on l.id = a.listing_id
            where a.listing_id = ? for update of a
            """;

    private final JdbcTemplate jdbc;

    public JdbcAuctionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void ensureAuction(UUID listingId) {
        jdbc.update("""
                insert into auction (listing_id, start_price_minor, reserve_minor, buy_now_minor,
                    increment_minor, currency, ends_at)
                select l.id, l.auction_start_minor, l.auction_reserve_minor, l.auction_buy_now_minor,
                       coalesce(l.auction_increment_minor, 100), coalesce(l.auction_currency, 'EUR'),
                       l.auction_ends_at
                from listing l
                where l.id = ? and l.sale_mode = 'AUCTION'
                  and l.auction_start_minor is not null and l.auction_ends_at is not null
                on conflict (listing_id) do nothing
                """, listingId);
    }

    @Override
    public Optional<AuctionState> lockByListingId(UUID listingId) {
        return jdbc.query(LOCK, MAPPER, listingId).stream().findFirst();
    }

    @Override
    public Optional<AuctionState> lockDue(UUID listingId) {
        return lockByListingId(listingId);
    }

    @Override
    public UUID insertActiveBid(UUID listingId, UUID bidderId, long amountMinor, String currency) {
        return jdbc.queryForObject("""
                insert into bid (listing_id, bidder_id, amount_minor, currency, status)
                values (?, ?, ?, ?, 'ACTIVE') returning id
                """, UUID.class, listingId, bidderId, amountMinor, currency);
    }

    @Override
    public void outbidActiveBids(UUID listingId, UUID exceptBidId) {
        jdbc.update("update bid set status = 'OUTBID' where listing_id = ? and status = 'ACTIVE' "
                + "and id is distinct from ?", listingId, exceptBidId);
    }

    @Override
    public void recordHighBid(UUID listingId, UUID bidId) {
        jdbc.update("update auction set current_high_bid_id = ?, bid_count = bid_count + 1 where listing_id = ?",
                bidId, listingId);
    }

    @Override
    public List<UUID> dueListingIds(int limit) {
        return jdbc.queryForList("""
                select listing_id from auction where status = 'OPEN' and ends_at <= now()
                order by ends_at limit ?
                """, UUID.class, limit);
    }

    @Override
    public void closeSold(UUID listingId, UUID winningBidId) {
        jdbc.update("""
                update auction set status = 'CLOSED_SOLD', closed_at = now(),
                    current_high_bid_id = coalesce(?, current_high_bid_id)
                where listing_id = ? and status = 'OPEN'
                """, winningBidId, listingId);
        jdbc.update("update listing set status = 'SOLD', updated_at = now() where id = ?", listingId);
    }

    @Override
    public void closeUnsold(UUID listingId) {
        jdbc.update("update auction set status = 'CLOSED_UNSOLD', closed_at = now() "
                + "where listing_id = ? and status = 'OPEN'", listingId);
        jdbc.update("update listing set status = 'EXPIRED', updated_at = now() where id = ?", listingId);
    }

    @Override
    public void markAllBids(UUID listingId, String fromStatus, String toStatus) {
        jdbc.update("update bid set status = ? where listing_id = ? and status = ?", toStatus, listingId, fromStatus);
    }

    @Override
    public void markBid(UUID listingId, UUID bidId, String status) {
        jdbc.update("update bid set status = ? where listing_id = ? and id = ?", status, listingId, bidId);
    }

    @Override
    public long count(UUID listingId) {
        return countBids(listingId);
    }

    @Override
    public long countBids(UUID listingId) {
        Long count = jdbc.queryForObject("select count(*) from bid where listing_id = ?", Long.class, listingId);
        return count == null ? 0 : count;
    }

    @Override
    public boolean listingExists(UUID listingId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("select exists(select 1 from listing where id = ?)",
                Boolean.class, listingId));
    }

    @Override
    public boolean orderExists(UUID listingId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "select exists(select 1 from marketplace_order where listing_id = ?)", Boolean.class, listingId));
    }

    @Override
    public UUID winnerOf(UUID listingId) {
        List<UUID> ids = jdbc.queryForList(
                "select bidder_id from bid where listing_id = ? and status = 'WON'", UUID.class, listingId);
        return ids.isEmpty() ? null : ids.get(0);
    }

    @Override
    public List<BidView> history(UUID listingId, int offset, int limit) {
        return jdbc.query("""
                select b.amount_minor, b.currency, b.placed_at, u.display_name
                from bid b join app_user u on u.id = b.bidder_id
                where b.listing_id = ?
                order by b.placed_at desc, b.amount_minor desc
                limit ? offset ?
                """, HISTORY, listingId, limit, offset);
    }

    private static final RowMapper<AuctionState> MAPPER = JdbcAuctionRepository::mapState;

    private static AuctionState mapState(ResultSet rs, int rowNum) throws SQLException {
        Timestamp ends = rs.getTimestamp("ends_at");
        return new AuctionState(rs.getObject("listing_id", UUID.class), rs.getObject("seller_id", UUID.class),
                rs.getString("listing_status"), rs.getString("auction_status"),
                rs.getLong("start_price_minor"), (Long) rs.getObject("reserve_minor"),
                (Long) rs.getObject("buy_now_minor"), rs.getLong("increment_minor"), rs.getString("currency"),
                ends.toInstant(), rs.getObject("current_high_bid_id", UUID.class),
                (Long) rs.getObject("current_high_minor"), rs.getInt("bid_count"));
    }

    private static final RowMapper<BidView> HISTORY = (rs, rowNum) -> new BidView(
            new Money(rs.getLong("amount_minor"), rs.getString("currency")),
            rs.getTimestamp("placed_at").toInstant(), mask(rs.getString("display_name")));

    /** RULE-602: the public history never reveals a full bidder name. */
    static String mask(String displayName) {
        if (displayName == null || displayName.isBlank()) {
            return "***";
        }
        String trimmed = displayName.trim();
        return trimmed.length() <= 2 ? trimmed.charAt(0) + "***" : trimmed.charAt(0) + "***" + trimmed.charAt(trimmed.length() - 1);
    }
}
