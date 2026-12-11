package com.marketplace.platform;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.marketplace.platform.money.Money;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** AC-006: the configured application ObjectMapper is the serialization contract. */
@Tag("feature-001")
class MoneySerializationTest extends AbstractIntegrationTest {

    @Autowired
    private ObjectMapper objectMapper;

    record Sample(Money price, Instant createdAt) {
    }

    @Test
    @DisplayName("AC-006: money serializes as amountMinor plus currency")
    void money_serializesAsMinorUnitsAndCurrency() throws Exception {
        assertThat(objectMapper.writeValueAsString(Money.eur(1999)))
                .isEqualTo("{\"amountMinor\":1999,\"currency\":\"EUR\"}");
    }

    @Test
    @DisplayName("AC-006: instants serialize as UTC ISO-8601 with Z and round-trip")
    void instant_serializesAsUtcIso8601() throws Exception {
        Sample sample = new Sample(Money.eur(1999), Instant.parse("2026-12-11T09:00:00Z"));

        String json = objectMapper.writeValueAsString(sample);

        assertThat(json).contains("\"createdAt\":\"2026-12-11T09:00:00Z\"");
        assertThat(json).doesNotContain("1796979600");
        assertThat(objectMapper.readValue(json, Sample.class)).isEqualTo(sample);
    }

    @Test
    @DisplayName("AC-006: negative amounts and foreign currencies are rejected")
    void money_rejectsInvalidValues() {
        assertThatThrownBy(() -> Money.eur(-1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Money(100, "USD")).isInstanceOf(IllegalArgumentException.class);
    }
}
