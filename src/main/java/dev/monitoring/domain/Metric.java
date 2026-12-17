package dev.monitoring.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record Metric(UUID deviceId, String metricName, BigDecimal value, Instant timestamp) {
    public boolean isRetryOf(Metric previous) {
        return deviceId.equals(previous.deviceId())
                && metricName.equals(previous.metricName())
                && timestamp.equals(previous.timestamp())
                && value.compareTo(previous.value()) == 0;
    }
}
