package com.marketplace.trading.infrastructure;

import com.marketplace.trading.application.ContactDetails;
import com.marketplace.trading.application.OrderRepository;
import com.marketplace.trading.domain.ListingTerms;
import com.marketplace.trading.domain.Order;
import com.marketplace.trading.domain.OrderStatus;
import com.marketplace.trading.domain.Payment;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcOrderRepository implements OrderRepository {

    private static final String SELECT = """
            select o.id, o.listing_id, l.title, l.sale_mode, o.buyer_id, bu.display_name as buyer_name,
                   o.seller_id, su.display_name as seller_name, o.origin, o.item_price_minor, o.fee_minor,
                   o.total_minor, o.currency, o.status, o.payment_due_at, o.created_at, o.paid_at,
                   o.completed_at, o.cancelled_at,
                   p.provider, p.status as payment_status, p.reference, p.captured_at
            from marketplace_order o
            join listing l on l.id = o.listing_id
            join app_user bu on bu.id = o.buyer_id
            join app_user su on su.id = o.seller_id
            left join payment p on p.order_id = o.id and p.status = 'CAPTURED'
            """;

    private final JdbcTemplate jdbc;

    public JdbcOrderRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<ListingTerms> lockListing(UUID listingId) {
        return jdbc.query("""
                select id, seller_id, title, sale_mode, status, price_amount_minor, price_currency
                from listing where id = ? for update
                """, (rs, rowNum) -> new ListingTerms(rs.getObject("id", UUID.class),
                rs.getObject("seller_id", UUID.class), rs.getString("title"), rs.getString("sale_mode"),
                rs.getString("status"), (Long) rs.getObject("price_amount_minor"),
                rs.getString("price_currency")), listingId).stream().findFirst();
    }

    @Override
    public boolean orderExistsForListing(UUID listingId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "select exists(select 1 from marketplace_order where listing_id = ?)", Boolean.class, listingId));
    }

    @Override
    public UUID insert(UUID listingId, UUID buyerId, UUID sellerId, String origin, long itemPriceMinor,
                       long feeMinor, String currency, Instant paymentDueAt) {
        return jdbc.queryForObject("""
                insert into marketplace_order (listing_id, buyer_id, seller_id, origin, item_price_minor,
                    fee_minor, total_minor, currency, status, payment_due_at)
                values (?, ?, ?, ?, ?, ?, ?, ?, 'AWAITING_PAYMENT', ?) returning id
                """, UUID.class, listingId, buyerId, sellerId, origin, itemPriceMinor, feeMinor,
                itemPriceMinor + feeMinor, currency, Timestamp.from(paymentDueAt));
    }

    @Override
    public Optional<Order> lockById(UUID orderId) {
        return jdbc.query(SELECT + " where o.id = ? for update of o", MAPPER, orderId).stream().findFirst();
    }

    @Override
    public Optional<Order> findById(UUID orderId) {
        return jdbc.query(SELECT + " where o.id = ?", MAPPER, orderId).stream().findFirst();
    }

    @Override
    public void markPaid(UUID orderId, Instant paidAt) {
        jdbc.update("update marketplace_order set status = 'PAID', paid_at = ? where id = ? "
                + "and status = 'AWAITING_PAYMENT'", Timestamp.from(paidAt), orderId);
    }

    @Override
    public void markCompleted(UUID orderId, Instant completedAt) {
        jdbc.update("update marketplace_order set status = 'COMPLETED', completed_at = ? where id = ? "
                + "and status = 'PAID'", Timestamp.from(completedAt), orderId);
    }

    @Override
    public void markCancelled(UUID orderId, Instant cancelledAt) {
        jdbc.update("update marketplace_order set status = 'CANCELLED', cancelled_at = ? where id = ? "
                + "and status = 'AWAITING_PAYMENT'", Timestamp.from(cancelledAt), orderId);
    }

    @Override
    public void markExpired(UUID orderId) {
        jdbc.update("update marketplace_order set status = 'EXPIRED' where id = ? "
                + "and status = 'AWAITING_PAYMENT'", orderId);
    }

    @Override
    public void recordPayment(UUID orderId, String reference, long amountMinor, String currency) {
        jdbc.update("""
                insert into payment (order_id, provider, status, reference, amount_minor, currency)
                values (?, 'SIMULATED', 'CAPTURED', ?, ?, ?) on conflict (order_id) where status = 'CAPTURED'
                do nothing
                """, orderId, reference, amountMinor, currency);
    }

    @Override
    public void writeLedger(UUID orderId, String account, String direction, long amountMinor, String currency,
                            String description) {
        jdbc.update("""
                insert into ledger_entry (order_id, account, direction, amount_minor, currency, description)
                values (?, ?, ?, ?, ?, ?) on conflict (order_id, account, direction) do nothing
                """, orderId, account, direction, amountMinor, currency, description);
    }

    @Override
    public long ledgerBalance(UUID orderId) {
        Long sum = jdbc.queryForObject("""
                select coalesce(sum(case when direction = 'CREDIT' then amount_minor else -amount_minor end), 0)
                from ledger_entry where order_id = ?
                """, Long.class, orderId);
        return sum == null ? 0 : sum;
    }

    @Override
    public void setListingStatus(UUID listingId, String status) {
        jdbc.update("update listing set status = ?, updated_at = now() where id = ?", status, listingId);
    }

    @Override
    public List<Order> listFor(UUID userId, boolean asSeller, String status, int offset, int limit) {
        String column = asSeller ? "o.seller_id" : "o.buyer_id";
        String filter = status == null || status.isBlank() ? "" : " and o.status = ?";
        Object[] args = status == null || status.isBlank()
                ? new Object[] {userId, limit, offset}
                : new Object[] {userId, status, limit, offset};
        return jdbc.query(SELECT + " where " + column + " = ?" + filter
                + " order by o.created_at desc limit ? offset ?", MAPPER, args);
    }

    @Override
    public long countFor(UUID userId, boolean asSeller, String status) {
        String column = asSeller ? "seller_id" : "buyer_id";
        String filter = status == null || status.isBlank() ? "" : " and status = ?";
        Object[] args = status == null || status.isBlank()
                ? new Object[] {userId}
                : new Object[] {userId, status};
        Long count = jdbc.queryForObject("select count(*) from marketplace_order where " + column + " = ?"
                + filter, Long.class, args);
        return count == null ? 0 : count;
    }

    @Override
    public Optional<ContactDetails> contactOf(UUID userId) {
        return jdbc.query("select email, phone_e164 from app_user where id = ?",
                (rs, rowNum) -> new ContactDetails(rs.getString("email"), rs.getString("phone_e164")),
                userId).stream().findFirst();
    }

    @Override
    public List<UUID> dueForExpiry(Instant now, int limit) {
        return jdbc.queryForList("select id from marketplace_order where status = 'AWAITING_PAYMENT' "
                + "and payment_due_at <= ? order by payment_due_at limit ?", UUID.class,
                Timestamp.from(now), limit);
    }

    @Override
    public List<UUID> dueForCompletion(Instant threshold, int limit) {
        return jdbc.queryForList("select id from marketplace_order where status = 'PAID' and paid_at <= ? "
                + "order by paid_at limit ?", UUID.class, Timestamp.from(threshold), limit);
    }

    private static final RowMapper<Order> MAPPER = JdbcOrderRepository::map;

    private static Order map(ResultSet rs, int rowNum) throws SQLException {
        Payment payment = rs.getString("provider") == null ? null
                : new Payment(rs.getString("provider"), rs.getString("payment_status"),
                        rs.getString("reference"), rs.getTimestamp("captured_at").toInstant());
        return new Order(rs.getObject("id", UUID.class), rs.getObject("listing_id", UUID.class),
                rs.getString("title"), rs.getString("sale_mode"), rs.getObject("buyer_id", UUID.class),
                rs.getString("buyer_name"), rs.getObject("seller_id", UUID.class), rs.getString("seller_name"),
                rs.getString("origin"), rs.getLong("item_price_minor"), rs.getLong("fee_minor"),
                rs.getLong("total_minor"), rs.getString("currency"), OrderStatus.valueOf(rs.getString("status")),
                rs.getTimestamp("payment_due_at").toInstant(), rs.getTimestamp("created_at").toInstant(),
                instant(rs.getTimestamp("paid_at")), instant(rs.getTimestamp("completed_at")),
                instant(rs.getTimestamp("cancelled_at")), payment);
    }

    private static Instant instant(Timestamp value) {
        return value == null ? null : value.toInstant();
    }
}
