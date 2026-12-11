package com.marketplace.selling;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.marketplace.platform.AbstractIntegrationTest;
import com.marketplace.selling.infrastructure.S3ObjectStorage;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * TEST-501…509 against PostgreSQL and an S3-compatible store. s3mock stands in for MinIO because the
 * MinIO image cannot be pulled in this environment (D-16); the application reaches both through the same
 * S3 API.
 */
@Tag("feature-005")
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.rate-limit.enabled=false")
class ListingApiTest extends AbstractIntegrationTest {

    private static final GenericContainer<?> S3 =
            new GenericContainer<>(DockerImageName.parse("adobe/s3mock:latest")).withExposedPorts(9090);

    private static final String PASSWORD = "CorrectHorse9!";
    private static final byte[] PNG = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==");

    static {
        S3.start();
    }

    @DynamicPropertySource
    static void storageProperties(DynamicPropertyRegistry registry) {
        registry.add("app.storage.endpoint", () -> "http://" + S3.getHost() + ":" + S3.getMappedPort(9090));
        registry.add("app.storage.bucket", () -> "test-media");
        registry.add("app.storage.access-key", () -> "test");
        registry.add("app.storage.secret-key", () -> "test");
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private S3ObjectStorage storage;

    @BeforeEach
    void ensureBucket() {
        storage.ensureBucket();
    }

    @Test
    @DisplayName("AC-040 a new draft is DRAFT and appears in the seller workspace")
    void createDraftIsPrivate() throws Exception {
        Seller seller = register();

        MockHttpServletResponse created = createDraft(seller.token(), 5000);

        assertThat(created.getStatus()).isEqualTo(201);
        JsonNode body = json.readTree(created.getContentAsString());
        assertThat(body.get("status").asText()).isEqualTo("DRAFT");
        assertThat(body.get("version").asInt()).isZero();

        MockHttpServletResponse mine = mvc.perform(get("/api/v1/listings/mine")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + seller.token())).andReturn().getResponse();
        assertThat(mine.getStatus()).isEqualTo(200);
        assertThat(json.readTree(mine.getContentAsString()).get("totalItems").asInt()).isEqualTo(1);
    }

    @Test
    @DisplayName("AC-042 publishing without an image returns 422 and leaves the draft alone")
    void publishWithoutImageIsRejected() throws Exception {
        Seller seller = register();
        JsonNode draft = json.readTree(createDraft(seller.token(), 5000).getContentAsString());

        MockHttpServletResponse response = publish(seller.token(), draft.get("id").asText(), 0);

        assertThat(response.getStatus()).isEqualTo(422);
        JsonNode body = json.readTree(response.getContentAsString());
        assertThat(body.get("code").asText()).isEqualTo("MARKETPLACE_LISTING_NOT_PUBLISHABLE");
        assertThat(body.at("/errors/0/field").asText()).isEqualTo("images");
        assertThat(status(draft.get("id").asText())).isEqualTo("DRAFT");
    }

