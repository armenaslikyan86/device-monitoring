package dev.monitoring.domain;

import java.math.BigDecimal;
import java.util.UUID;

public record AlertRule(UUID id, UUID deviceId, String metricName, Operator operator,
                        BigDecimal threshold, Severity severity, boolean enabled) {

    public record Definition(String metricName, Operator operator, BigDecimal threshold,
                             Severity severity, boolean enabled) {
        public AlertRule toRule(UUID deviceId, UUID ruleId) {
            return new AlertRule(ruleId, deviceId, metricName, operator, threshold, severity, enabled);
        }
    }

    public boolean isViolatedBy(BigDecimal value) {
        return enabled && operator.matches(value, threshold);
    }

    public boolean requiresClosureOnUpdate(AlertRule replacement) {
        return !replacement.enabled() || !metricName.equals(replacement.metricName());
    }
}
