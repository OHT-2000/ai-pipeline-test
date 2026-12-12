package com.marketplace.moderation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.marketplace.platform.AbstractIntegrationTest;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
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

@Tag("feature-010")
@AutoConfigureMockMvc
@TestPropertySource(properties = {"app.rate-limit.enabled=false", "app.auction.scheduler-enabled=false",
        "app.orders.scheduler-enabled=false"})
class ModerationApiTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private JdbcTemplate jdbc;

    private UUID categoryId;

    @BeforeEach
    void clean() {
        jdbc.execute("truncate table moderation_action, report cascade");
        jdbc.execute("truncate table inquiry_message, inquiry_thread cascade");
        jdbc.execute("truncate table marketplace_order cascade");
        jdbc.update("update auction set current_high_bid_id = null");
        jdbc.update("delete from bid");
        jdbc.update("delete from auction");
        jdbc.update("delete from listing_image");
        jdbc.update("delete from media_upload");
        jdbc.update("delete from listing_revision");
        jdbc.update("delete from listing");
        jdbc.update("delete from idempotency_key");
        jdbc.update("delete from app_user where email like 'mod-%'");
        categoryId = jdbc.queryForObject("select id from category where slug = 'cameras'", UUID.class);
    }

    private record User(UUID id, String token) {
    }

    private User register(String prefix, boolean moderator) throws Exception {
        String email = "mod-" + prefix + "-" + UUID.randomUUID() + "@example.com";
        MockHttpServletResponse created = mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", "CorrectHorse1!",
                                "displayName", "User " + prefix, "acceptedTerms", true, "acceptedPrivacy", true,
                                "termsVersion", "2026-01", "privacyVersion", "2026-01"))))
                .andReturn().getResponse();
        assertThat(created.getStatus()).isEqualTo(201);
        UUID id = jdbc.queryForObject("select id from app_user where email = ?", UUID.class, email);
        String token = json.readTree(created.getContentAsString()).get("accessToken").asText();
        if (moderator) {
            jdbc.update("insert into user_role (user_id, role) values (?, 'MODERATOR')", id);
            MockHttpServletResponse login = mvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of("email", email, "password", "CorrectHorse1!"))))
                    .andReturn().getResponse();
            assertThat(login.getStatus()).isEqualTo(200);
            token = json.readTree(login.getContentAsString()).get("accessToken").asText();
        }
        return new User(id, token);
    }

    private UUID listing(UUID sellerId, String saleMode, Instant endsAt) {
        UUID id = UUID.randomUUID();
        Map<String, Object> args = new HashMap<>();
        args.put("id", id);
        args.put("seller", sellerId);
        args.put("category", categoryId);
        args.put("title", "Moderation camera " + id.toString().substring(0, 6));
        if ("AUCTION".equals(saleMode)) {
            jdbc.update("""
                    insert into listing (id, seller_id, category_id, title, description, condition, sale_mode,
                        status, auction_start_minor, auction_increment_minor, auction_currency, auction_ends_at,
                        published_at)
                    values (?, ?, ?, ?, 'A working rangefinder in good condition', 'GOOD', 'AUCTION', 'ACTIVE',
                            1000, 100, 'EUR', ?, now())
                    """, id, sellerId, categoryId, args.get("title"), Timestamp.from(endsAt));
        } else {
            jdbc.update("""
                    insert into listing (id, seller_id, category_id, title, description, condition, sale_mode,
                        status, price_amount_minor, price_currency, published_at)
                    values (?, ?, ?, ?, 'A working rangefinder in good condition', 'GOOD', 'FIXED_PRICE',
                            'ACTIVE', 1500, 'EUR', now())
                    """, id, sellerId, categoryId, args.get("title"));
        }
        return id;
    }

    private MockHttpServletResponse report(String token, UUID listingId, String reason) throws Exception {
        return mvc.perform(post("/api/v1/reports")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("listingId", listingId.toString(),
                        "reasonCode", reason)))).andReturn().getResponse();
    }

    private MockHttpServletResponse moderation(String token, String path, Map<String, Object> body)
            throws Exception {
        return mvc.perform(post("/api/v1/moderation/" + path)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body))).andReturn().getResponse();
    }

    private String listingStatus(UUID id) {
        return jdbc.queryForObject("select status from listing where id = ?", String.class, id);
    }

    @Test
    @DisplayName("AC-110 a report opens once and a duplicate is refused")
    void reportOpensOnce() throws Exception {
        User seller = register("seller", false);
        User reporter = register("reporter", false);
        UUID listing = listing(seller.id(), "FIXED_PRICE", null);

        MockHttpServletResponse first = report(reporter.token(), listing, "FRAUD");
        MockHttpServletResponse second = report(reporter.token(), listing, "SPAM");

        assertThat(first.getStatus()).isEqualTo(201);
        assertThat(json.readTree(first.getContentAsString()).get("status").asText()).isEqualTo("OPEN");
        assertThat(second.getStatus()).isEqualTo(409);
        assertThat(json.readTree(second.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_DUPLICATE_REPORT");
        assertThat(jdbc.queryForObject("select count(*) from report", Long.class)).isEqualTo(1L);
    }

    @Test
    @DisplayName("AC-111 the seller cannot report their own listing")
    void sellerCannotReportOwnListing() throws Exception {
        User seller = register("seller", false);
        UUID listing = listing(seller.id(), "FIXED_PRICE", null);

        MockHttpServletResponse response = report(seller.token(), listing, "FRAUD");

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(json.readTree(response.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_SELF_MODERATION");
        assertThat(jdbc.queryForObject("select count(*) from report", Long.class)).isZero();
    }

    @Test
    @DisplayName("AC-112 hiding a listing suspends it and blocks a purchase")
    void hideSuspendsListing() throws Exception {
        User seller = register("seller", false);
        User moderator = register("moderator", true);
        User buyer = register("buyer", false);
        UUID listing = listing(seller.id(), "FIXED_PRICE", null);

        MockHttpServletResponse hidden = moderation(moderator.token(), "listings/" + listing + "/hide",
                Map.of("reasonCode", "PROHIBITED_ITEM", "notes", "Banned item"));
        MockHttpServletResponse purchase = mvc.perform(post("/api/v1/orders")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + buyer.token())
                        .header("Idempotency-Key", "mod-hide")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("listingId", listing.toString()))))
                .andReturn().getResponse();

        assertThat(hidden.getStatus()).isEqualTo(200);
        assertThat(json.readTree(hidden.getContentAsString()).get("status").asText()).isEqualTo("SUSPENDED");
        assertThat(listingStatus(listing)).isEqualTo("SUSPENDED");
        assertThat(purchase.getStatus()).isEqualTo(404);
    }

    @Test
    @DisplayName("AC-113 a non-moderator cannot use the moderation endpoints")
    void nonModeratorIsForbidden() throws Exception {
        User seller = register("seller", false);
        User plain = register("plain", false);
        UUID listing = listing(seller.id(), "FIXED_PRICE", null);

        MockHttpServletResponse hidden = moderation(plain.token(), "listings/" + listing + "/hide",
                Map.of("reasonCode", "SPAM", "notes", "nope"));
        MockHttpServletResponse queue = mvc.perform(get("/api/v1/moderation/reports")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + plain.token()))
                .andReturn().getResponse();

        assertThat(hidden.getStatus()).isEqualTo(403);
        assertThat(json.readTree(hidden.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_FORBIDDEN");
        assertThat(queue.getStatus()).isEqualTo(403);
        assertThat(listingStatus(listing)).isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("AC-114 suspending a user revokes tokens and blocks their next call")
    void suspensionBlocksTheAccount() throws Exception {
        User seller = register("seller", false);
        User moderator = register("moderator", true);
        UUID listing = listing(seller.id(), "FIXED_PRICE", null);

        MockHttpServletResponse suspended = moderation(moderator.token(), "users/" + seller.id() + "/suspend",
                Map.of("reasonCode", "FRAUD", "notes", "Chargebacks"));
        MockHttpServletResponse nextCall = mvc.perform(get("/api/v1/orders")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + seller.token()))
                .andReturn().getResponse();

        assertThat(suspended.getStatus()).isEqualTo(200);
        assertThat(json.readTree(suspended.getContentAsString()).get("status").asText()).isEqualTo("SUSPENDED");
        assertThat(nextCall.getStatus()).isEqualTo(403);
        assertThat(json.readTree(nextCall.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_ACCOUNT_SUSPENDED");
        assertThat(jdbc.queryForObject("select count(*) from refresh_token where user_id = ? "
                + "and revoked_at is null", Long.class, seller.id())).isZero();
    }

    @Test
    @DisplayName("AC-115 every decision writes exactly one audit row")
    void everyDecisionIsAudited() throws Exception {
        User seller = register("seller", false);
        User moderator = register("moderator", true);
        UUID listing = listing(seller.id(), "FIXED_PRICE", null);

        moderation(moderator.token(), "listings/" + listing + "/hide",
                Map.of("reasonCode", "OFFENSIVE", "notes", "Offensive photos"));
        moderation(moderator.token(), "listings/" + listing + "/restore", Map.of("notes", "Cleaned up"));

        assertThat(jdbc.queryForObject("select count(*) from moderation_action", Long.class)).isEqualTo(2L);
        assertThat(jdbc.queryForList("select action from moderation_action order by created_at", String.class))
                .containsExactly("HIDE", "RESTORE");
        JsonNode audit = json.readTree(mvc.perform(get("/api/v1/moderation/actions?targetType=LISTING&targetId=" + listing)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + moderator.token()))
                .andReturn().getResponse().getContentAsString());
        assertThat(audit.get("totalItems").asInt()).isEqualTo(2);
    }

    @Test
    @DisplayName("AC-116 restoring returns an open auction to ACTIVE and a closed one to EXPIRED")
    void restoreDependsOnTheAuctionWindow() throws Exception {
        User seller = register("seller", false);
        User moderator = register("moderator", true);
        UUID openAuction = listing(seller.id(), "AUCTION", Instant.now().plusSeconds(3600));
        UUID closedAuction = listing(seller.id(), "AUCTION", Instant.now().minusSeconds(3600));

        moderation(moderator.token(), "listings/" + openAuction + "/hide",
                Map.of("reasonCode", "SPAM", "notes", "hide"));
        moderation(moderator.token(), "listings/" + closedAuction + "/hide",
                Map.of("reasonCode", "SPAM", "notes", "hide"));
        MockHttpServletResponse restoredOpen = moderation(moderator.token(),
                "listings/" + openAuction + "/restore", Map.of("notes", "ok"));
        MockHttpServletResponse restoredClosed = moderation(moderator.token(),
                "listings/" + closedAuction + "/restore", Map.of("notes", "ok"));

        assertThat(json.readTree(restoredOpen.getContentAsString()).get("status").asText()).isEqualTo("ACTIVE");
        assertThat(json.readTree(restoredClosed.getContentAsString()).get("status").asText())
                .isEqualTo("EXPIRED");
    }
}
