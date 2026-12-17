package dev.monitoring.dto;

import java.math.BigDecimal;
import java.util.UUID;

import dev.monitoring.domain.AlertRule;
import dev.monitoring.domain.Operator;
import dev.monitoring.domain.Severity;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(name = "Definition", example = """
        {"metricName":"temperature","operator":"GREATER_THAN","threshold":80.0,"severity":"HIGH","enabled":true}
        """)
public record RuleRequest(
        @NotBlank @Size(max = 80) String metricName,
        @NotNull Operator operator,
        @NotNull @Digits(integer = 18, fraction = 9) BigDecimal threshold,
        @NotNull Severity severity,
        @NotNull Boolean enabled) {

    public AlertRule toRule(UUID deviceId, UUID ruleId) {
        return new AlertRule(ruleId, deviceId, metricName, operator, threshold, severity, enabled);
    }
}
