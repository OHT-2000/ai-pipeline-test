package com.marketplace.privacy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.marketplace.platform.AbstractIntegrationTest;
import com.marketplace.privacy.application.PrivacyJobs;
import java.io.ByteArrayInputStream;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@Tag("feature-013")
@AutoConfigureMockMvc
@TestPropertySource(properties = {"app.rate-limit.enabled=false", "app.auction.scheduler-enabled=false",
        "app.orders.scheduler-enabled=false"})
class PrivacyApiTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private PrivacyJobs jobs;

    private UUID categoryId;

    @BeforeEach
    void clean() {
        jdbc.execute("truncate table privacy_request cascade");
        jdbc.execute("truncate table listing cascade");
        jdbc.execute("truncate table banner_daily_stat, banner cascade");
        jdbc.update("delete from app_user where email like 'pv-%'");
        categoryId = jdbc.queryForObject("select id from category where slug = 'cameras'", UUID.class);
    }

    private record User(UUID id, String token, String email) {
    }

    private User register(String prefix) throws Exception {
        String email = "pv-" + prefix + "-" + UUID.randomUUID() + "@example.com";
        MockHttpServletResponse created = mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", "CorrectHorse1!",
                                "displayName", "User " + prefix, "acceptedTerms", true, "acceptedPrivacy", true,
                                "termsVersion", "2026-01", "privacyVersion", "2026-01"))))
                .andReturn().getResponse();
        assertThat(created.getStatus()).isEqualTo(201);
        UUID id = jdbc.queryForObject("select id from app_user where email = ?", UUID.class, email);
        return new User(id, json.readTree(created.getContentAsString()).get("accessToken").asText(), email);
    }

    private MockHttpServletResponse call(MockHttpServletRequestBuilder builder, String token) throws Exception {
        return mvc.perform(builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andReturn().getResponse();
    }

    private UUID listing(UUID seller) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into listing (id, seller_id, category_id, title, description, condition, sale_mode, status,
                    price_amount_minor, price_currency, published_at)
                values (?, ?, ?, 'Privacy camera', 'A working rangefinder in good condition', 'GOOD',
                    'FIXED_PRICE', 'ACTIVE', 1000, 'EUR', now())
                """, id, seller, categoryId);
        return id;
    }

    private UUID openErasure(UUID userId) {
        UUID requestId = UUID.randomUUID();
        jdbc.update("""
                insert into privacy_request (id, user_id, request_type, status, grace_ends_at)
                values (?, ?, 'ERASURE', 'REQUESTED', now() - interval '1 day')
                """, requestId, userId);
        jdbc.update("update app_user set status = 'PENDING_DELETION' where id = ?", userId);
        return requestId;
    }

    @Test
    @DisplayName("AC-140 an export is a zip whose JSON holds the profile, consents and own records")
    void exportContainsOwnDataOnly() throws Exception {
        User user = register("exporter");
        User other = register("other");
        listing(user.id());

        MockHttpServletResponse requested = call(post("/api/v1/me/privacy/exports")
                .contentType(MediaType.APPLICATION_JSON).content("{}"), user.token());
        UUID requestId = json.readTree(requested.getContentAsString()).get("requestId").asText()
                .transform(UUID::fromString);
        MockHttpServletResponse download = call(get("/api/v1/me/privacy/exports/" + requestId + "/download"),
                user.token());

        assertThat(requested.getStatus()).isEqualTo(202);
        assertThat(download.getStatus()).isEqualTo(200);
        assertThat(download.getHeader(HttpHeaders.CONTENT_TYPE)).contains("application/zip");
        String payload = unzip(download.getContentAsByteArray());
        assertThat(payload).contains("\"profile\"").contains("\"consents\"").contains("\"listings\"")
                .contains("Privacy camera").contains("TERMS").contains("PRIVACY");
        assertThat(payload).doesNotContain(other.email());
    }

    @Test
    @DisplayName("AC-141 a second export within a day is throttled and a foreign download is invisible")
    void exportIsThrottledAndPrivate() throws Exception {
        User user = register("throttle");
        User other = register("stranger");
        UUID requestId = json.readTree(call(post("/api/v1/me/privacy/exports")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"), user.token())
                .getContentAsString()).get("requestId").asText().transform(UUID::fromString);

        MockHttpServletResponse second = call(post("/api/v1/me/privacy/exports")
                .contentType(MediaType.APPLICATION_JSON).content("{}"), user.token());
        MockHttpServletResponse foreign = call(get("/api/v1/me/privacy/exports/" + requestId + "/download"),
                other.token());
        jdbc.update("update privacy_request set archive_expires_at = now() - interval '1 minute' where id = ?",
                requestId);
        MockHttpServletResponse expired = call(get("/api/v1/me/privacy/exports/" + requestId + "/download"),
                user.token());

        assertThat(second.getStatus()).isEqualTo(429);
        assertThat(json.readTree(second.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_EXPORT_THROTTLED");
        assertThat(foreign.getStatus()).isEqualTo(404);
        assertThat(expired.getStatus()).isIn(404, 410);
    }

    @Test
    @DisplayName("AC-142 and AC-143 erasure blocks use, revokes sessions and can be cancelled")
    void erasureAndCancel() throws Exception {
        User user = register("erasure");

        MockHttpServletResponse requested = call(post("/api/v1/me/privacy/erasure")
                .contentType(MediaType.APPLICATION_JSON).content("{}"), user.token());
        JsonNode body = json.readTree(requested.getContentAsString());
        Instant graceEndsAt = Instant.parse(body.get("graceEndsAt").asText());
        String statusAfterRequest = jdbc.queryForObject("select status from app_user where id = ?",
                String.class, user.id());
        MockHttpServletResponse blocked = call(get("/api/v1/me"), user.token());
        MockHttpServletResponse cancelled = call(post("/api/v1/me/privacy/erasure/cancel")
                .contentType(MediaType.APPLICATION_JSON).content("{}"), user.token());

        assertThat(requested.getStatus()).isEqualTo(202);
        assertThat(body.get("status").asText()).isEqualTo("REQUESTED");
        assertThat(graceEndsAt).isAfter(Instant.now().plus(Duration.ofDays(29)));
        assertThat(statusAfterRequest).isEqualTo("PENDING_DELETION");
        assertThat(jdbc.queryForObject("select count(*) from refresh_token where user_id = ? "
                + "and revoked_at is null", Long.class, user.id())).isZero();
        assertThat(blocked.getStatus()).isEqualTo(403);
        assertThat(json.readTree(blocked.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_ACCOUNT_PENDING_DELETION");
        assertThat(cancelled.getStatus()).isEqualTo(200);
        assertThat(json.readTree(cancelled.getContentAsString()).get("status").asText()).isEqualTo("ACTIVE");
        assertThat(jdbc.queryForObject("select status from app_user where id = ?", String.class, user.id()))
                .isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("AC-144 anonymization removes personal data and keeps the financial records")
    void anonymizationRemovesPersonalData() throws Exception {
        User user = register("anonymize");
        UUID listingId = listing(user.id());
        UUID buyer = UUID.randomUUID();
        jdbc.update("insert into app_user (id, email, password_hash, display_name) values (?, ?, 'x', 'Buyer')",
                buyer, "pv-buyer-" + UUID.randomUUID() + "@example.com");
        UUID orderId = UUID.randomUUID();
        jdbc.update("""
                insert into marketplace_order (id, listing_id, buyer_id, seller_id, status, item_price_minor,
                    total_minor, currency, payment_due_at)
                values (?, ?, ?, ?, 'COMPLETED', 1000, 1000, 'EUR', now() + interval '3 days')
                """, orderId, listingId, buyer, user.id());
        UUID requestId = openErasure(user.id());

        jobs.anonymizeDue();

        Map<String, Object> row = jdbc.queryForMap("select email, display_name, password_hash, phone_e164, city, "
                + "status, anonymized_at, contact_sharing_enabled from app_user where id = ?", user.id());
        assertThat(row.get("email").toString()).startsWith("deleted+").endsWith("@invalid.invalid");
        assertThat(row.get("display_name")).isEqualTo("Deleted user");
        assertThat(row.get("password_hash")).isNull();
        assertThat(row.get("status")).isEqualTo("DELETED");
        assertThat(row.get("anonymized_at")).isNotNull();
        assertThat(row.get("contact_sharing_enabled")).isEqualTo(false);
        assertThat(jdbc.queryForObject("select status from listing where id = ?", String.class, listingId))
                .isEqualTo("ARCHIVED");
        assertThat(jdbc.queryForObject("select status from marketplace_order where id = ?", String.class,
                orderId)).isEqualTo("COMPLETED");
        assertThat(jdbc.queryForObject("select status from privacy_request where id = ?", String.class,
                requestId)).isEqualTo("COMPLETED");
    }

    @Test
    @DisplayName("AC-145 a paid order defers anonymization and leaves the account intact")
    void paidOrderDefersAnonymization() throws Exception {
        User user = register("deferred");
        UUID listingId = listing(user.id());
        UUID buyer = UUID.randomUUID();
        jdbc.update("insert into app_user (id, email, password_hash, display_name) values (?, ?, 'x', 'Buyer')",
                buyer, "pv-b2-" + UUID.randomUUID() + "@example.com");
        jdbc.update("""
                insert into marketplace_order (id, listing_id, buyer_id, seller_id, status, item_price_minor,
                    total_minor, currency, paid_at, payment_due_at)
                values (?, ?, ?, ?, 'PAID', 1000, 1000, 'EUR', now(), now() + interval '3 days')
                """, UUID.randomUUID(), listingId, buyer, user.id());
        UUID requestId = openErasure(user.id());

        jobs.anonymizeDue();

        assertThat(jdbc.queryForObject("select status from privacy_request where id = ?", String.class,
                requestId)).isEqualTo("DEFERRED");
        assertThat(jdbc.queryForObject("select email from app_user where id = ?", String.class, user.id()))
                .isEqualTo(user.email());
        assertThat(jdbc.queryForObject("select status from app_user where id = ?", String.class, user.id()))
                .isEqualTo("PENDING_DELETION");
    }

    @Test
    @DisplayName("AC-146 consent is recorded at registration, withdrawn at once and audited")
    void consentLifecycle() throws Exception {
        User user = register("consent");
        MockHttpServletResponse sharing = call(
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/v1/me")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"contactSharingEnabled\":true}"),
                user.token());

        assertThat(jdbc.queryForObject("select count(*) from consent_record where user_id = ? "
                + "and consent_type in ('TERMS','PRIVACY')", Long.class, user.id())).isEqualTo(2);
        assertThat(sharing.getStatus()).isEqualTo(200);
        assertThat(jdbc.queryForObject("select count(*) from consent_record where user_id = ? "
                + "and consent_type = 'CONTACT_SHARING' and revoked_at is null", Long.class, user.id()))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from audit_log where actor_id = ? "
                + "and action = 'CONTACT_SHARING_ENABLED'", Long.class, user.id())).isGreaterThan(0);
        assertThat(jdbc.queryForObject("select contact_sharing_enabled from app_user where id = ?",
                Boolean.class, user.id())).isTrue();
        MockHttpServletResponse missingConsent = mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", "pv-noconsent-" + UUID.randomUUID()
                                + "@example.com", "password", "CorrectHorse1!", "displayName", "No Consent",
                                "acceptedTerms", false, "acceptedPrivacy", false, "termsVersion", "2026-01",
                                "privacyVersion", "2026-01"))))
                .andReturn().getResponse();
        assertThat(missingConsent.getStatus()).isEqualTo(400);
        assertThat(json.readTree(missingConsent.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_CONSENT_REQUIRED");
    }

    @Test
    @DisplayName("AC-147 retention removes stale rows once and the second run removes nothing")
    void retentionIsIdempotent() throws Exception {
        User user = register("retention");
        jdbc.update("""
                insert into refresh_token (user_id, family_id, token_hash, issued_at, expires_at)
                values (?, gen_random_uuid(), ?, now() - interval '70 days', now() - interval '40 days')
                """, user.id(), ("stale-" + UUID.randomUUID()).getBytes());
        jdbc.update("insert into login_attempt (email_hash, success, attempted_at) "
                + "values ('h', false, now() - interval '100 days')");
        jdbc.update("insert into idempotency_key (user_id, key, endpoint, request_hash, created_at) "
                + "values (?, ?, 'x', 'h', now() - interval '2 days')", user.id(), "k-" + UUID.randomUUID());
        UUID bannerId = UUID.randomUUID();
        jdbc.update("""
                insert into banner (id, title, image_url, alt_text, target_url, slot, starts_at, ends_at)
                values (?, 'Old banner', 'https://cdn.example.com/o.png', 'Old banner alt',
                    'https://example.com/o', 'HOME_HERO', now() - interval '900 days', now() - interval '800 days')
                """, bannerId);
        jdbc.update("insert into banner_daily_stat (banner_id, day, impressions) "
                + "values (?, current_date - 800, 5)", bannerId);

        jobs.runRetention();
        long remaining = jdbc.queryForObject("select count(*) from login_attempt where attempted_at < "
                + "now() - interval '90 days'", Long.class);
        int secondRun = jobs.runRetention().processed();

        assertThat(remaining).isZero();
        assertThat(jdbc.queryForObject("select count(*) from idempotency_key", Long.class)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from banner_daily_stat", Long.class)).isZero();
        assertThat(secondRun).isZero();
    }

    private String unzip(byte[] archive) throws Exception {
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(archive))) {
            ZipEntry entry = zip.getNextEntry();
            assertThat(entry).isNotNull();
            return new String(zip.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
    }
}
