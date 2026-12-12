package com.marketplace.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.marketplace.platform.AbstractIntegrationTest;
import com.marketplace.trading.application.AutoCompleteOrders;
import com.marketplace.trading.application.ExpireOrders;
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

@Tag("feature-008")
@AutoConfigureMockMvc
@TestPropertySource(properties = {"app.rate-limit.enabled=false", "app.auction.scheduler-enabled=false",
        "app.orders.scheduler-enabled=false"})
class OrderApiTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "CorrectHorse1!";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private ExpireOrders expireOrders;
    @Autowired
    private AutoCompleteOrders autoCompleteOrders;

    private UUID categoryId;

    @BeforeEach
    void clean() {
        jdbc.execute("truncate table ledger_entry, payment, marketplace_order cascade");
        jdbc.update("update auction set current_high_bid_id = null");
        jdbc.update("delete from bid");
        jdbc.update("delete from auction");
        jdbc.update("delete from listing_image");
        jdbc.update("delete from media_upload");
        jdbc.update("delete from listing_revision");
        jdbc.execute("truncate table marketplace_order cascade");
        jdbc.update("delete from listing");
        jdbc.update("delete from idempotency_key");
        jdbc.update("delete from app_user where email like 'buyer-%'");
        categoryId = jdbc.queryForObject("select id from category where slug = 'cameras'", UUID.class);
    }

    private record User(UUID id, String token, String email) {
    }

    private User register(String prefix) throws Exception {
        String email = "buyer-" + prefix + "-" + UUID.randomUUID() + "@example.com";
        MockHttpServletResponse response = mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", PASSWORD,
                                "displayName", "Buyer " + prefix, "acceptedTerms", true, "acceptedPrivacy", true,
                                "termsVersion", "2026-01", "privacyVersion", "2026-01"))))
                .andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(201);
        UUID id = jdbc.queryForObject("select id from app_user where email = ?", UUID.class, email);
        return new User(id, json.readTree(response.getContentAsString()).get("accessToken").asText(), email);
    }

    private UUID fixedPrice(UUID sellerId, long price) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into listing (id, seller_id, category_id, title, description, condition, sale_mode, status,
                    price_amount_minor, price_currency, published_at)
                values (?, ?, ?, ?, 'A working rangefinder in good condition', 'GOOD', 'FIXED_PRICE', 'ACTIVE',
                        ?, 'EUR', now())
                """, id, sellerId, categoryId, "Fixed camera " + id.toString().substring(0, 6), price);
        return id;
    }

    private MockHttpServletResponse create(String token, UUID listingId, String key) throws Exception {
        var request = post("/api/v1/orders").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("listingId", listingId.toString())))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        if (key != null) {
            request = request.header("Idempotency-Key", key);
        }
        return mvc.perform(request).andReturn().getResponse();
    }

    private MockHttpServletResponse pay(String token, String orderId, String key) throws Exception {
        return mvc.perform(post("/api/v1/orders/" + orderId + "/payment")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andReturn().getResponse();
    }

    private MockHttpServletResponse action(String token, String orderId, String action) throws Exception {
        return mvc.perform(post("/api/v1/orders/" + orderId + "/" + action)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andReturn().getResponse();
    }

    private MockHttpServletResponse read(String token, String path) throws Exception {
        return mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andReturn().getResponse();
    }

    private String orderStatus(String orderId) {
        return jdbc.queryForObject("select status from marketplace_order where id = ?::uuid",
                String.class, orderId);
    }

    private String listingStatus(UUID listingId) {
        return jdbc.queryForObject("select status from listing where id = ?", String.class, listingId);
    }

    @Test
    @DisplayName("AC-090 buy-now on a fixed-price listing creates one awaiting order")
    void buyNowCreatesOrder() throws Exception {
        User seller = register("seller");
        User buyer = register("buyer");
        UUID listing = fixedPrice(seller.id(), 1999L);

        MockHttpServletResponse response = create(buyer.token(), listing, "ac-090");

        assertThat(response.getStatus()).isEqualTo(201);
        JsonNode body = json.readTree(response.getContentAsString());
        assertThat(body.get("status").asText()).isEqualTo("AWAITING_PAYMENT");
        assertThat(body.get("origin").asText()).isEqualTo("BUY_NOW");
        assertThat(body.at("/itemPrice/amountMinor").asLong()).isEqualTo(1999L);
        assertThat(body.at("/fee/amountMinor").asLong()).isZero();
        assertThat(body.at("/total/amountMinor").asLong()).isEqualTo(1999L);
        assertThat(body.get("counterpartyContact").isNull()).isTrue();
        assertThat(listingStatus(listing)).isEqualTo("SOLD");
    }

    @Test
    @DisplayName("AC-091 paying captures once and balances the ledger")
    void paymentBalancesLedger() throws Exception {
        User seller = register("seller");
        User buyer = register("buyer");
        UUID listing = fixedPrice(seller.id(), 1999L);
        String orderId = json.readTree(create(buyer.token(), listing, "ac-091-c").getContentAsString())
                .get("id").asText();

        MockHttpServletResponse response = pay(buyer.token(), orderId, "ac-091-p");

        assertThat(response.getStatus()).isEqualTo(200);
        JsonNode body = json.readTree(response.getContentAsString());
        assertThat(body.get("status").asText()).isEqualTo("PAID");
        assertThat(body.at("/payment/provider").asText()).isEqualTo("SIMULATED");
        assertThat(body.at("/payment/status").asText()).isEqualTo("CAPTURED");
        assertThat(body.at("/counterpartyContact/email").asText()).isEqualTo(seller.email());
        assertThat(jdbc.queryForObject("select count(*) from payment where order_id = ?::uuid", Long.class,
                orderId)).isEqualTo(1L);
        Long balance = jdbc.queryForObject("""
                select coalesce(sum(case when direction = 'CREDIT' then amount_minor else -amount_minor end), 0)
                from ledger_entry where order_id = ?::uuid
                """, Long.class, orderId);
        assertThat(balance).isZero();
    }

    @Test
    @DisplayName("AC-092 replaying the payment key returns the original response")
    void paymentReplayIsIdempotent() throws Exception {
        User seller = register("seller");
        User buyer = register("buyer");
        UUID listing = fixedPrice(seller.id(), 500L);
        String orderId = json.readTree(create(buyer.token(), listing, "ac-092-c").getContentAsString())
                .get("id").asText();

        MockHttpServletResponse first = pay(buyer.token(), orderId, "ac-092-p");
        MockHttpServletResponse replay = pay(buyer.token(), orderId, "ac-092-p");

        assertThat(first.getStatus()).isEqualTo(200);
        assertThat(replay.getStatus()).isEqualTo(200);
        assertThat(json.readTree(replay.getContentAsString()))
                .isEqualTo(json.readTree(first.getContentAsString()));
        assertThat(jdbc.queryForObject("select count(*) from payment where order_id = ?::uuid", Long.class,
                orderId)).isEqualTo(1L);
        assertThat(jdbc.queryForObject("select count(*) from ledger_entry where order_id = ?::uuid", Long.class,
                orderId)).isEqualTo(2L);
    }

    @Test
    @DisplayName("AC-093 the seller cannot buy their own listing")
    void sellerCannotBuy() throws Exception {
        User seller = register("seller");
        UUID listing = fixedPrice(seller.id(), 1000L);

        MockHttpServletResponse response = create(seller.token(), listing, "ac-093");

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(json.readTree(response.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_SELF_PURCHASE");
    }

    @Test
    @DisplayName("AC-094 paying after the window is refused and leaves the order unpaid")
    void paymentAfterWindowIsRefused() throws Exception {
        User seller = register("seller");
        User buyer = register("buyer");
        UUID listing = fixedPrice(seller.id(), 700L);
        String orderId = json.readTree(create(buyer.token(), listing, "ac-094-c").getContentAsString())
                .get("id").asText();
        jdbc.update("update marketplace_order set payment_due_at = now() - interval '1 minute' where id = ?::uuid",
                orderId);

        MockHttpServletResponse response = pay(buyer.token(), orderId, "ac-094-p");

        assertThat(response.getStatus()).isEqualTo(409);
        assertThat(json.readTree(response.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_PAYMENT_WINDOW_CLOSED");
        assertThat(orderStatus(orderId)).isEqualTo("AWAITING_PAYMENT");
    }

    @Test
    @DisplayName("AC-095 the expiry job expires an unpaid order once and releases the listing")
    void expiryJobRunsOnce() throws Exception {
        User seller = register("seller");
        User buyer = register("buyer");
        UUID listing = fixedPrice(seller.id(), 800L);
        String orderId = json.readTree(create(buyer.token(), listing, "ac-095-c").getContentAsString())
                .get("id").asText();
        jdbc.update("update marketplace_order set payment_due_at = now() - interval '1 hour' where id = ?::uuid",
                orderId);

        expireOrders.run();
        expireOrders.run();

        assertThat(orderStatus(orderId)).isEqualTo("EXPIRED");
        assertThat(listingStatus(listing)).isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("AC-096 cancelling before payment releases the listing; a paid order cannot be cancelled")
    void cancellationRules() throws Exception {
        User seller = register("seller");
        User buyer = register("buyer");
        UUID listing = fixedPrice(seller.id(), 900L);
        String orderId = json.readTree(create(buyer.token(), listing, "ac-096-c").getContentAsString())
                .get("id").asText();

        MockHttpServletResponse cancelled = action(buyer.token(), orderId, "cancel");
        assertThat(cancelled.getStatus()).isEqualTo(200);
        assertThat(json.readTree(cancelled.getContentAsString()).get("status").asText()).isEqualTo("CANCELLED");
        assertThat(listingStatus(listing)).isEqualTo("ACTIVE");

        UUID second = fixedPrice(seller.id(), 950L);
        String paidOrder = json.readTree(create(buyer.token(), second, "ac-096-c2").getContentAsString())
                .get("id").asText();
        assertThat(pay(buyer.token(), paidOrder, "ac-096-p").getStatus()).isEqualTo(200);

        MockHttpServletResponse refused = action(buyer.token(), paidOrder, "cancel");
        assertThat(refused.getStatus()).isEqualTo(409);
        assertThat(json.readTree(refused.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_INVALID_STATE_TRANSITION");
    }

    @Test
    @DisplayName("AC-097 confirming receipt completes once, and auto-completion reaches the same state")
    void completionRules() throws Exception {
        User seller = register("seller");
        User buyer = register("buyer");
        UUID listing = fixedPrice(seller.id(), 1200L);
        String orderId = json.readTree(create(buyer.token(), listing, "ac-097-c").getContentAsString())
                .get("id").asText();
        assertThat(pay(buyer.token(), orderId, "ac-097-p").getStatus()).isEqualTo(200);

        MockHttpServletResponse first = action(buyer.token(), orderId, "confirm-receipt");
        MockHttpServletResponse second = action(buyer.token(), orderId, "confirm-receipt");

        assertThat(first.getStatus()).isEqualTo(200);
        assertThat(json.readTree(first.getContentAsString()).get("status").asText()).isEqualTo("COMPLETED");
        assertThat(json.readTree(second.getContentAsString()).get("status").asText()).isEqualTo("COMPLETED");

        UUID other = fixedPrice(seller.id(), 1300L);
        String stale = json.readTree(create(buyer.token(), other, "ac-097-c2").getContentAsString())
                .get("id").asText();
        assertThat(pay(buyer.token(), stale, "ac-097-p2").getStatus()).isEqualTo(200);
        jdbc.update("update marketplace_order set paid_at = now() - interval '15 days' where id = ?::uuid", stale);
        autoCompleteOrders.run();
        assertThat(orderStatus(stale)).isEqualTo("COMPLETED");
    }

    @Test
    @DisplayName("AC-098 orders are scoped to their parties and contact appears only after payment")
    void orderVisibilityAndContactGate() throws Exception {
        User seller = register("seller");
        User buyer = register("buyer");
        User stranger = register("stranger");
        UUID listing = fixedPrice(seller.id(), 1500L);
        String orderId = json.readTree(create(buyer.token(), listing, "ac-098-c").getContentAsString())
                .get("id").asText();

        assertThat(json.readTree(read(buyer.token(), "/api/v1/orders?role=buyer").getContentAsString())
                .get("totalItems").asInt()).isEqualTo(1);
        assertThat(json.readTree(read(seller.token(), "/api/v1/orders?role=seller").getContentAsString())
                .get("totalItems").asInt()).isEqualTo(1);
        assertThat(json.readTree(read(stranger.token(), "/api/v1/orders?role=buyer").getContentAsString())
                .get("totalItems").asInt()).isZero();
        assertThat(read(stranger.token(), "/api/v1/orders/" + orderId).getStatus()).isEqualTo(404);

        JsonNode before = json.readTree(read(buyer.token(), "/api/v1/orders/" + orderId).getContentAsString());
        assertThat(before.get("counterpartyContact").isNull()).isTrue();

        assertThat(pay(buyer.token(), orderId, "ac-098-p").getStatus()).isEqualTo(200);
        JsonNode after = json.readTree(read(buyer.token(), "/api/v1/orders/" + orderId).getContentAsString());
        assertThat(after.at("/counterpartyContact/email").asText()).isEqualTo(seller.email());
    }
}
