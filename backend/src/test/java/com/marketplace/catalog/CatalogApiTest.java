package com.marketplace.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.marketplace.platform.AbstractIntegrationTest;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** TEST-601…608: the catalog is public, so these requests carry no token unless stated. */
@Tag("feature-006")
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.rate-limit.enabled=false")
class CatalogApiTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private JdbcTemplate jdbc;

    private UUID categoryId;

    @BeforeEach
    void clean() {
        jdbc.update("delete from listing_image");
        jdbc.update("delete from media_upload");
        jdbc.update("delete from listing_revision");
        jdbc.execute("truncate table marketplace_order cascade");
        jdbc.update("delete from listing");
        jdbc.update("delete from app_user where email like 'catalog-%'");
        categoryId = jdbc.queryForObject("select id from category where slug = 'cameras'", UUID.class);
    }

    private UUID seller(String suffix, boolean sharing, String status) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into app_user (id, email, password_hash, display_name, phone_e164, city,
                    contact_sharing_enabled, status)
                values (?, ?, 'x', ?, '+4915112345678', 'Berlin', ?, ?)
                """, id, "catalog-" + suffix + "@example.com", "Seller " + suffix, sharing, status);
        return id;
    }

    private UUID listing(UUID sellerId, String title, String description, String status, String saleMode,
                         Long priceMinor, Instant endsAt) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into listing (id, seller_id, category_id, title, description, condition, sale_mode, status,
                    price_amount_minor, price_currency, auction_start_minor, auction_increment_minor,
                    auction_currency, auction_ends_at, published_at)
                values (?, ?, ?, ?, ?, 'GOOD', ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, sellerId, categoryId, title, description, saleMode, status,
                "FIXED_PRICE".equals(saleMode) ? priceMinor : null,
                "FIXED_PRICE".equals(saleMode) ? "EUR" : null,
                "AUCTION".equals(saleMode) ? priceMinor : null,
                "AUCTION".equals(saleMode) ? 100L : null,
                "AUCTION".equals(saleMode) ? "EUR" : null,
                endsAt == null ? null : Timestamp.from(endsAt),
                Timestamp.from(Instant.now().minusSeconds(60)));
        return id;
    }

    private JsonNode getJson(String path) throws Exception {
        MockHttpServletResponse response = mvc.perform(get(path)).andReturn().getResponse();
        return json.readTree(response.getContentAsString());
    }

    private int status(String path) throws Exception {
        return mvc.perform(get(path)).andReturn().getResponse().getStatus();
    }

    @Test
    @DisplayName("AC-060 only ACTIVE listings reach the catalog")
    void onlyActiveListingsAreListed() throws Exception {
        UUID sellerId = seller("one", false, "ACTIVE");
        Instant soon = Instant.now().plusSeconds(3600);
        UUID live = listing(sellerId, "Live camera", "A working rangefinder in good condition", "ACTIVE",
                "FIXED_PRICE", 5000L, null);
        listing(sellerId, "Draft camera", "A working rangefinder in good condition", "DRAFT", "FIXED_PRICE",
                5000L, null);
        listing(sellerId, "Archived camera", "A working rangefinder in good condition", "ARCHIVED",
                "FIXED_PRICE", 5000L, null);
        listing(sellerId, "Suspended camera", "A working rangefinder in good condition", "SUSPENDED",
                "FIXED_PRICE", 5000L, null);
        listing(sellerId, "Ended auction", "A working rangefinder in good condition", "ACTIVE", "AUCTION",
                1000L, Instant.now().minusSeconds(60));
        listing(sellerId, "Running auction", "A working rangefinder in good condition", "ACTIVE", "AUCTION",
                1000L, soon);

        JsonNode page = getJson("/api/v1/catalog/listings");

        assertThat(page.get("totalElements").asInt()).isEqualTo(2);
        assertThat(page.get("items")).anySatisfy(item -> assertThat(item.get("id").asText())
                .isEqualTo(live.toString()));
        assertThat(page.toString()).doesNotContain("Draft camera", "Archived camera", "Suspended camera",
                "Ended auction");
    }

    @Test
    @DisplayName("AC-061 keyword search matches title and description; one character browses")
    void keywordSearchIsCaseInsensitive() throws Exception {
        UUID sellerId = seller("two", false, "ACTIVE");
        listing(sellerId, "Vintage CAMERA body", "A working rangefinder in good condition", "ACTIVE",
                "FIXED_PRICE", 5000L, null);
        listing(sellerId, "Tripod", "Sturdy legs for any camera body", "ACTIVE", "FIXED_PRICE", 2000L, null);
        listing(sellerId, "Lens kit", "Sharp prime lens with clean glass", "ACTIVE", "FIXED_PRICE", 3000L, null);

        assertThat(getJson("/api/v1/catalog/listings?query=camera").get("totalElements").asInt()).isEqualTo(2);
        assertThat(getJson("/api/v1/catalog/listings?query=c").get("totalElements").asInt()).isEqualTo(3);
    }

    @Test
    @DisplayName("AC-062 filters combine with AND and bad values return 400")
    void filtersCombineAndValidate() throws Exception {
        UUID sellerId = seller("three", false, "ACTIVE");
        listing(sellerId, "Cheap camera", "A working rangefinder in good condition", "ACTIVE", "FIXED_PRICE",
                1000L, null);
        listing(sellerId, "Pricey camera", "A working rangefinder in good condition", "ACTIVE", "FIXED_PRICE",
                90000L, null);
        listing(sellerId, "Auction camera", "A working rangefinder in good condition", "ACTIVE", "AUCTION",
                1000L, Instant.now().plusSeconds(3600));

        JsonNode combined = getJson("/api/v1/catalog/listings?category=cameras&saleMode=FIXED_PRICE"
                + "&minPriceMinor=500&maxPriceMinor=5000");
        assertThat(combined.get("totalElements").asInt()).isEqualTo(1);
        assertThat(combined.at("/items/0/title").asText()).isEqualTo("Cheap camera");

        assertThat(status("/api/v1/catalog/listings?sort=cheapest")).isEqualTo(400);
        assertThat(status("/api/v1/catalog/listings?minPriceMinor=-5")).isEqualTo(400);
        assertThat(status("/api/v1/catalog/listings?category=nope")).isEqualTo(400);
        assertThat(getJson("/api/v1/catalog/listings?sort=cheapest").get("code").asText())
                .isEqualTo("MARKETPLACE_INVALID_FILTER");
    }

    @Test
    @DisplayName("AC-063 pagination is capped and reports totals")
    void paginationIsBounded() throws Exception {
        UUID sellerId = seller("four", false, "ACTIVE");
        for (int index = 0; index < 3; index++) {
            listing(sellerId, "Camera " + index, "A working rangefinder in good condition", "ACTIVE",
                    "FIXED_PRICE", 1000L + index, null);
        }

        JsonNode page = getJson("/api/v1/catalog/listings?page=1&size=2");

        assertThat(page.get("page").asInt()).isEqualTo(1);
        assertThat(page.get("size").asInt()).isEqualTo(2);
        assertThat(page.get("totalElements").asInt()).isEqualTo(3);
        assertThat(page.get("totalPages").asInt()).isEqualTo(2);
        assertThat(page.get("items")).hasSize(2);

        JsonNode capped = getJson("/api/v1/catalog/listings?size=500");
        assertThat(capped.get("size").asInt()).isEqualTo(100);
    }

    @Test
    @DisplayName("AC-064 anonymous detail carries no contact, no moderation data and no action flags")
    void anonymousDetailHidesPersonalData() throws Exception {
        UUID sellerId = seller("five", false, "ACTIVE");
        UUID id = listing(sellerId, "Quiet camera", "A working rangefinder in good condition", "ACTIVE",
                "FIXED_PRICE", 5000L, null);

        JsonNode detail = getJson("/api/v1/catalog/listings/" + id);

        assertThat(detail.at("/seller/displayName").asText()).isEqualTo("Seller five");
        assertThat(detail.at("/seller/city").asText()).isEqualTo("Berlin");
        assertThat(detail.at("/seller/contact").isNull()).isTrue();
        assertThat(detail.get("canBid").asBoolean()).isFalse();
        assertThat(detail.get("canBuyNow").asBoolean()).isFalse();
        assertThat(detail.toString()).doesNotContain("catalog-five@example.com", "+4915112345678",
                "suspendedReasonCode", "moderation");
    }

    @Test
    @DisplayName("AC-065 auction detail exposes reserveMet but never the reserve amount")
    void auctionDetailHidesReserve() throws Exception {
        UUID sellerId = seller("six", false, "ACTIVE");
        UUID id = listing(sellerId, "Auction camera", "A working rangefinder in good condition", "ACTIVE",
                "AUCTION", 1000L, Instant.now().minusSeconds(30));
        jdbc.update("update listing set auction_reserve_minor = 777777 where id = ?", id);

        JsonNode detail = getJson("/api/v1/catalog/listings/" + id);

        assertThat(detail.at("/auction/reserveMet").asBoolean()).isFalse();
        assertThat(detail.at("/auction/timeRemainingSeconds").asLong()).isZero();
        assertThat(detail.at("/auction/bidCount").asInt()).isZero();
        assertThat(detail.toString()).doesNotContain("777777");
    }

    @Test
    @DisplayName("AC-066 a sold listing is hidden from the list but reachable by link")
    void soldListingIsReachableById() throws Exception {
        UUID sellerId = seller("seven", false, "ACTIVE");
        UUID sold = listing(sellerId, "Sold camera", "A working rangefinder in good condition", "SOLD",
                "FIXED_PRICE", 4200L, null);

        assertThat(getJson("/api/v1/catalog/listings").get("totalElements").asInt()).isZero();
        JsonNode detail = getJson("/api/v1/catalog/listings/" + sold);
        assertThat(detail.get("status").asText()).isEqualTo("SOLD");
        assertThat(detail.at("/price/amountMinor").asLong()).isEqualTo(4200L);
    }

    @Test
    @DisplayName("AC-067 contact follows the sharing flag and never appears for a suspended seller")
    void contactFollowsSharingConsent() throws Exception {
        UUID sharing = seller("eight", true, "ACTIVE");
        UUID quiet = seller("nine", false, "ACTIVE");
        UUID suspended = seller("ten", true, "SUSPENDED");
        UUID shared = listing(sharing, "Shared camera", "A working rangefinder in good condition", "ACTIVE",
                "FIXED_PRICE", 5000L, null);
        UUID hidden = listing(quiet, "Quiet camera", "A working rangefinder in good condition", "ACTIVE",
                "FIXED_PRICE", 5000L, null);
        UUID blocked = listing(suspended, "Blocked camera", "A working rangefinder in good condition", "ACTIVE",
                "FIXED_PRICE", 5000L, null);

        assertThat(getJson("/api/v1/catalog/listings/" + shared).at("/seller/contact/email").asText())
                .isEqualTo("catalog-eight@example.com");
        assertThat(getJson("/api/v1/catalog/listings/" + hidden).at("/seller/contact").isNull()).isTrue();
        assertThat(getJson("/api/v1/catalog/listings/" + blocked).at("/seller/contact").isNull()).isTrue();

        jdbc.update("update app_user set contact_sharing_enabled = false where id = ?", sharing);
        assertThat(getJson("/api/v1/catalog/listings/" + shared).at("/seller/contact").isNull()).isTrue();
    }
}
