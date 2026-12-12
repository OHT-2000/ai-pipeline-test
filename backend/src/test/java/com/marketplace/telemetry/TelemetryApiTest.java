package com.marketplace.telemetry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.marketplace.platform.AbstractIntegrationTest;
import com.marketplace.trading.infrastructure.OrderJobsScheduler;
import java.time.Instant;
import java.time.LocalDate;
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

@Tag("feature-012")
@AutoConfigureMockMvc
@TestPropertySource(properties = {"app.rate-limit.enabled=false", "app.auction.scheduler-enabled=false",
        "app.orders.scheduler-enabled=true"})
class TelemetryApiTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private OrderJobsScheduler orderJobs;

    private UUID categoryId;

    @BeforeEach
    void clean() {
        jdbc.execute("truncate table scheduled_job_run cascade");
        jdbc.execute("truncate table banner_daily_stat, banner cascade");
        jdbc.execute("truncate table moderation_action, report cascade");
        jdbc.execute("truncate table listing cascade");
        jdbc.update("delete from app_user where email like 'tl-%'");
        categoryId = jdbc.queryForObject("select id from category where slug = 'cameras'", UUID.class);
    }

    private record User(UUID id, String token, String email) {
    }

    private User register(String prefix, String role) throws Exception {
        String email = "tl-" + prefix + "-" + UUID.randomUUID() + "@example.com";
        MockHttpServletResponse created = mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", "CorrectHorse1!",
                                "displayName", "User " + prefix, "acceptedTerms", true, "acceptedPrivacy", true,
                                "termsVersion", "2026-01", "privacyVersion", "2026-01"))))
                .andReturn().getResponse();
        assertThat(created.getStatus()).isEqualTo(201);
        UUID id = jdbc.queryForObject("select id from app_user where email = ?", UUID.class, email);
        String token = json.readTree(created.getContentAsString()).get("accessToken").asText();
        if (role != null) {
            jdbc.update("insert into user_role (user_id, role) values (?, ?)", id, role);
            token = json.readTree(mvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of("email", email, "password", "CorrectHorse1!"))))
                    .andReturn().getResponse().getContentAsString()).get("accessToken").asText();
        }
        return new User(id, token, email);
    }

    private MockHttpServletResponse metrics(String token) throws Exception {
        return mvc.perform(get("/api/v1/admin/metrics?from=" + LocalDate.now().minusDays(1)
                + "&to=" + LocalDate.now()).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andReturn().getResponse();
    }

    private long today(JsonNode body, String name) {
        for (JsonNode series : body.get("metrics")) {
            if (name.equals(series.get("name").asText())) {
                for (JsonNode point : series.get("points")) {
                    if (LocalDate.now().toString().equals(point.get("date").asText())) {
                        return point.get("value").asLong();
                    }
                }
            }
        }
        return -1;
    }

    @Test
    @DisplayName("AC-130 only an admin may read the metrics")
    void onlyAdminReadsMetrics() throws Exception {
        User plain = register("plain", null);
        User moderator = register("moderator", "MODERATOR");
        User admin = register("admin", "ADMIN");

        assertThat(metrics(plain.token()).getStatus()).isEqualTo(403);
        assertThat(metrics(moderator.token()).getStatus()).isEqualTo(403);
        assertThat(metrics(admin.token()).getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("AC-131 events increase their counter and a second read does not double count")
    void countersFollowEvents() throws Exception {
        User admin = register("admin", "ADMIN");
        register("buyer", null);
        UUID listingId = UUID.randomUUID();
        jdbc.update("""
                insert into listing (id, seller_id, category_id, title, description, condition, sale_mode, status,
                    price_amount_minor, price_currency, published_at)
                values (?, ?, ?, 'Metric camera', 'A working rangefinder in good condition', 'GOOD',
                    'FIXED_PRICE', 'ACTIVE', 1000, 'EUR', now())
                """, listingId, admin.id(), categoryId);
        UUID bannerId = json.readTree(mvc.perform(post("/api/v1/admin/banners")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("title", "Metric banner",
                                "imageUrl", "https://cdn.example.com/b.png", "altText", "Metric banner alt",
                                "targetUrl", "https://example.com/x", "slot", "HOME_HERO",
                                "startsAt", Instant.now().minusSeconds(60).toString(),
                                "endsAt", Instant.now().plusSeconds(3600).toString()))))
                .andReturn().getResponse().getContentAsString()).get("id").asText().transform(UUID::fromString);
        mvc.perform(post("/api/v1/banners/" + bannerId + "/impression")).andReturn();

        JsonNode first = json.readTree(metrics(admin.token()).getContentAsString());
        JsonNode second = json.readTree(metrics(admin.token()).getContentAsString());

        assertThat(today(first, "registrations_total")).isGreaterThanOrEqualTo(2);
        assertThat(today(first, "listings_published_total")).isGreaterThanOrEqualTo(1);
        assertThat(today(first, "banner_impressions_total")).isGreaterThanOrEqualTo(1);
        assertThat(second).isEqualTo(first);
    }

    @Test
    @DisplayName("AC-132 the metrics payload carries no address and no identifier")
    void metricsCarryNoIdentifiers() throws Exception {
        User admin = register("admin", "ADMIN");

        String body = metrics(admin.token()).getContentAsString();

        assertThat(body).doesNotContain("@example.com");
        assertThat(body).doesNotContain(admin.id().toString());
        assertThat(body).doesNotContain("\"email\"");
        assertThat(body).contains("registrations_total");
    }

    @Test
    @DisplayName("AC-135 a scheduler tick leaves one row per job")
    void schedulerTickIsRecorded() {
        long expiredBefore = runs("expire-orders");
        long completedBefore = runs("auto-complete-orders");

        orderJobs.tick();

        assertThat(runs("expire-orders")).isGreaterThan(expiredBefore);
        assertThat(runs("auto-complete-orders")).isGreaterThan(completedBefore);
    }

    private long runs(String jobName) {
        return jdbc.queryForObject("select count(*) from scheduled_job_run where job_name = ?",
                Long.class, jobName);
    }
}
