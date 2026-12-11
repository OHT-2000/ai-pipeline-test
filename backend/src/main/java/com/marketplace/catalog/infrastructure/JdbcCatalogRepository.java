package com.marketplace.catalog.infrastructure;

import com.marketplace.catalog.application.CatalogRepository;
import com.marketplace.catalog.application.ListingRow;
import com.marketplace.catalog.domain.CatalogSort;
import com.marketplace.catalog.domain.ListingSearchCriteria;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcCatalogRepository implements CatalogRepository {

    private static final String SELECT = """
            select l.id, l.title, l.description, l.condition, l.sale_mode, l.status,
                   l.price_amount_minor, l.price_currency, l.auction_start_minor, l.auction_reserve_minor,
                   l.auction_buy_now_minor, l.auction_increment_minor, l.auction_currency, l.auction_ends_at, l.published_at,
                   c.slug, c.name,
                   u.id as seller_id, u.display_name, u.city, u.email, u.phone_e164,
                   u.contact_sharing_enabled, u.status as seller_status,
                   (select m.object_key from listing_image li join media_upload m on m.id = li.media_id
                     where li.listing_id = l.id and li.is_primary limit 1) as primary_key,
                   coalesce(a.bid_count, 0) as bid_count,
                   (select b.amount_minor from bid b where b.id = a.current_high_bid_id) as current_high_minor
            from listing l
            join category c on c.id = l.category_id
            join app_user u on u.id = l.seller_id
            left join auction a on a.listing_id = l.id
            """;

    private final JdbcTemplate jdbc;

    public JdbcCatalogRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<ListingRow> search(ListingSearchCriteria criteria, int offset, int limit) {
        List<Object> args = new ArrayList<>();
        String sql = SELECT + where(criteria, args) + order(criteria.sort()) + " limit ? offset ?";
        args.add(limit);
        args.add(offset);
        return jdbc.query(sql, MAPPER, args.toArray());
    }

    @Override
    public long count(ListingSearchCriteria criteria) {
        List<Object> args = new ArrayList<>();
        String sql = "select count(*) from listing l join category c on c.id = l.category_id "
                + "join app_user u on u.id = l.seller_id " + where(criteria, args);
        Long total = jdbc.queryForObject(sql, Long.class, args.toArray());
        return total == null ? 0 : total;
    }

    @Override
    public Optional<ListingRow> findVisibleById(UUID id) {
        return jdbc.query(SELECT + " where l.id = ? and l.status in ('ACTIVE', 'SOLD')", MAPPER, id)
                .stream().findFirst();
    }

    @Override
    public List<String> imageKeys(UUID listingId) {
        return jdbc.queryForList("""
                select m.object_key from listing_image li join media_upload m on m.id = li.media_id
                where li.listing_id = ? order by li.position
                """, String.class, listingId);
    }

    /** RULE-601: only live listings; an auction that has ended leaves the browse results. */
    private static String where(ListingSearchCriteria criteria, List<Object> args) {
        StringBuilder sql = new StringBuilder(" where l.status = 'ACTIVE'")
                .append(" and (l.sale_mode = 'FIXED_PRICE' or l.auction_ends_at is null")
                .append(" or l.auction_ends_at > now())");
        if (criteria.query() != null) {
            String pattern = "%" + criteria.query() + "%";
            sql.append(" and (l.title ilike ? or l.description ilike ?)");
            args.add(pattern);
            args.add(pattern);
        }
        if (criteria.categorySlug() != null) {
            sql.append(" and c.slug = ?");
            args.add(criteria.categorySlug());
        }
        if (criteria.saleMode() != null) {
            sql.append(" and l.sale_mode = ?");
            args.add(criteria.saleMode());
        }
        if (criteria.minPriceMinor() != null) {
            sql.append(" and coalesce(l.price_amount_minor, l.auction_start_minor) >= ?");
            args.add(criteria.minPriceMinor());
        }
        if (criteria.maxPriceMinor() != null) {
            sql.append(" and coalesce(l.price_amount_minor, l.auction_start_minor) <= ?");
            args.add(criteria.maxPriceMinor());
        }
        return sql.toString();
    }

    /** RULE-603: every order ends with the id so pagination is stable. */
    private static String order(CatalogSort sort) {
        return switch (sort) {
            case NEWEST -> " order by l.published_at desc nulls last, l.id desc";
            case ENDING_SOON -> " order by l.auction_ends_at asc nulls last, l.id";
            case PRICE_ASC -> " order by coalesce(l.price_amount_minor, l.auction_start_minor) asc, l.id";
            case PRICE_DESC -> " order by coalesce(l.price_amount_minor, l.auction_start_minor) desc, l.id";
        };
    }

    private static final RowMapper<ListingRow> MAPPER = JdbcCatalogRepository::map;

    private static ListingRow map(ResultSet rs, int rowNum) throws SQLException {
        Timestamp ends = rs.getTimestamp("auction_ends_at");
        Timestamp published = rs.getTimestamp("published_at");
        return new ListingRow(rs.getObject("id", UUID.class), rs.getString("title"), rs.getString("description"),
                rs.getString("condition"), rs.getString("sale_mode"), rs.getString("status"),
                (Long) rs.getObject("price_amount_minor"), rs.getString("price_currency"),
                (Long) rs.getObject("auction_start_minor"), (Long) rs.getObject("auction_reserve_minor"),
                (Long) rs.getObject("auction_buy_now_minor"), (Long) rs.getObject("auction_increment_minor"),
                rs.getString("auction_currency"),
                ends == null ? null : ends.toInstant(), published == null ? null : published.toInstant(),
                rs.getString("slug"), rs.getString("name"), rs.getObject("seller_id", UUID.class),
                rs.getString("display_name"), rs.getString("city"), rs.getString("email"),
                rs.getString("phone_e164"), rs.getBoolean("contact_sharing_enabled"),
                rs.getString("seller_status"), rs.getString("primary_key"), rs.getInt("bid_count"),
                (Long) rs.getObject("current_high_minor"));
    }

    static Instant now() {
        return Instant.now();
    }
}
