package dev.monitoring.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MetricTest {
    @Test
    void acceptsExactlyThirtySecondsOfClockSkew() {
        Instant now = Instant.parse("2026-03-20T10:15:00Z");
        Metric reading = new Metric(UUID.randomUUID(), "temperature", BigDecimal.TEN, now.plusSeconds(30));

        assertThat(reading.isTooFarAheadOf(now)).isFalse();
        assertThat(reading.isTooFarAheadOf(now.minusNanos(1))).isTrue();
    }

    @Test
    void retryRequiresTheSameSenderNameInstantAndNumericValue() {
        UUID deviceId = UUID.randomUUID();
        Instant time = Instant.parse("2026-03-20T10:15:00Z");
        BigDecimal value = new BigDecimal("87.3");
        Metric original = new Metric(deviceId, "temperature", value, time);

        assertThat(new Metric(deviceId, "temperature", new BigDecimal("87.30"), time).isRetryOf(original)).isTrue();
        assertThat(new Metric(deviceId, "temperature", value, time.plusNanos(1)).isRetryOf(original)).isFalse();
        assertThat(new Metric(deviceId, "temperature", BigDecimal.TEN, time).isRetryOf(original)).isFalse();
        assertThat(new Metric(deviceId, "humidity", value, time).isRetryOf(original)).isFalse();
        assertThat(new Metric(UUID.randomUUID(), "temperature", value, time).isRetryOf(original)).isFalse();
    }
}
