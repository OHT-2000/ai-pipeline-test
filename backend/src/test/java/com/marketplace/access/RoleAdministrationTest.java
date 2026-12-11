package com.marketplace.access;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.marketplace.platform.AbstractIntegrationTest;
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

@Tag("feature-004")
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.rate-limit.enabled=false")
class RoleAdministrationTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "CorrectHorse9!";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("AC-030 a new user holds only USER and is refused the admin listing")
    void newUserCannotListUsers() throws Exception {
        Account user = register();

        MockHttpServletResponse profile = mvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION,
                "Bearer " + user.token())).andReturn().getResponse();
        assertThat(json.readTree(profile.getContentAsString()).at("/user/roles").toString())
                .contains("USER").doesNotContain("ADMIN");

        MockHttpServletResponse denied = listUsers(user.token());
        assertThat(denied.getStatus()).isEqualTo(403);
        assertThat(json.readTree(denied.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_FORBIDDEN");
    }

    @Test
    @DisplayName("AC-031 a granted role takes effect without a new login")
    void grantTakesEffectImmediately() throws Exception {
        Account admin = register();
        grantRoleRow(admin.id(), "ADMIN");
        Account target = register();

        assertThat(listUsers(target.token()).getStatus()).isEqualTo(403);

        MockHttpServletResponse granted = mvc.perform(post("/api/v1/admin/users/" + target.id() + "/roles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("role", "ADMIN"))))
                .andReturn().getResponse();
        assertThat(granted.getStatus()).isEqualTo(200);
        assertThat(granted.getContentAsString()).contains("ADMIN");

        assertThat(listUsers(target.token()).getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("AC-032 a moderator cannot grant roles and nothing is written")
    void moderatorCannotGrantRoles() throws Exception {
        Account moderator = register();
        grantRoleRow(moderator.id(), "MODERATOR");
        Account target = register();

        MockHttpServletResponse denied = mvc.perform(post("/api/v1/admin/users/" + target.id() + "/roles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + moderator.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("role", "ADMIN"))))
                .andReturn().getResponse();

        assertThat(denied.getStatus()).isEqualTo(403);
        assertThat(roleRows(target.id())).isEmpty();
        assertThat(auditRows("ROLE_GRANTED", moderator.id(), target.id())).isZero();
    }

    @Test
    @DisplayName("AC-033 an admin cannot revoke their own admin role")
    void adminCannotRevokeOwnRole() throws Exception {
        Account admin = register();
        grantRoleRow(admin.id(), "ADMIN");

        MockHttpServletResponse denied = mvc.perform(delete("/api/v1/admin/users/" + admin.id() + "/roles/ADMIN")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.token()))
                .andReturn().getResponse();

        assertThat(denied.getStatus()).isEqualTo(403);
        assertThat(json.readTree(denied.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_SELF_ROLE_CHANGE");
        assertThat(roleRows(admin.id())).containsExactly("ADMIN");
    }

    @Test
    @DisplayName("AC-034 revoking the last active admin is refused")
    void lastAdminCannotBeDemoted() throws Exception {
        Account actor = register();
        grantRoleRow(actor.id(), "ADMIN");
        Account target = register();
        grantRoleRow(target.id(), "ADMIN");

        // Warm the actor's role cache, then remove the row behind its back: the actor still acts as an
        // admin for this request while only one active admin (the target) remains.
        assertThat(listUsers(actor.token()).getStatus()).isEqualTo(200);
        jdbc.update("delete from user_role where user_id = ? and role = 'ADMIN'", actor.id());

        MockHttpServletResponse denied = mvc.perform(delete("/api/v1/admin/users/" + target.id() + "/roles/ADMIN")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + actor.token()))
                .andReturn().getResponse();

        assertThat(denied.getStatus()).isEqualTo(409);
        assertThat(json.readTree(denied.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_LAST_ADMIN");
        assertThat(roleRows(target.id())).containsExactly("ADMIN");
    }

    @Test
    @DisplayName("AC-035 each grant and revoke writes exactly one immutable audit row")
    void roleChangesAreAuditedOnce() throws Exception {
        Account admin = register();
        grantRoleRow(admin.id(), "ADMIN");
        Account target = register();

        assertThat(mvc.perform(post("/api/v1/admin/users/" + target.id() + "/roles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("role", "MODERATOR"))))
                .andReturn().getResponse().getStatus()).isEqualTo(200);
        assertThat(mvc.perform(post("/api/v1/admin/users/" + target.id() + "/roles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("role", "MODERATOR"))))
                .andReturn().getResponse().getStatus()).isEqualTo(200);
        assertThat(auditRows("ROLE_GRANTED", admin.id(), target.id())).isEqualTo(1);

        assertThat(mvc.perform(delete("/api/v1/admin/users/" + target.id() + "/roles/MODERATOR")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin.token()))
                .andReturn().getResponse().getStatus()).isEqualTo(200);
        assertThat(auditRows("ROLE_REVOKED", admin.id(), target.id())).isEqualTo(1);

        assertThatThrownBy(() -> jdbc.update("update audit_log set action = 'TAMPERED'"))
                .hasMessageContaining("append-only");
    }

    private MockHttpServletResponse listUsers(String token) throws Exception {
        return mvc.perform(get("/api/v1/admin/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andReturn().getResponse();
    }

    private Account register() throws Exception {
        String email = "user-" + UUID.randomUUID() + "@example.com";
        MockHttpServletResponse response = mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "password", PASSWORD, "displayName", "Role Tester",
                                "acceptedTerms", true, "acceptedPrivacy", true,
                                "termsVersion", "2026-01", "privacyVersion", "2026-01"))))
                .andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(201);
        JsonNode body = json.readTree(response.getContentAsString());
        return new Account(UUID.fromString(body.at("/user/id").asText()), body.get("accessToken").asText());
    }

    private void grantRoleRow(UUID userId, String role) {
        jdbc.update("insert into user_role (user_id, role) values (?, ?) on conflict do nothing", userId, role);
    }

    private java.util.List<String> roleRows(UUID userId) {
        return jdbc.queryForList("select role from user_role where user_id = ? order by role", String.class, userId);
    }

    private int auditRows(String action, UUID actor, UUID target) {
        Integer count = jdbc.queryForObject("""
                select count(*) from audit_log where action = ? and actor_id = ? and target_id = ?
                """, Integer.class, action, actor, target);
        return count == null ? 0 : count;
    }

    private String json(Object value) throws Exception {
        return json.writeValueAsString(value);
    }

    private record Account(UUID id, String token) {
    }
}
