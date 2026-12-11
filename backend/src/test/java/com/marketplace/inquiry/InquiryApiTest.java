package com.marketplace.inquiry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.marketplace.platform.AbstractIntegrationTest;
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

@Tag("feature-009")
@AutoConfigureMockMvc
@TestPropertySource(properties = {"app.rate-limit.enabled=false", "app.auction.scheduler-enabled=false",
        "app.orders.scheduler-enabled=false"})
class InquiryApiTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private JdbcTemplate jdbc;

    private UUID categoryId;

    @BeforeEach
    void clean() {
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
        jdbc.update("delete from app_user where email like 'inq-%'");
        categoryId = jdbc.queryForObject("select id from category where slug = 'cameras'", UUID.class);
    }

    private record User(UUID id, String token, String email) {
    }

    private User register(String prefix, boolean shareContact) throws Exception {
        String email = "inq-" + prefix + "-" + UUID.randomUUID() + "@example.com";
        MockHttpServletResponse response = mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", "CorrectHorse1!",
                                "displayName", "User " + prefix, "acceptedTerms", true, "acceptedPrivacy", true,
                                "termsVersion", "2026-01", "privacyVersion", "2026-01"))))
                .andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(201);
        UUID id = jdbc.queryForObject("select id from app_user where email = ?", UUID.class, email);
        if (shareContact) {
            jdbc.update("update app_user set contact_sharing_enabled = true, phone_e164 = '+37060000000' "
                    + "where id = ?", id);
        }
        return new User(id, json.readTree(response.getContentAsString()).get("accessToken").asText(), email);
    }

    private UUID listing(UUID sellerId) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into listing (id, seller_id, category_id, title, description, condition, sale_mode, status,
                    price_amount_minor, price_currency, published_at)
                values (?, ?, ?, ?, 'A working rangefinder in good condition', 'GOOD', 'FIXED_PRICE', 'ACTIVE',
                        1200, 'EUR', now())
                """, id, sellerId, categoryId, "Inquiry camera " + id.toString().substring(0, 6));
        return id;
    }

    private MockHttpServletResponse open(String token, UUID listingId) throws Exception {
        return mvc.perform(post("/api/v1/inquiries")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("listingId", listingId.toString()))))
                .andReturn().getResponse();
    }

    private MockHttpServletResponse send(String token, String threadId, String body) throws Exception {
        return mvc.perform(post("/api/v1/inquiries/" + threadId + "/messages")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("body", body)))).andReturn().getResponse();
    }

    private MockHttpServletResponse read(String token, String path) throws Exception {
        return mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andReturn().getResponse();
    }

    @Test
    @DisplayName("AC-100 opening an inquiry twice returns the same thread")
    void openingTwiceReturnsSameThread() throws Exception {
        User seller = register("seller", false);
        User buyer = register("buyer", false);
        UUID listing = listing(seller.id());

        MockHttpServletResponse first = open(buyer.token(), listing);
        MockHttpServletResponse second = open(buyer.token(), listing);

        assertThat(first.getStatus()).isEqualTo(200);
        JsonNode body = json.readTree(first.getContentAsString());
        assertThat(body.at("/buyer/id").asText()).isEqualTo(buyer.id().toString());
        assertThat(body.at("/seller/id").asText()).isEqualTo(seller.id().toString());
        assertThat(json.readTree(second.getContentAsString()).get("id").asText())
                .isEqualTo(body.get("id").asText());
        assertThat(jdbc.queryForObject("select count(*) from inquiry_thread", Long.class)).isEqualTo(1L);
    }

    @Test
    @DisplayName("AC-101 the seller cannot open an inquiry on their own listing")
    void sellerCannotOpenOwnInquiry() throws Exception {
        User seller = register("seller", false);
        UUID listing = listing(seller.id());

        MockHttpServletResponse response = open(seller.token(), listing);

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(json.readTree(response.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_SELF_PURCHASE");
        assertThat(jdbc.queryForObject("select count(*) from inquiry_thread", Long.class)).isZero();
    }

    @Test
    @DisplayName("AC-102 a stranger cannot read or write in a thread")
    void strangerIsInvisible() throws Exception {
        User seller = register("seller", false);
        User buyer = register("buyer", false);
        User stranger = register("stranger", false);
        String threadId = json.readTree(open(buyer.token(), listing(seller.id())).getContentAsString())
                .get("id").asText();

        assertThat(read(stranger.token(), "/api/v1/inquiries/" + threadId).getStatus()).isEqualTo(404);
        assertThat(send(stranger.token(), threadId, "Hello?").getStatus()).isEqualTo(404);
        assertThat(read(buyer.token(), "/api/v1/inquiries/" + threadId).getStatus()).isEqualTo(200);
        assertThat(read(seller.token(), "/api/v1/inquiries/" + threadId).getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("AC-103 markup and overlong messages are refused, a valid one is stored")
    void messageValidation() throws Exception {
        User seller = register("seller", false);
        User buyer = register("buyer", false);
        String threadId = json.readTree(open(buyer.token(), listing(seller.id())).getContentAsString())
                .get("id").asText();

        MockHttpServletResponse markup = send(buyer.token(), threadId, "<b>hello</b>");
        MockHttpServletResponse long_ = send(buyer.token(), threadId, "x".repeat(2001));
        MockHttpServletResponse valid = send(buyer.token(), threadId, "Is the lens free of scratches?");

        assertThat(markup.getStatus()).isEqualTo(400);
        assertThat(json.readTree(markup.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_INVALID_MESSAGE");
        assertThat(long_.getStatus()).isEqualTo(400);
        assertThat(valid.getStatus()).isEqualTo(201);
        JsonNode message = json.readTree(valid.getContentAsString());
        assertThat(message.get("body").asText()).isEqualTo("Is the lens free of scratches?");
        assertThat(message.get("senderId").asText()).isEqualTo(buyer.id().toString());
        assertThat(message.get("createdAt").asText()).isNotBlank();
        assertThat(jdbc.queryForObject("select count(*) from inquiry_message", Long.class)).isEqualTo(1L);
    }

    @Test
    @DisplayName("AC-104 a closed thread refuses new messages but stays readable")
    void closedThreadRefusesMessages() throws Exception {
        User seller = register("seller", false);
        User buyer = register("buyer", false);
        String threadId = json.readTree(open(buyer.token(), listing(seller.id())).getContentAsString())
                .get("id").asText();
        send(buyer.token(), threadId, "First question");

        MockHttpServletResponse closed = mvc.perform(post("/api/v1/inquiries/" + threadId + "/close")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + seller.token())
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andReturn().getResponse();
        MockHttpServletResponse afterClose = send(buyer.token(), threadId, "One more thing");

        assertThat(closed.getStatus()).isEqualTo(200);
        assertThat(json.readTree(closed.getContentAsString()).get("status").asText()).isEqualTo("CLOSED");
        assertThat(afterClose.getStatus()).isEqualTo(409);
        assertThat(json.readTree(afterClose.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_THREAD_CLOSED");
        assertThat(json.readTree(read(buyer.token(), "/api/v1/inquiries/" + threadId).getContentAsString())
                .get("messages").size()).isEqualTo(1);
    }

    @Test
    @DisplayName("AC-105 no inquiry response carries an email or a phone number")
    void noContactLeak() throws Exception {
        User seller = register("seller", true);
        User buyer = register("buyer", false);
        String threadId = json.readTree(open(buyer.token(), listing(seller.id())).getContentAsString())
                .get("id").asText();
        send(buyer.token(), threadId, "Hello there");

        String detail = read(buyer.token(), "/api/v1/inquiries/" + threadId).getContentAsString();
        String list = read(seller.token(), "/api/v1/inquiries?role=seller").getContentAsString();

        assertThat(detail).doesNotContain(seller.email()).doesNotContain("@example.com")
                .doesNotContain("+37060000000");
        assertThat(list).doesNotContain("@example.com").doesNotContain("+37060000000");
        assertThat(detail).doesNotContain("\"email\"").doesNotContain("\"phone\"");
    }

    @Test
    @DisplayName("AC-106 a thread opens the same way with or without contact sharing")
    void contactSharingDoesNotChangeThreads() throws Exception {
        User sharing = register("sharing", true);
        User quiet = register("quiet", false);
        User buyer = register("buyer", false);

        MockHttpServletResponse withSharing = open(buyer.token(), listing(sharing.id()));
        MockHttpServletResponse withoutSharing = open(buyer.token(), listing(quiet.id()));

        assertThat(withSharing.getStatus()).isEqualTo(200);
        assertThat(withoutSharing.getStatus()).isEqualTo(200);
        assertThat(withSharing.getContentAsString()).doesNotContain("@example.com");
        assertThat(withoutSharing.getContentAsString()).doesNotContain("@example.com");
        assertThat(json.readTree(withSharing.getContentAsString()).at("/seller/displayName").asText())
                .isEqualTo("User sharing");
    }
}
