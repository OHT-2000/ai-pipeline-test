package com.marketplace.telemetry;

import static org.assertj.core.api.Assertions.assertThat;

import com.marketplace.platform.AbstractIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestPropertySource;

/** AC-134: the scrape and health endpoints answer over real HTTP, not just inside MockMvc. */
@Tag("feature-012")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {"app.rate-limit.enabled=false", "app.auction.scheduler-enabled=false",
        "app.orders.scheduler-enabled=false"})
class ActuatorEndpointTest extends AbstractIntegrationTest {

    @Autowired
    private TestRestTemplate http;

    @Test
    @DisplayName("AC-134 prometheus exposes HTTP timings and health reveals no credentials")
    void actuatorEndpoints() {
        ResponseEntity<String> health = http.getForEntity("/actuator/health", String.class);
        ResponseEntity<String> prometheus = http.getForEntity("/actuator/prometheus", String.class);

        assertThat(health.getStatusCode().value()).isEqualTo(200);
        assertThat(health.getBody().toLowerCase()).doesNotContain("password");
        assertThat(prometheus.getStatusCode().value()).as("prometheus status").isEqualTo(200);
        assertThat(prometheus.getBody()).contains("http_server_requests_seconds");
    }
}
