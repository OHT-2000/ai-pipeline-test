package com.marketplace.inquiry.infrastructure;

import com.marketplace.inquiry.application.InquiryRepository;
import com.marketplace.inquiry.domain.InquiryMessage;
import com.marketplace.inquiry.domain.InquiryThread;
import com.marketplace.inquiry.domain.ThreadStatus;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcInquiryRepository implements InquiryRepository {

    private static final String THREAD = """
            select t.id, t.listing_id, l.title, t.buyer_id, bu.display_name as buyer_name, bu.city as buyer_city,
                   t.seller_id, su.display_name as seller_name, su.city as seller_city, t.status,
                   t.created_at, t.updated_at, t.closed_at
            from inquiry_thread t
            join listing l on l.id = t.listing_id
            join app_user bu on bu.id = t.buyer_id
            join app_user su on su.id = t.seller_id
            """;

    private final JdbcTemplate jdbc;

    public JdbcInquiryRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<ThreadTarget> lockListing(UUID listingId) {
        return jdbc.query("select id, seller_id, title, status from listing where id = ? for update",
                (rs, rowNum) -> new ThreadTarget(rs.getObject("id", UUID.class),
                        rs.getObject("seller_id", UUID.class), rs.getString("title"), rs.getString("status")),
                listingId).stream().findFirst();
    }

    @Override
    public Optional<UUID> findThreadId(UUID listingId, UUID buyerId) {
        return jdbc.queryForList("select id from inquiry_thread where listing_id = ? and buyer_id = ?",
                UUID.class, listingId, buyerId).stream().findFirst();
    }

    @Override
    public UUID insertThread(UUID listingId, UUID buyerId, UUID sellerId) {
        return jdbc.queryForObject("""
                insert into inquiry_thread (listing_id, buyer_id, seller_id) values (?, ?, ?) returning id
                """, UUID.class, listingId, buyerId, sellerId);
    }

    @Override
    public Optional<InquiryThread> findById(UUID threadId) {
        return jdbc.query(THREAD + " where t.id = ?", (rs, rowNum) -> new InquiryThread(
                rs.getObject("id", UUID.class), rs.getObject("listing_id", UUID.class), rs.getString("title"),
                rs.getObject("buyer_id", UUID.class), rs.getString("buyer_name"), rs.getString("buyer_city"),
                rs.getObject("seller_id", UUID.class), rs.getString("seller_name"), rs.getString("seller_city"),
                ThreadStatus.valueOf(rs.getString("status")), rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant(), instant(rs.getTimestamp("closed_at")),
                messages(threadId)), threadId).stream().findFirst();
    }

    private List<InquiryMessage> messages(UUID threadId) {
        return jdbc.query("""
                select m.id, m.sender_id, u.display_name, m.body, m.created_at
                from inquiry_message m join app_user u on u.id = m.sender_id
                where m.thread_id = ? order by m.created_at, m.id
                """, (rs, rowNum) -> new InquiryMessage(rs.getObject("id", UUID.class),
                rs.getObject("sender_id", UUID.class), rs.getString("display_name"), rs.getString("body"),
                rs.getTimestamp("created_at").toInstant()), threadId);
    }

    @Override
    public UUID insertMessage(UUID threadId, UUID senderId, String body) {
        UUID id = jdbc.queryForObject("""
                insert into inquiry_message (thread_id, sender_id, body) values (?, ?, ?) returning id
                """, UUID.class, threadId, senderId, body);
        jdbc.update("update inquiry_thread set updated_at = now() where id = ?", threadId);
        return id;
    }

    @Override
    public void closeThread(UUID threadId, Instant closedAt) {
        jdbc.update("update inquiry_thread set status = 'CLOSED', closed_at = ?, updated_at = now() "
                + "where id = ? and status = 'OPEN'", Timestamp.from(closedAt), threadId);
    }

    @Override
    public List<InquiryThread> listFor(UUID userId, boolean asSeller, int offset, int limit) {
        String column = asSeller ? "t.seller_id" : "t.buyer_id";
        return jdbc.query(THREAD + " where " + column + " = ? order by t.updated_at desc limit ? offset ?",
                (rs, rowNum) -> new InquiryThread(rs.getObject("id", UUID.class),
                        rs.getObject("listing_id", UUID.class), rs.getString("title"),
                        rs.getObject("buyer_id", UUID.class), rs.getString("buyer_name"),
                        rs.getString("buyer_city"), rs.getObject("seller_id", UUID.class),
                        rs.getString("seller_name"), rs.getString("seller_city"),
                        ThreadStatus.valueOf(rs.getString("status")),
                        rs.getTimestamp("created_at").toInstant(), rs.getTimestamp("updated_at").toInstant(),
                        instant(rs.getTimestamp("closed_at")),
                        messages(rs.getObject("id", UUID.class))),
                userId, limit, offset);
    }

    @Override
    public long countFor(UUID userId, boolean asSeller) {
        String column = asSeller ? "seller_id" : "buyer_id";
        Long count = jdbc.queryForObject("select count(*) from inquiry_thread where " + column + " = ?",
                Long.class, userId);
        return count == null ? 0 : count;
    }

    private static Instant instant(Timestamp value) {
        return value == null ? null : value.toInstant();
    }
}
