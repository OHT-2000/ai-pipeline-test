package com.marketplace.selling.infrastructure;

import com.marketplace.platform.money.Money;
import com.marketplace.selling.application.ListingRepository;
import com.marketplace.selling.domain.AuctionTerms;
import com.marketplace.selling.domain.Condition;
import com.marketplace.selling.domain.Listing;
import com.marketplace.selling.domain.ListingImage;
import com.marketplace.selling.domain.ListingStatus;
import com.marketplace.selling.domain.SaleMode;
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
public class JdbcListingRepository implements ListingRepository {

    private static final String COLUMNS = """
            id, seller_id, category_id, title, description, condition, sale_mode, status, version,
            price_amount_minor, price_currency, auction_start_minor, auction_reserve_minor,
            auction_buy_now_minor, auction_increment_minor, auction_currency, auction_ends_at,
            published_at, archived_at, suspended_reason_code, created_at, updated_at
            """;

    private final JdbcTemplate jdbc;

    public JdbcListingRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Listing insert(Listing listing) {
        jdbc.update("""
                insert into listing (id, seller_id, category_id, title, description, condition, sale_mode, status,
                    version, price_amount_minor, price_currency, auction_start_minor, auction_reserve_minor,
                    auction_buy_now_minor, auction_increment_minor, auction_currency, auction_ends_at,
                    published_at, archived_at, created_at, updated_at)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, listing.id(), listing.sellerId(), listing.categoryId(), listing.title(), listing.description(),
                listing.condition().name(), listing.saleMode().name(), listing.status().name(), listing.version(),
                amount(listing.price()), currency(listing.price()),
                listing.auction() == null ? null : listing.auction().startPrice().amountMinor(),
                listing.auction() == null || listing.auction().reservePrice() == null ? null
                        : listing.auction().reservePrice().amountMinor(),
                listing.auction() == null || listing.auction().buyNowPrice() == null ? null
                        : listing.auction().buyNowPrice().amountMinor(),
                listing.auction() == null ? null : listing.auction().minimumIncrement().amountMinor(),
                listing.auction() == null ? null : listing.auction().startPrice().currency(),
                listing.auction() == null ? null : Timestamp.from(listing.auction().endsAt()),
                timestamp(listing.publishedAt()), timestamp(listing.archivedAt()),
                Timestamp.from(listing.createdAt()), Timestamp.from(listing.updatedAt()));
        return listing;
    }

    @Override
    public Optional<Listing> findById(UUID id) {
        return jdbc.query("select " + COLUMNS + " from listing where id = ?", MAPPER, id).stream().findFirst();
    }

    @Override
    public boolean update(Listing listing, int expectedVersion) {
        int rows = jdbc.update("""
                update listing set title = ?, description = ?, category_id = ?, condition = ?, sale_mode = ?,
                    status = ?, version = ?, price_amount_minor = ?, price_currency = ?,
                    auction_start_minor = ?, auction_reserve_minor = ?, auction_buy_now_minor = ?,
                    auction_increment_minor = ?, auction_currency = ?, auction_ends_at = ?,
                    published_at = ?, archived_at = ?, updated_at = ?
                where id = ? and version = ?
                """, listing.title(), listing.description(), listing.categoryId(), listing.condition().name(),
                listing.saleMode().name(), listing.status().name(), listing.version(), amount(listing.price()),
                currency(listing.price()),
                listing.auction() == null ? null : listing.auction().startPrice().amountMinor(),
                listing.auction() == null || listing.auction().reservePrice() == null ? null
                        : listing.auction().reservePrice().amountMinor(),
                listing.auction() == null || listing.auction().buyNowPrice() == null ? null
                        : listing.auction().buyNowPrice().amountMinor(),
                listing.auction() == null ? null : listing.auction().minimumIncrement().amountMinor(),
                listing.auction() == null ? null : listing.auction().startPrice().currency(),
                listing.auction() == null ? null : Timestamp.from(listing.auction().endsAt()),
                timestamp(listing.publishedAt()), timestamp(listing.archivedAt()),
                Timestamp.from(listing.updatedAt()), listing.id(), expectedVersion);
        return rows == 1;
    }

    @Override
    public void delete(UUID id) {
        jdbc.update("delete from listing where id = ?", id);
    }

    @Override
    public List<Listing> findBySeller(UUID sellerId, ListingStatus status, int offset, int limit) {
        if (status == null) {
            return jdbc.query("select " + COLUMNS
                    + " from listing where seller_id = ? order by updated_at desc limit ? offset ?",
                    MAPPER, sellerId, limit, offset);
        }
        return jdbc.query("select " + COLUMNS
                + " from listing where seller_id = ? and status = ? order by updated_at desc limit ? offset ?",
                MAPPER, sellerId, status.name(), limit, offset);
    }

    @Override
    public long countBySeller(UUID sellerId, ListingStatus status) {
        Long total = status == null
                ? jdbc.queryForObject("select count(*) from listing where seller_id = ?", Long.class, sellerId)
                : jdbc.queryForObject("select count(*) from listing where seller_id = ? and status = ?",
                        Long.class, sellerId, status.name());
        return total == null ? 0 : total;
    }

    @Override
    public List<ListingImage> imagesOf(UUID listingId) {
        return jdbc.query("""
                select id, media_id, position, is_primary from listing_image
                where listing_id = ? order by position
                """, (rs, rowNum) -> new ListingImage(rs.getObject("id", UUID.class),
                rs.getObject("media_id", UUID.class), rs.getInt("position"), rs.getBoolean("is_primary")), listingId);
    }

    @Override
    public int imageCount(UUID listingId) {
        Integer count = jdbc.queryForObject("select count(*) from listing_image where listing_id = ?",
                Integer.class, listingId);
        return count == null ? 0 : count;
    }

    @Override
    public ListingImage addImage(UUID listingId, UUID mediaId, boolean primary) {
        Integer position = jdbc.queryForObject(
                "select coalesce(max(position), 0) + 1 from listing_image where listing_id = ?",
                Integer.class, listingId);
        int next = position == null ? 1 : position;
        if (primary) {
            jdbc.update("update listing_image set is_primary = false where listing_id = ?", listingId);
        }
        UUID id = UUID.randomUUID();
        jdbc.update("insert into listing_image (id, listing_id, media_id, position, is_primary) values (?, ?, ?, ?, ?)",
                id, listingId, mediaId, next, primary);
        return new ListingImage(id, mediaId, next, primary);
    }

    @Override
    public void removeImage(UUID listingId, UUID imageId) {
        List<ListingImage> images = imagesOf(listingId);
        images.stream().filter(image -> image.id().equals(imageId)).findFirst().ifPresent(removed -> {
            jdbc.update("delete from listing_image where id = ?", imageId);
            if (removed.primary()) {
                images.stream().filter(image -> !image.id().equals(imageId)).findFirst()
                        .ifPresent(next -> jdbc.update("update listing_image set is_primary = true where id = ?",
                                next.id()));
            }
        });
    }

    @Override
    public void writeRevision(UUID listingId, UUID actorId, String changeSummary, String snapshotJson) {
        jdbc.update("""
                insert into listing_revision (listing_id, actor_id, change_summary, snapshot)
                values (?, ?, ?, ?::jsonb)
                """, listingId, actorId, changeSummary, snapshotJson);
    }

    private static Long amount(Money money) {
        return money == null ? null : money.amountMinor();
    }

    private static String currency(Money money) {
        return money == null ? null : money.currency();
    }

    private static Timestamp timestamp(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private static final RowMapper<Listing> MAPPER = JdbcListingRepository::map;

    private static Listing map(ResultSet rs, int rowNum) throws SQLException {
        Long priceAmount = (Long) rs.getObject("price_amount_minor");
        Money price = priceAmount == null ? null : new Money(priceAmount, rs.getString("price_currency"));
        AuctionTerms auction = null;
        Long startAmount = (Long) rs.getObject("auction_start_minor");
        if (startAmount != null) {
            String currency = rs.getString("auction_currency");
            Long reserve = (Long) rs.getObject("auction_reserve_minor");
            Long buyNow = (Long) rs.getObject("auction_buy_now_minor");
            Long increment = (Long) rs.getObject("auction_increment_minor");
            auction = new AuctionTerms(new Money(startAmount, currency),
                    reserve == null ? null : new Money(reserve, currency),
                    buyNow == null ? null : new Money(buyNow, currency),
                    increment == null ? null : new Money(increment, currency),
                    rs.getTimestamp("auction_ends_at").toInstant());
        }
        Timestamp published = rs.getTimestamp("published_at");
        Timestamp archived = rs.getTimestamp("archived_at");
        return new Listing(rs.getObject("id", UUID.class), rs.getObject("seller_id", UUID.class),
                rs.getObject("category_id", UUID.class), rs.getString("title"), rs.getString("description"),
                Condition.valueOf(rs.getString("condition")), SaleMode.valueOf(rs.getString("sale_mode")),
                ListingStatus.valueOf(rs.getString("status")), rs.getInt("version"), price, auction,
                published == null ? null : published.toInstant(), archived == null ? null : archived.toInstant(),
                rs.getString("suspended_reason_code"), rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant());
    }
}
