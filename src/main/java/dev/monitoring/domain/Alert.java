package dev.monitoring.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record Alert(UUID id, UUID deviceId, UUID ruleId, String metricName, BigDecimal triggerValue,
                    Severity severity, Instant openedAt, Instant closedAt) {
    public enum Status { OPEN, CLOSED }

    public static Alert open(AlertRule rule, Metric metric) {
        return new Alert(UUID.randomUUID(), rule.deviceId(), rule.id(), rule.metricName(),
                metric.value(), rule.severity(), metric.timestamp(), null);
    }

    public Status status() {
        return closedAt == null ? Status.OPEN : Status.CLOSED;
    }
}
