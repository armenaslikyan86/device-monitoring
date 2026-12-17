package dev.monitoring.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import dev.monitoring.domain.Alert;
import dev.monitoring.domain.Severity;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "Alert")
public record AlertResponse(UUID id, UUID deviceId, UUID ruleId, String metricName, BigDecimal triggerValue,
                            Severity severity, Instant openedAt, Instant closedAt, Alert.Status status) {
    public static AlertResponse from(Alert alert) {
        return new AlertResponse(alert.id(), alert.deviceId(), alert.ruleId(), alert.metricName(),
                alert.triggerValue(), alert.severity(), alert.openedAt(), alert.closedAt(), alert.status());
    }
}
