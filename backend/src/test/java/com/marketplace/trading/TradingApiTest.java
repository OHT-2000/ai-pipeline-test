package com.marketplace.trading;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.marketplace.platform.AbstractIntegrationTest;
import com.marketplace.trading.application.CloseDueAuctions;
import com.marketplace.trading.application.PlaceBid;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** TEST-701…711. Auctions are seeded directly so each case controls the window and terms. */
@Tag("feature-007")
@AutoConfigureMockMvc
@TestPropertySource(properties = {"app.rate-limit.enabled=false", "app.auction.scheduler-enabled=false"})
class TradingApiTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "CorrectHorse1!";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private CloseDueAuctions closeDueAuctions;

    @Autowired
    private PlaceBid placeBid;

    private UUID categoryId;

    @BeforeEach
    void clean() {
        jdbc.execute("truncate table marketplace_order cascade");
        jdbc.update("delete from idempotency_key");
        jdbc.update("update auction set current_high_bid_id = null");
        jdbc.update("delete from bid");
        jdbc.update("delete from auction");
        jdbc.update("delete from scheduled_job_run");
        jdbc.update("delete from listing_image");
        jdbc.update("delete from media_upload");
        jdbc.update("delete from listing_revision");
        jdbc.execute("truncate table marketplace_order cascade");
        jdbc.update("delete from listing");
        jdbc.update("delete from app_user where email like 'trader-%'");
        categoryId = jdbc.queryForObject("select id from category where slug = 'cameras'", UUID.class);
    }

    private record User(UUID id, String token) {
    }

    private User register(String name) throws Exception {
        String email = "trader-" + UUID.randomUUID() + "@example.com";
        MockHttpServletResponse response = mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", PASSWORD,
                                "displayName", name, "acceptedTerms", true, "acceptedPrivacy", true,
                                "termsVersion", "2026-01", "privacyVersion", "2026-01"))))
                .andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(201);
        String token = json.readTree(response.getContentAsString()).get("accessToken").asText();
        UUID id = jdbc.queryForObject("select id from app_user where email = ?", UUID.class, email);
        return new User(id, token);
    }

    private UUID auction(UUID sellerId, long start, Long reserve, Long buyNow, long increment, Instant endsAt) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into listing (id, seller_id, category_id, title, description, condition, sale_mode, status,
                    auction_start_minor, auction_reserve_minor, auction_buy_now_minor, auction_increment_minor,
                    auction_currency, auction_ends_at, published_at)
                values (?, ?, ?, ?, ?, 'GOOD', 'AUCTION', 'ACTIVE', ?, ?, ?, ?, 'EUR', ?, now())
                """, id, sellerId, categoryId, "Auction camera " + id.toString().substring(0, 6),
                "A working rangefinder in good condition", start, reserve, buyNow, increment,
                Timestamp.from(endsAt));
        return id;
    }

    private MockHttpServletResponse bid(String token, UUID listingId, long amount, String key) throws Exception {
        var request = post("/api/v1/listings/" + listingId + "/bids")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("amount", Map.of("amountMinor", amount, "currency", "EUR"))));
        if (token != null) {
            request = request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        if (key != null) {
            request = request.header("Idempotency-Key", key);
        }
        return mvc.perform(request).andReturn().getResponse();
    }

    private MockHttpServletResponse buyNow(String token, UUID listingId, String key) throws Exception {
        var request = post("/api/v1/listings/" + listingId + "/buy-now")
                .contentType(MediaType.APPLICATION_JSON).content("{}");
        if (token != null) {
            request = request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        if (key != null) {
            request = request.header("Idempotency-Key", key);
        }
        return mvc.perform(request).andReturn().getResponse();
    }

    private String status(UUID listingId) {
        return jdbc.queryForObject("select status from listing where id = ?", String.class, listingId);
    }

    private String auctionStatus(UUID listingId) {
        return jdbc.queryForObject("select status from auction where listing_id = ?", String.class, listingId);
    }

    private long orderCount(UUID listingId) {
        Long count = jdbc.queryForObject("select count(*) from marketplace_order where listing_id = ?",
                Long.class, listingId);
        return count == null ? 0 : count;
    }

    @Test
    @DisplayName("AC-070 a first bid at the start price is accepted and reported")
    void firstBidAtStartPriceIsAccepted() throws Exception {
        User seller = register("Seller");
        User bidder = register("Bidder");
        UUID id = auction(seller.id(), 1000L, null, null, 100L, Instant.now().plusSeconds(3600));

        MockHttpServletResponse response = bid(bidder.token(), id, 1000L, "ac-070");

        assertThat(response.getStatus()).isEqualTo(201);
        JsonNode body = json.readTree(response.getContentAsString());
        assertThat(body.at("/bid/status").asText()).isEqualTo("ACTIVE");
        assertThat(body.get("bidCount").asInt()).isEqualTo(1);
        assertThat(body.at("/currentHighBid/amountMinor").asLong()).isEqualTo(1000L);
        assertThat(body.at("/minimumNextBid/amountMinor").asLong()).isEqualTo(1100L);

        MockHttpServletResponse detail = mvc.perform(
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/catalog/listings/" + id)).andReturn().getResponse();
        JsonNode card = json.readTree(detail.getContentAsString());
        assertThat(card.get("bidCount").asInt()).isEqualTo(1);
        assertThat(card.at("/currentHighBid/amountMinor").asLong()).isEqualTo(1000L);
    }

    @Test
    @DisplayName("AC-071 a bid below the increment is refused with the next acceptable amount")
    void bidBelowMinimumIsRefused() throws Exception {
        User seller = register("Seller");
        User bidder = register("Bidder");
        UUID id = auction(seller.id(), 1000L, null, null, 100L, Instant.now().plusSeconds(3600));
        assertThat(bid(bidder.token(), id, 1000L, "ac-071-a").getStatus()).isEqualTo(201);

        MockHttpServletResponse response = bid(bidder.token(), id, 1099L, "ac-071-b");

        assertThat(response.getStatus()).isEqualTo(409);
        JsonNode body = json.readTree(response.getContentAsString());
        assertThat(body.get("code").asText()).isEqualTo("MARKETPLACE_BID_TOO_LOW");
        assertThat(body.at("/meta/minimumAcceptableAmountMinor").asLong()).isEqualTo(1100L);
        assertThat(jdbc.queryForObject("select count(*) from bid where listing_id = ?", Long.class, id))
                .isEqualTo(1L);
    }

    @Test
    @DisplayName("AC-072 the seller cannot bid on their own auction")
    void sellerCannotBid() throws Exception {
        User seller = register("Seller");
        UUID id = auction(seller.id(), 1000L, null, null, 100L, Instant.now().plusSeconds(3600));

        MockHttpServletResponse response = bid(seller.token(), id, 1000L, "ac-072");

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(json.readTree(response.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_SELF_BIDDING");
    }

    @Test
    @DisplayName("AC-073 a bid at or after the end is refused even before the job runs")
    void bidAfterEndIsRefused() throws Exception {
        User seller = register("Seller");
        User bidder = register("Bidder");
        UUID id = auction(seller.id(), 1000L, null, null, 100L, Instant.now().minusSeconds(5));

        MockHttpServletResponse response = bid(bidder.token(), id, 1000L, "ac-073");

        assertThat(response.getStatus()).isEqualTo(409);
        assertThat(json.readTree(response.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_AUCTION_CLOSED");
    }

    @Test
    @DisplayName("AC-074 an anonymous bid is unauthenticated")
    void anonymousBidIsRefused() throws Exception {
        User seller = register("Seller");
        UUID id = auction(seller.id(), 1000L, null, null, 100L, Instant.now().plusSeconds(3600));

        MockHttpServletResponse response = bid(null, id, 1000L, "ac-074");

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(json.readTree(response.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_UNAUTHENTICATED");
    }

    @Test
    @DisplayName("AC-075 two concurrent equal bids accept exactly one")
    void concurrentEqualBidsAcceptOne() throws Exception {
        User seller = register("Seller");
        User first = register("First");
        User second = register("Second");
        UUID id = auction(seller.id(), 1000L, null, null, 100L, Instant.now().plusSeconds(3600));

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger accepted = new AtomicInteger();
        AtomicInteger outbid = new AtomicInteger();
        for (User bidder : List.of(first, second)) {
            pool.submit(() -> {
                start.await();
                var result = placeBid.handle(id, new com.marketplace.identity.domain.AuthenticatedUser(
                        bidder.id(), "user", java.util.Set.of()), 1000L, "EUR");
                if (result.isOk()) {
                    accepted.incrementAndGet();
                } else if ("MARKETPLACE_BID_OUTBID".equals(((com.marketplace.platform.error.Result.Err<?>) result)
                        .error().code())) {
                    outbid.incrementAndGet();
                }
                return null;
            });
        }
        start.countDown();
        pool.shutdown();
        assertThat(pool.awaitTermination(20, TimeUnit.SECONDS)).isTrue();

        assertThat(accepted.get()).isEqualTo(1);
        assertThat(outbid.get()).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from bid where listing_id = ? and status = 'ACTIVE'",
                Long.class, id)).isEqualTo(1L);
    }

    @Test
    @DisplayName("AC-076 closing above the reserve sells once and marks the winner")
    void closeAboveReserveSellsOnce() throws Exception {
        User seller = register("Seller");
        User bidder = register("Bidder");
        UUID id = auction(seller.id(), 1000L, 1500L, null, 100L, Instant.now().plusSeconds(3600));
        assertThat(bid(bidder.token(), id, 2000L, "ac-076").getStatus()).isEqualTo(201);
        jdbc.update("update auction set ends_at = now() - interval '1 minute' where listing_id = ?", id);

        closeDueAuctions.closeOne(id);
        closeDueAuctions.closeOne(id);

        assertThat(auctionStatus(id)).isEqualTo("CLOSED_SOLD");
        assertThat(status(id)).isEqualTo("SOLD");
        assertThat(orderCount(id)).isEqualTo(1L);
        assertThat(jdbc.queryForObject("select status from bid where listing_id = ?", String.class, id))
                .isEqualTo("WON");
    }

    @Test
    @DisplayName("AC-077 closing below the reserve expires the listing without an order")
    void closeBelowReserveExpires() throws Exception {
        User seller = register("Seller");
        User bidder = register("Bidder");
        UUID id = auction(seller.id(), 1000L, 5000L, null, 100L, Instant.now().plusSeconds(3600));
        assertThat(bid(bidder.token(), id, 2000L, "ac-077").getStatus()).isEqualTo(201);
        jdbc.update("update auction set ends_at = now() - interval '1 minute' where listing_id = ?", id);

        closeDueAuctions.closeOne(id);

        assertThat(auctionStatus(id)).isEqualTo("CLOSED_UNSOLD");
        assertThat(status(id)).isEqualTo("EXPIRED");
        assertThat(orderCount(id)).isZero();
        assertThat(jdbc.queryForObject("select status from bid where listing_id = ?", String.class, id))
                .isEqualTo("LOST");
    }

    @Test
    @DisplayName("AC-078 buy-now sells at the asking price and outbids every bid")
    void buyNowClosesTheAuction() throws Exception {
        User seller = register("Seller");
        User bidder = register("Bidder");
        User buyer = register("Buyer");
        UUID id = auction(seller.id(), 1000L, null, 3000L, 100L, Instant.now().plusSeconds(3600));
        assertThat(bid(bidder.token(), id, 1000L, "ac-078-bid").getStatus()).isEqualTo(201);

        MockHttpServletResponse response = buyNow(buyer.token(), id, "ac-078-buy");

        assertThat(response.getStatus()).isEqualTo(201);
        assertThat(json.readTree(response.getContentAsString()).at("/amount/amountMinor").asLong()).isEqualTo(3000L);
        assertThat(orderCount(id)).isEqualTo(1L);
        assertThat(auctionStatus(id)).isEqualTo("CLOSED_SOLD");
        assertThat(status(id)).isEqualTo("SOLD");
        assertThat(jdbc.queryForObject("select status from bid where listing_id = ?", String.class, id))
                .isEqualTo("OUTBID");
    }

    @Test
    @DisplayName("AC-079 buy-now without a price is unavailable")
    void buyNowWithoutPriceIsRefused() throws Exception {
        User seller = register("Seller");
        User buyer = register("Buyer");
        UUID id = auction(seller.id(), 1000L, null, null, 100L, Instant.now().plusSeconds(3600));

        MockHttpServletResponse response = buyNow(buyer.token(), id, "ac-079");

        assertThat(response.getStatus()).isEqualTo(409);
        assertThat(json.readTree(response.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_BUY_NOW_UNAVAILABLE");
    }

    @Test
    @DisplayName("AC-080 a missing key is refused and a replay returns the original response")
    void idempotencyKeyIsMandatory() throws Exception {
        User seller = register("Seller");
        User bidder = register("Bidder");
        UUID id = auction(seller.id(), 1000L, null, null, 100L, Instant.now().plusSeconds(3600));

        MockHttpServletResponse missing = bid(bidder.token(), id, 1000L, null);
        assertThat(missing.getStatus()).isEqualTo(400);
        assertThat(json.readTree(missing.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_IDEMPOTENCY_KEY_REQUIRED");

        MockHttpServletResponse first = bid(bidder.token(), id, 1000L, "ac-080");
        MockHttpServletResponse replay = bid(bidder.token(), id, 1000L, "ac-080");

        assertThat(first.getStatus()).isEqualTo(201);
        assertThat(replay.getStatus()).isEqualTo(201);
        assertThat(json.readTree(replay.getContentAsString())).isEqualTo(json.readTree(first.getContentAsString()));
        assertThat(jdbc.queryForObject("select count(*) from bid where listing_id = ?", Long.class, id))
                .isEqualTo(1L);
    }
}
