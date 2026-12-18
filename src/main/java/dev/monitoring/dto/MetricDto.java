package dev.monitoring.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import dev.monitoring.domain.Metric;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(name = "Metric", example = """
        {"metricName":"temperature","value":87.3,"timestamp":"2026-03-20T10:15:00Z"}
        """)
public record MetricDto(
        @NotBlank @Size(max = 80) String metricName,
        @NotNull @Digits(integer = 18, fraction = 9) BigDecimal value,
        @Schema(description = "Device time, at most " + Metric.MAX_CLOCK_SKEW_SECONDS + " seconds ahead of server time.")
        @NotNull Instant timestamp) {

    public Metric toMetric(UUID deviceId) {
        return new Metric(deviceId, metricName, value, timestamp);
    }

    public static MetricDto from(Metric metric) {
        return new MetricDto(metric.metricName(), metric.value(), metric.timestamp());
    }
}
