package dev.monitoring.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record Metric(UUID deviceId, String metricName, BigDecimal value, Instant timestamp) {
    public static final int MAX_CLOCK_SKEW_SECONDS = 30;

    public boolean isTooFarAheadOf(Instant serverTime) {
        return timestamp.isAfter(serverTime.plusSeconds(MAX_CLOCK_SKEW_SECONDS));
    }

    public boolean isRetryOf(Metric previous) {
        return deviceId.equals(previous.deviceId())
                && metricName.equals(previous.metricName())
                && timestamp.equals(previous.timestamp())
                && value.compareTo(previous.value()) == 0;
    }
}
