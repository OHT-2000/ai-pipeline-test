package com.marketplace.banner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.marketplace.platform.AbstractIntegrationTest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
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

@Tag("feature-011")
@AutoConfigureMockMvc
@TestPropertySource(properties = {"app.rate-limit.enabled=false", "app.auction.scheduler-enabled=false",
        "app.orders.scheduler-enabled=false"})
class BannerApiTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void clean() {
        jdbc.execute("truncate table banner_daily_stat, banner cascade");
        jdbc.update("delete from app_user where email like 'bn-%'");
    }

    private record User(UUID id, String token) {
    }

    private User register(String prefix, String role) throws Exception {
        String email = "bn-" + prefix + "-" + UUID.randomUUID() + "@example.com";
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
            MockHttpServletResponse login = mvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of("email", email, "password", "CorrectHorse1!"))))
                    .andReturn().getResponse();
            token = json.readTree(login.getContentAsString()).get("accessToken").asText();
        }
        return new User(id, token);
    }

    private Map<String, Object> bannerBody(String slot, Instant startsAt, Instant endsAt) {
        Map<String, Object> body = new HashMap<>();
        body.put("title", "Winter sale");
        body.put("imageUrl", "https://cdn.example.com/winter.png");
        body.put("altText", "Winter sale up to 50%");
        body.put("targetUrl", "https://example.com/winter");
        body.put("slot", slot);
        body.put("startsAt", startsAt.toString());
        body.put("endsAt", endsAt.toString());
        return body;
    }

    private MockHttpServletResponse create(String token, Map<String, Object> body) throws Exception {
        return mvc.perform(post("/api/v1/admin/banners")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body))).andReturn().getResponse();
    }

    private JsonNode served(String slot) throws Exception {
        return json.readTree(mvc.perform(get("/api/v1/banners?slot=" + slot)).andReturn().getResponse()
                .getContentAsString());
    }

    @Test
    @DisplayName("AC-120 an admin creates a banner and the slot serves it")
    void createdBannerIsServed() throws Exception {
        User admin = register("admin", "ADMIN");
        Instant now = Instant.now();

        MockHttpServletResponse created = create(admin.token(),
                bannerBody("HOME_HERO", now.minus(1, ChronoUnit.HOURS), now.plus(7, ChronoUnit.DAYS)));
        JsonNode served = served("HOME_HERO");

        assertThat(created.getStatus()).isEqualTo(201);
        assertThat(json.readTree(created.getContentAsString()).get("version").asInt()).isEqualTo(1);
        assertThat(served).hasSize(1);
        assertThat(served.get(0).get("targetUrl").asText()).isEqualTo("https://example.com/winter");
    }

    @Test
    @DisplayName("AC-121 a user and a moderator cannot reach the admin endpoints")
    void onlyAdminMayAdminister() throws Exception {
        User plain = register("plain", null);
        User moderator = register("moderator", "MODERATOR");
        Instant now = Instant.now();

        assertThat(create(plain.token(), bannerBody("HOME_HERO", now, now.plus(1, ChronoUnit.DAYS)))
                .getStatus()).isEqualTo(403);
        MockHttpServletResponse moderatorCall = create(moderator.token(),
                bannerBody("HOME_HERO", now, now.plus(1, ChronoUnit.DAYS)));
        assertThat(moderatorCall.getStatus()).isEqualTo(403);
        assertThat(json.readTree(moderatorCall.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_FORBIDDEN");
    }

    @Test
    @DisplayName("AC-122 an inactive banner is served only once an admin activates it")
    void activeFlagControlsServing() throws Exception {
        User admin = register("admin", "ADMIN");
        Instant now = Instant.now();
        Map<String, Object> body = bannerBody("CATALOG_SIDE", now.minus(1, ChronoUnit.HOURS),
                now.plus(1, ChronoUnit.DAYS));
        body.put("active", false);

        MockHttpServletResponse created = create(admin.token(), body);
        assertThat(created.getStatus()).isEqualTo(201);
        JsonNode view = json.readTree(created.getContentAsString());
        assertThat(view.get("active").asBoolean()).isFalse();
        assertThat(served("CATALOG_SIDE")).isEmpty();

        body.put("active", true);
        body.put("version", view.get("version").asInt());
        MockHttpServletResponse updated = mvc.perform(put("/api/v1/admin/banners/" + view.get("id").asText())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.token())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body))).andReturn().getResponse();

        assertThat(updated.getStatus()).isEqualTo(200);
        assertThat(json.readTree(updated.getContentAsString()).get("active").asBoolean()).isTrue();
        assertThat(served("CATALOG_SIDE")).hasSize(1);
    }

    @Test
    @DisplayName("AC-122 future, expired and duplicate banners are not served")
    void onlyOneCurrentBannerPerSlot() throws Exception {
        User admin = register("admin", "ADMIN");
        Instant now = Instant.now();

        create(admin.token(), bannerBody("HOME_HERO", now.plus(1, ChronoUnit.DAYS), now.plus(2, ChronoUnit.DAYS)));
        create(admin.token(), bannerBody("HOME_HERO", now.minus(3, ChronoUnit.DAYS), now.minus(1, ChronoUnit.DAYS)));
        assertThat(served("HOME_HERO")).isEmpty();

        create(admin.token(), bannerBody("HOME_HERO", now.minus(1, ChronoUnit.HOURS), now.plus(1, ChronoUnit.DAYS)));
        create(admin.token(), bannerBody("HOME_HERO", now.minus(2, ChronoUnit.HOURS), now.plus(2, ChronoUnit.DAYS)));

        assertThat(served("HOME_HERO")).hasSize(1);
    }

    @Test
    @DisplayName("AC-123 an impression and a click each add one for the day")
    void countersAccumulate() throws Exception {
        User admin = register("admin", "ADMIN");
        Instant now = Instant.now();
        UUID id = json.readTree(create(admin.token(),
                bannerBody("CATALOG_SIDE", now.minus(1, ChronoUnit.HOURS), now.plus(1, ChronoUnit.DAYS)))
                .getContentAsString()).get("id").asText().transform(UUID::fromString);

        MockHttpServletResponse impression = mvc.perform(post("/api/v1/banners/" + id + "/impression")
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andReturn().getResponse();
        MockHttpServletResponse click = mvc.perform(get("/api/v1/banners/" + id + "/click"))
                .andReturn().getResponse();

        assertThat(impression.getStatus()).isEqualTo(204);
        assertThat(click.getStatus()).isEqualTo(302);
        assertThat(click.getHeader("Location")).isEqualTo("https://example.com/winter");
        assertThat(jdbc.queryForObject("select impressions from banner_daily_stat where banner_id = ?",
                Integer.class, id)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select clicks from banner_daily_stat where banner_id = ?",
                Integer.class, id)).isEqualTo(1);
    }

    @Test
    @DisplayName("AC-124 an insecure target or a short alt text is refused")
    void validationRefusesUnsafeBanners() throws Exception {
        User admin = register("admin", "ADMIN");
        Instant now = Instant.now();
        Map<String, Object> insecure = bannerBody("HOME_HERO", now, now.plus(1, ChronoUnit.DAYS));
        insecure.put("targetUrl", "http://example.com/winter");
        Map<String, Object> shortAlt = bannerBody("HOME_HERO", now, now.plus(1, ChronoUnit.DAYS));
        shortAlt.put("altText", "Sale");

        assertThat(create(admin.token(), insecure).getStatus()).isEqualTo(400);
        assertThat(create(admin.token(), shortAlt).getStatus()).isEqualTo(400);
        assertThat(jdbc.queryForObject("select count(*) from banner", Long.class)).isZero();
    }

    @Test
    @DisplayName("AC-125 a soft-deleted banner leaves the slot but keeps its statistics")
    void softDeleteKeepsStatistics() throws Exception {
        User admin = register("admin", "ADMIN");
        Instant now = Instant.now();
        UUID id = json.readTree(create(admin.token(),
                bannerBody("LISTING_DETAIL", now.minus(1, ChronoUnit.HOURS), now.plus(1, ChronoUnit.DAYS)))
                .getContentAsString()).get("id").asText().transform(UUID::fromString);
        mvc.perform(post("/api/v1/banners/" + id + "/impression")).andReturn();

        MockHttpServletResponse deleted = mvc.perform(delete("/api/v1/admin/banners/" + id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.token())).andReturn().getResponse();
        JsonNode stats = json.readTree(mvc.perform(get("/api/v1/admin/banners/" + id + "/stats")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.token()))
                .andReturn().getResponse().getContentAsString());

        assertThat(deleted.getStatus()).isEqualTo(204);
        assertThat(served("LISTING_DETAIL")).isEmpty();
        assertThat(stats).hasSize(1);
        assertThat(stats.get(0).get("impressions").asInt()).isEqualTo(1);
    }
}
