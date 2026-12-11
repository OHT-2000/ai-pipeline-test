package com.marketplace.trading;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.marketplace.platform.AbstractIntegrationTest;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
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

/** FR-710 / RULE-106: thirty bids a minute per user, exercised here with a limit of two. */
@Tag("feature-007")
@AutoConfigureMockMvc
@TestPropertySource(properties = {"app.rate-limit.enabled=true", "app.rate-limit.bids-per-minute=2",
        "app.rate-limit.auth-per-minute=100", "app.auction.scheduler-enabled=false"})
class BidRateLimitTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("AC-070 the third bid in a minute is rate limited with Retry-After")
    void thirdBidInAMinuteIsLimited() throws Exception {
        Registered seller = register("seller");
        String bidderToken = register("bidder").token();
        UUID category = jdbc.queryForObject("select id from category where slug = 'cameras'", UUID.class);
        UUID listing = UUID.randomUUID();
        jdbc.update("""
                insert into listing (id, seller_id, category_id, title, description, condition, sale_mode, status,
                    auction_start_minor, auction_increment_minor, auction_currency, auction_ends_at, published_at)
                values (?, ?, ?, 'Rate limited camera', 'A working rangefinder in good condition',
                        'GOOD', 'AUCTION', 'ACTIVE', 1000, 100, 'EUR', ?, now())
                """, listing, seller.id(), category, Timestamp.from(Instant.now().plusSeconds(3600)));

        MockHttpServletResponse first = bid(bidderToken, listing, 1000L, "rl-1");
        assertThat(first.getStatus()).as(first.getContentAsString()).isEqualTo(201);
        MockHttpServletResponse second = bid(bidderToken, listing, 1100L, "rl-2");
        assertThat(second.getStatus()).as(second.getContentAsString()).isEqualTo(201);
        assertThat(jdbc.queryForObject("select count(*) from bid where listing_id = ? and status = 'ACTIVE'",
                Long.class, listing)).isEqualTo(1L);
        assertThat(jdbc.queryForObject("select count(*) from bid where listing_id = ? and status = 'OUTBID'",
                Long.class, listing)).isEqualTo(1L);

        MockHttpServletResponse limited = bid(bidderToken, listing, 1200L, "rl-3");

        assertThat(limited.getStatus()).isEqualTo(429);
        assertThat(limited.getHeader("Retry-After")).isEqualTo("60");
        assertThat(json.readTree(limited.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_RATE_LIMITED");
    }

    private MockHttpServletResponse bid(String token, UUID listing, long amount, String key) throws Exception {
        return mvc.perform(post("/api/v1/listings/" + listing + "/bids")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(
                                Map.of("amount", Map.of("amountMinor", amount, "currency", "EUR")))))
                .andReturn().getResponse();
    }

    private record Registered(UUID id, String token) {
    }

    private Registered register(String prefix) throws Exception {
        String email = "trader-" + prefix + "-" + UUID.randomUUID() + "@example.com";
        MockHttpServletResponse response = mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", "CorrectHorse1!",
                                "displayName", "Trader", "acceptedTerms", true, "acceptedPrivacy", true,
                                "termsVersion", "2026-01", "privacyVersion", "2026-01"))))
                .andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(201);
        UUID id = jdbc.queryForObject("select id from app_user where email = ?", UUID.class, email);
        String token = json.readTree(response.getContentAsString()).get("accessToken").asText();
        return new Registered(id, token);
    }
}
