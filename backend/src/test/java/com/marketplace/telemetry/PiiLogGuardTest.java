package com.marketplace.telemetry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.marketplace.platform.AbstractIntegrationTest;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** AC-133: nothing that identifies a person may reach a log line, whatever the request did. */
@Tag("feature-012")
@AutoConfigureMockMvc
@TestPropertySource(properties = {"app.rate-limit.enabled=false", "app.auction.scheduler-enabled=false",
        "app.orders.scheduler-enabled=false"})
class PiiLogGuardTest extends AbstractIntegrationTest {

    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final Pattern BEARER = Pattern.compile("Bearer\\s+[A-Za-z0-9._-]{10,}");

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private JdbcTemplate jdbc;

    private ListAppender<ILoggingEvent> appender;
    private Logger root;

    @BeforeEach
    void captureLogs() {
        root = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
        appender = new ListAppender<>();
        appender.start();
        root.addAppender(appender);
        jdbc.execute("truncate table inquiry_message, inquiry_thread cascade");
        jdbc.update("delete from app_user where email like 'pii-%'");
    }

    @AfterEach
    void detach() {
        root.detachAppender(appender);
    }

    @Test
    @DisplayName("AC-133 a registration, a login and a message leave no email, token or body in the logs")
    void noPiiReachesTheLogs() throws Exception {
        String email = "pii-" + UUID.randomUUID() + "@example.com";
        String body = "Sensitive message about a private dispute";

        MockHttpServletResponse registered = mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", "CorrectHorse1!",
                                "displayName", "Pii User", "acceptedTerms", true, "acceptedPrivacy", true,
                                "termsVersion", "2026-01", "privacyVersion", "2026-01"))))
                .andReturn().getResponse();
        assertThat(registered.getStatus()).isEqualTo(201);
        String token = json.readTree(registered.getContentAsString()).get("accessToken").asText();
        mvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", "CorrectHorse1!")))).andReturn();
        UUID seller = jdbc.queryForObject("select id from app_user where email like 'pii-%' limit 1", UUID.class);
        UUID category = jdbc.queryForObject("select id from category where slug = 'cameras'", UUID.class);
        UUID listing = UUID.randomUUID();
        jdbc.update("""
                insert into listing (id, seller_id, category_id, title, description, condition, sale_mode, status,
                    price_amount_minor, price_currency, published_at)
                values (?, ?, ?, 'Pii camera', 'A working rangefinder in good condition', 'GOOD', 'FIXED_PRICE',
                    'ACTIVE', 1000, 'EUR', now())
                """, listing, seller, category);
        UUID buyer = jdbc.queryForObject("""
                insert into app_user (email, password_hash, display_name, status)
                values (?, 'x', 'Other buyer', 'ACTIVE') returning id
                """, UUID.class, "pii-other-" + UUID.randomUUID() + "@example.com");
        UUID thread = jdbc.queryForObject("""
                insert into inquiry_thread (listing_id, buyer_id, seller_id) values (?, ?, ?) returning id
                """, UUID.class, listing, buyer, seller);
        mvc.perform(post("/api/v1/inquiries/" + thread + "/messages")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("body", body)))).andReturn();

        List<String> lines = appender.list.stream().map(ILoggingEvent::getFormattedMessage).toList();

        assertThat(lines).noneMatch(line -> EMAIL.matcher(line).find());
        assertThat(lines).noneMatch(line -> BEARER.matcher(line).find());
        assertThat(lines).noneMatch(line -> line.contains(body));
    }
}