    @Test
    @DisplayName("AC-041 a draft with an attached image publishes to ACTIVE")
    void publishWithImageMakesActive() throws Exception {
        Seller seller = register();
        JsonNode draft = json.readTree(createDraft(seller.token(), 5000).getContentAsString());
        String listingId = draft.get("id").asText();

        MockHttpServletResponse attached = attach(seller.token(), listingId, uploadImage(seller.token()));
        assertThat(attached.getStatus()).isEqualTo(200);
        assertThat(json.readTree(attached.getContentAsString()).at("/images/0/primary").asBoolean()).isTrue();

        MockHttpServletResponse published = publish(seller.token(), listingId, 0);

        assertThat(published.getStatus()).isEqualTo(200);
        assertThat(json.readTree(published.getContentAsString()).get("status").asText()).isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("AC-043 another seller cannot edit the listing")
    void nonOwnerIsRefused() throws Exception {
        Seller owner = register();
        Seller intruder = register();
        JsonNode draft = json.readTree(createDraft(owner.token(), 5000).getContentAsString());
        String listingId = draft.get("id").asText();

        MockHttpServletResponse update = mvc.perform(put("/api/v1/listings/" + listingId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + intruder.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(draftBody(5000, 0))))
                .andReturn().getResponse();

        assertThat(update.getStatus()).isEqualTo(403);
        assertThat(json.readTree(update.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_NOT_OWNER");
    }

    @Test
    @DisplayName("AC-044 a stale version is refused and the listing is unchanged")
    void staleVersionConflicts() throws Exception {
        Seller seller = register();
        JsonNode draft = json.readTree(createDraft(seller.token(), 5000).getContentAsString());
        String listingId = draft.get("id").asText();

        MockHttpServletResponse first = update(seller.token(), listingId, 0, "Vintage camera, revised");
        assertThat(first.getStatus()).isEqualTo(200);
        assertThat(json.readTree(first.getContentAsString()).get("version").asInt()).isEqualTo(1);

        MockHttpServletResponse stale = update(seller.token(), listingId, 0, "Vintage camera, stale");

        assertThat(stale.getStatus()).isEqualTo(409);
        assertThat(json.readTree(stale.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_VERSION_CONFLICT");
        assertThat(jdbc.queryForObject("select title from listing where id = ?", String.class,
                UUID.fromString(listingId))).isEqualTo("Vintage camera, revised");
    }

    @Test
    @DisplayName("AC-045 invalid prices and auction windows are rejected")
    void termsAreValidated() throws Exception {
        Seller seller = register();

        MockHttpServletResponse free = createDraft(seller.token(), 0);
        assertThat(free.getStatus()).isEqualTo(400);
        assertThat(json.readTree(free.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_INVALID_PRICE_TERMS");

        Map<String, Object> auction = new HashMap<>();
        auction.put("startPrice", Map.of("amountMinor", 1000, "currency", "EUR"));
        auction.put("minimumIncrement", Map.of("amountMinor", 100, "currency", "EUR"));
        auction.put("endsAt", Instant.now().plus(Duration.ofDays(31)).toString());
        MockHttpServletResponse window = createAuction(seller.token(), auction);

        assertThat(window.getStatus()).isEqualTo(400);
        assertThat(json.readTree(window.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_INVALID_AUCTION_WINDOW");
    }

    @Test
    @DisplayName("AC-046 an archived listing cannot be republished")
    void archiveEndsTheListing() throws Exception {
        Seller seller = register();
        JsonNode draft = json.readTree(createDraft(seller.token(), 5000).getContentAsString());
        String listingId = draft.get("id").asText();
        attach(seller.token(), listingId, uploadImage(seller.token()));
        publish(seller.token(), listingId, 0);

        MockHttpServletResponse archived = mvc.perform(post("/api/v1/listings/" + listingId + "/archive")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("version", 1))))
                .andReturn().getResponse();
        assertThat(archived.getStatus()).isEqualTo(200);
        assertThat(json.readTree(archived.getContentAsString()).get("status").asText()).isEqualTo("ARCHIVED");

        MockHttpServletResponse republish = publish(seller.token(), listingId, 2);
        assertThat(republish.getStatus()).isEqualTo(409);
        assertThat(json.readTree(republish.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_INVALID_STATE_TRANSITION");
    }

    @Test
    @DisplayName("AC-047 SVG and oversized uploads are rejected before any object exists")
    void uploadsAreValidated() throws Exception {
        Seller seller = register();
        int before = jdbc.queryForObject("select count(*) from media_upload", Integer.class);

        MockHttpServletResponse svg = mvc.perform(post("/api/v1/media/uploads")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("fileName", "logo.svg", "contentType", "image/svg+xml",
                                "byteSize", 1024))))
                .andReturn().getResponse();
        assertThat(svg.getStatus()).isEqualTo(400);
        assertThat(json.readTree(svg.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_UNSUPPORTED_IMAGE");

        MockHttpServletResponse huge = mvc.perform(post("/api/v1/media/uploads")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("fileName", "huge.png", "contentType", "image/png",
                                "byteSize", 6L * 1024 * 1024))))
                .andReturn().getResponse();
        assertThat(huge.getStatus()).isEqualTo(413);
        assertThat(json.readTree(huge.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_IMAGE_TOO_LARGE");
        assertThat(jdbc.queryForObject("select count(*) from media_upload", Integer.class)).isEqualTo(before);
    }

    @Test
    @DisplayName("AC-048 editing a live listing writes one revision and locks the sale terms")
    void activeListingKeepsHistory() throws Exception {
        Seller seller = register();
        JsonNode draft = json.readTree(createDraft(seller.token(), 5000).getContentAsString());
        String listingId = draft.get("id").asText();
        attach(seller.token(), listingId, uploadImage(seller.token()));
        publish(seller.token(), listingId, 0);

        MockHttpServletResponse edited = update(seller.token(), listingId, 1, "Vintage camera, updated text");
        assertThat(edited.getStatus()).isEqualTo(200);
        assertThat(jdbc.queryForObject("select count(*) from listing_revision where listing_id = ?",
                Integer.class, UUID.fromString(listingId))).isEqualTo(1);

        MockHttpServletResponse terms = mvc.perform(put("/api/v1/listings/" + listingId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(draftBody(9000, 2))))
                .andReturn().getResponse();
        assertThat(terms.getStatus()).isEqualTo(409);
        assertThat(json.readTree(terms.getContentAsString()).get("code").asText())
                .isEqualTo("MARKETPLACE_AUCTION_TERMS_LOCKED");
    }

    private String json(Object value) throws Exception {
        return json.writeValueAsString(value);
    }

    private Seller register() throws Exception {
        String email = "seller-" + UUID.randomUUID() + "@example.com";
        MockHttpServletResponse response = mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "password", PASSWORD, "displayName", "Seller",
                                "acceptedTerms", true, "acceptedPrivacy", true,
                                "termsVersion", "2026-01", "privacyVersion", "2026-01"))))
                .andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(201);
        return new Seller(json.readTree(response.getContentAsString()).get("accessToken").asText());
    }

    private UUID categoryId() {
        return jdbc.queryForObject("select id from category where slug = 'cameras'", UUID.class);
    }

    private Map<String, Object> draftBody(int amountMinor, int version) {
        Map<String, Object> body = new HashMap<>();
        body.put("title", "Vintage camera");
        body.put("description", "A fully working rangefinder camera from 1968 with its original case.");
        body.put("categoryId", categoryId().toString());
        body.put("condition", "GOOD");
        body.put("saleMode", "FIXED_PRICE");
        body.put("price", Map.of("amountMinor", amountMinor, "currency", "EUR"));
        body.put("version", version);
        return body;
    }

    private MockHttpServletResponse createDraft(String token, int amountMinor) throws Exception {
        return mvc.perform(post("/api/v1/listings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(draftBody(amountMinor, 0))))
                .andReturn().getResponse();
    }

    private MockHttpServletResponse createAuction(String token, Map<String, Object> auction) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("title", "Vintage camera");
        body.put("description", "A fully working rangefinder camera from 1968 with its original case.");
        body.put("categoryId", categoryId().toString());
        body.put("condition", "GOOD");
        body.put("saleMode", "AUCTION");
        body.put("auction", auction);
        return mvc.perform(post("/api/v1/listings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andReturn().getResponse();
    }

    private String uploadImage(String token) throws Exception {
        MockHttpServletResponse intent = mvc.perform(post("/api/v1/media/uploads")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("fileName", "photo.png", "contentType", "image/png",
                                "byteSize", PNG.length))))
                .andReturn().getResponse();
        assertThat(intent.getStatus()).isEqualTo(201);
        JsonNode body = json.readTree(intent.getContentAsString());
        assertThat(body.get("uploadUrl").asText()).contains("X-Amz-Signature");
        storage.putObject(body.get("objectKey").asText(), PNG, "image/png");

        MockHttpServletResponse completed = mvc.perform(post("/api/v1/media/"
                        + body.get("mediaId").asText() + "/complete")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andReturn().getResponse();
        assertThat(completed.getStatus()).isEqualTo(200);
        JsonNode media = json.readTree(completed.getContentAsString());
        assertThat(media.get("status").asText()).isEqualTo("READY");
        assertThat(media.get("width").asInt()).isEqualTo(1);
        return media.get("mediaId").asText();
    }

    private MockHttpServletResponse attach(String token, String listingId, String mediaId) throws Exception {
        return mvc.perform(post("/api/v1/listings/" + listingId + "/images")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("mediaId", mediaId, "primary", true))))
                .andReturn().getResponse();
    }

    private MockHttpServletResponse publish(String token, String listingId, int version) throws Exception {
        return mvc.perform(post("/api/v1/listings/" + listingId + "/publish")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("version", version))))
                .andReturn().getResponse();
    }

    private MockHttpServletResponse update(String token, String listingId, int version, String title)
            throws Exception {
        Map<String, Object> body = new HashMap<>(draftBody(5000, version));
        body.put("title", title);
        return mvc.perform(put("/api/v1/listings/" + listingId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andReturn().getResponse();
    }

    private String status(String listingId) {
        return jdbc.queryForObject("select status from listing where id = ?", String.class,
                UUID.fromString(listingId));
    }

    private record Seller(String token) {
    }
}
