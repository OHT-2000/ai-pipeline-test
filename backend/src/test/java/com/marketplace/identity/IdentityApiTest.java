package com.marketplace.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.marketplace.identity.application.Mailer;
import com.marketplace.platform.AbstractIntegrationTest;
import jakarta.servlet.http.Cookie;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockCookie;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@Tag("feature-003")
@AutoConfigureMockMvc
@Import(IdentityApiTest.MailCapture.class)
@TestPropertySource(properties = "app.rate-limit.enabled=false")
class IdentityApiTest extends AbstractIntegrationTest {

    private static final String COOKIE = "marketplace_refresh";
    private static final String VALID_PASSWORD = "CorrectHorse9!";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private RecordingMailer mailer;

    @Test
    @DisplayName("AC-020 registration stores an Argon2id hash and an ACTIVE account")
    void registrationCreatesActiveAccountWithArgon2Hash() throws Exception {
        String email = uniqueEmail();

        MockHttpServletResponse response = register(email, VALID_PASSWORD);

        assertThat(response.getStatus()).isEqualTo(201);
        JsonNode body = json.readTree(response.getContentAsString());
        assertThat(body.at("/user/status").asText()).isEqualTo("ACTIVE");
        assertThat(body.at("/user/roles").toString()).contains("USER");
        assertThat(body.get("accessToken").asText()).isNotBlank();

        Map<String, Object> row = jdbc.queryForMap(
                "select password_hash, status from app_user where email = ?", email);
        String hash = (String) row.get("password_hash");
        assertThat(hash).startsWith("$argon2id$").doesNotContain(VALID_PASSWORD);
        assertThat(row.get("status")).isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("AC-021 an existing email in different case returns 409 and creates no second account")
    void duplicateEmailInDifferentCaseIsRejected() throws Exception {
        String email = uniqueEmail();
        assertThat(register(email, VALID_PASSWORD).getStatus()).isEqualTo(201);

        MockHttpServletResponse duplicate = register(email.toUpperCase(), VALID_PASSWORD);

        assertThat(duplicate.getStatus()).isEqualTo(409);
        assertThat(json.readTree(duplicate.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_EMAIL_TAKEN");
        assertThat(count("select count(*) from app_user where email = ?", email)).isEqualTo(1);
    }

    @Test
    @DisplayName("AC-022 a weak password returns 400 MARKETPLACE_WEAK_PASSWORD and creates no account")
    void weakPasswordIsRejected() throws Exception {
        String email = uniqueEmail();

        MockHttpServletResponse response = register(email, "Short1!");

        assertThat(response.getStatus()).isEqualTo(400);
        JsonNode body = json.readTree(response.getContentAsString());
        assertThat(body.get("code").asText()).isEqualTo("MARKETPLACE_WEAK_PASSWORD");
        assertThat(body.at("/errors/0/field").asText()).isEqualTo("password");
        assertThat(count("select count(*) from app_user where email = ?", email)).isZero();
    }

    @Test
    @DisplayName("AC-023 login returns a 15 minute token and a hardened refresh cookie")
    void loginIssuesShortLivedTokenAndHardenedCookie() throws Exception {
        String email = uniqueEmail();
        assertThat(register(email, VALID_PASSWORD).getStatus()).isEqualTo(201);

        MockHttpServletResponse response = login(email, VALID_PASSWORD);

        assertThat(response.getStatus()).isEqualTo(200);
        JsonNode body = json.readTree(response.getContentAsString());
        assertThat(body.get("expiresInSeconds").asLong()).isEqualTo(900);

        JsonNode claims = jwtPayload(body.get("accessToken").asText());
        assertThat(claims.get("exp").asLong() - claims.get("iat").asLong()).isEqualTo(900);

        MockCookie cookie = MockCookie.parse(response.getHeader(HttpHeaders.SET_COOKIE));
        assertThat(cookie.getName()).isEqualTo(COOKIE);
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.getSecure()).isTrue();
        assertThat(cookie.getSameSite()).isEqualTo("Lax");
        assertThat(cookie.getPath()).isEqualTo("/api/v1/auth");
        assertThat(cookie.getMaxAge()).isEqualTo(1209600);
    }

    @Test
    @DisplayName("AC-024 five failures lock the account even when the next password is correct")
    void fiveFailuresLockTheAccount() throws Exception {
        String email = uniqueEmail();
        assertThat(register(email, VALID_PASSWORD).getStatus()).isEqualTo(201);

        for (int attempt = 0; attempt < 5; attempt++) {
            assertThat(login(email, "WrongPassword9!").getStatus()).isEqualTo(401);
        }

        MockHttpServletResponse locked = login(email, VALID_PASSWORD);

        assertThat(locked.getStatus()).isEqualTo(423);
        assertThat(json.readTree(locked.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_ACCOUNT_LOCKED");
    }

    @Test
    @DisplayName("AC-025 replaying a consumed refresh token revokes the whole family")
    void refreshRotationDetectsReuse() throws Exception {
        String email = uniqueEmail();
        String first = refreshCookie(register(email, VALID_PASSWORD));

        MvcResult rotated = mvc.perform(post("/api/v1/auth/refresh").cookie(new Cookie(COOKIE, first)))
                .andReturn();
        assertThat(rotated.getResponse().getStatus()).isEqualTo(200);
        String second = refreshCookie(rotated);

        MockHttpServletResponse replay = mvc.perform(post("/api/v1/auth/refresh").cookie(new Cookie(COOKIE, first)))
                .andReturn().getResponse();
        assertThat(replay.getStatus()).isEqualTo(401);
        assertThat(json.readTree(replay.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_INVALID_REFRESH_TOKEN");

        MockHttpServletResponse afterFamilyRevocation = mvc
                .perform(post("/api/v1/auth/refresh").cookie(new Cookie(COOKIE, second)))
                .andReturn().getResponse();
        assertThat(afterFamilyRevocation.getStatus()).isEqualTo(401);
    }

    @Test
    @DisplayName("AC-026 logout returns 204 and the token can no longer be refreshed")
    void logoutRevokesTheFamily() throws Exception {
        String email = uniqueEmail();
        String cookie = refreshCookie(register(email, VALID_PASSWORD));

        MockHttpServletResponse logout = mvc.perform(post("/api/v1/auth/logout").cookie(new Cookie(COOKIE, cookie)))
                .andReturn().getResponse();
        assertThat(logout.getStatus()).isEqualTo(204);

        MockHttpServletResponse refresh = mvc.perform(post("/api/v1/auth/refresh").cookie(new Cookie(COOKIE, cookie)))
                .andReturn().getResponse();
        assertThat(refresh.getStatus()).isEqualTo(401);
    }

    @Test
    @DisplayName("AC-027 reset acknowledgement is identical and a confirmed reset revokes sessions")
    void passwordResetIsIndistinguishableAndRevokesSessions() throws Exception {
        String email = uniqueEmail();
        String oldCookie = refreshCookie(register(email, VALID_PASSWORD));

        MockHttpServletResponse unknown = requestReset("nobody-" + UUID.randomUUID() + "@example.com");
        MockHttpServletResponse known = requestReset(email);
        assertThat(unknown.getStatus()).isEqualTo(202);
        assertThat(known.getStatus()).isEqualTo(202);
        assertThat(unknown.getContentAsString()).isEqualTo(known.getContentAsString());

        String token = mailer.lastToken();
        assertThat(token).isNotBlank();

        String newPassword = "BrandNewPass7#";
        MockHttpServletResponse confirm = mvc.perform(post("/api/v1/auth/password-reset/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("token", token, "newPassword", newPassword))))
                .andReturn().getResponse();
        assertThat(confirm.getStatus()).isEqualTo(204);

        assertThat(mvc.perform(post("/api/v1/auth/refresh").cookie(new Cookie(COOKIE, oldCookie)))
                .andReturn().getResponse().getStatus()).isEqualTo(401);
        assertThat(login(email, newPassword).getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("AC-028 contact sharing is consented, audited and reversible")
    void contactSharingIsConsentedAndAudited() throws Exception {
        String email = uniqueEmail();
        MockHttpServletResponse registration = register(email, VALID_PASSWORD);
        String accessToken = json.readTree(registration.getContentAsString()).get("accessToken").asText();
        UUID userId = UUID.fromString(json.readTree(registration.getContentAsString()).at("/user/id").asText());

        MockHttpServletResponse enabled = patchMe(accessToken,
                Map.of("contactSharingEnabled", true, "phone", "+4915112345678"));
        assertThat(enabled.getStatus()).isEqualTo(200);
        assertThat(json.readTree(enabled.getContentAsString()).get("contactSharingEnabled").asBoolean()).isTrue();

        assertThat(count("""
                select count(*) from consent_record
                where user_id = ? and consent_type = 'CONTACT_SHARING' and revoked_at is null
                """, userId)).isEqualTo(1);
        assertThat(count("""
                select count(*) from audit_log where target_id = ? and action = 'CONTACT_SHARING_ENABLED'
                """, userId)).isEqualTo(1);

        MockHttpServletResponse profile = mvc.perform(get("/api/v1/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andReturn().getResponse();
        assertThat(profile.getStatus()).isEqualTo(200);
        assertThat(profile.getContentAsString()).contains("CONTACT_SHARING").contains("+4915112345678");

        MockHttpServletResponse disabled = patchMe(accessToken, Map.of("contactSharingEnabled", false));
        assertThat(disabled.getStatus()).isEqualTo(200);
        assertThat(json.readTree(disabled.getContentAsString()).get("contactSharingEnabled").asBoolean()).isFalse();
        assertThat(count("""
                select count(*) from consent_record
                where user_id = ? and consent_type = 'CONTACT_SHARING' and revoked_at is null
                """, userId)).isZero();
        assertThat(count("""
                select count(*) from audit_log where target_id = ? and action = 'CONTACT_SHARING_DISABLED'
                """, userId)).isEqualTo(1);
    }

    @Test
    @DisplayName("profile endpoints reject anonymous callers")
    void profileRequiresAuthentication() throws Exception {
        MockHttpServletResponse response = mvc.perform(get("/api/v1/me")).andReturn().getResponse();

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(json.readTree(response.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_UNAUTHENTICATED");
    }

    private MockHttpServletResponse register(String email, String password) throws Exception {
        return mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "email", email,
                                "password", password,
                                "displayName", "Ada Lovelace",
                                "acceptedTerms", true,
                                "acceptedPrivacy", true,
                                "marketingOptIn", false,
                                "termsVersion", "2026-01",
                                "privacyVersion", "2026-01"))))
                .andReturn().getResponse();
    }

    private MockHttpServletResponse login(String email, String password) throws Exception {
        return mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "password", password))))
                .andReturn().getResponse();
    }

    private MockHttpServletResponse requestReset(String email) throws Exception {
        return mvc.perform(post("/api/v1/auth/password-reset/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email))))
                .andReturn().getResponse();
    }

    private MockHttpServletResponse patchMe(String accessToken, Map<String, Object> body) throws Exception {
        return mvc.perform(patch("/api/v1/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andReturn().getResponse();
    }

    private String refreshCookie(MvcResult result) {
        return refreshCookie(result.getResponse());
    }

    private String refreshCookie(MockHttpServletResponse response) {
        Cookie cookie = response.getCookie(COOKIE);
        assertThat(cookie).as("refresh cookie").isNotNull();
        return cookie.getValue();
    }

    private JsonNode jwtPayload(String token) throws Exception {
        String payload = token.split("\\.")[1];
        return json.readTree(Base64.getUrlDecoder().decode(payload));
    }

    private int count(String sql, Object argument) {
        Integer value = jdbc.queryForObject(sql, Integer.class, argument);
        return value == null ? 0 : value;
    }

    private String json(Object value) throws Exception {
        return json.writeValueAsString(value);
    }

    private static String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@example.com";
    }

    @TestConfiguration
    static class MailCapture {

        @Bean
        @Primary
        RecordingMailer recordingMailer() {
            return new RecordingMailer();
        }
    }

    static class RecordingMailer implements Mailer {

        private final List<String> tokens = Collections.synchronizedList(new ArrayList<>());

        @Override
        public void sendPasswordReset(String email, String rawToken) {
            tokens.add(rawToken);
        }

        String lastToken() {
            return tokens.isEmpty() ? null : tokens.get(tokens.size() - 1);
        }
    }
}
