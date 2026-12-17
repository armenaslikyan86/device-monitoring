package dev.monitoring.dto;

import java.math.BigDecimal;
import java.util.UUID;

import dev.monitoring.domain.AlertRule;
import dev.monitoring.domain.Operator;
import dev.monitoring.domain.Severity;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "Rule")
public record RuleResponse(UUID id, UUID deviceId, String metricName, Operator operator,
                           BigDecimal threshold, Severity severity, boolean enabled) {
    public static RuleResponse from(AlertRule rule) {
        return new RuleResponse(rule.id(), rule.deviceId(), rule.metricName(), rule.operator(),
                rule.threshold(), rule.severity(), rule.enabled());
    }
}
