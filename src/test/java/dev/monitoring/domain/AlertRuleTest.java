package dev.monitoring.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class AlertRuleTest {
    private final UUID deviceId = UUID.randomUUID();
    private final UUID ruleId = UUID.randomUUID();

    @ParameterizedTest
    @CsvSource({
            "GREATER_THAN, 80.000000001, true",
            "GREATER_THAN, 80,           false",
            "LESS_THAN,    79.999999999, true",
            "LESS_THAN,    80,           false",
            "EQUALS,       80.00,        true",
            "EQUALS,       80.000000001, false"
    })
    void comparesMeasurementsWithoutRounding(Operator operator, BigDecimal value, boolean expected) {
        AlertRule rule = rule("temperature", operator, true);
        assertThat(rule.isViolatedBy(value)).isEqualTo(expected);
    }

    @Test
    void disablingOrChangingMetricEndsTheCurrentIncident() {
        AlertRule current = rule("temperature", Operator.GREATER_THAN, true);
        AlertRule disabled = rule("temperature", Operator.GREATER_THAN, false);

        assertThat(disabled.isViolatedBy(BigDecimal.valueOf(90))).isFalse();
        assertThat(current.requiresClosureOnUpdate(disabled)).isTrue();
        assertThat(current.requiresClosureOnUpdate(rule("humidity", Operator.GREATER_THAN, true))).isTrue();
        assertThat(current.requiresClosureOnUpdate(rule("temperature", Operator.EQUALS, true))).isFalse();
    }

    @Test
    void openingAnAlertCapturesTheTriggerAndMeasurementTime() {
        AlertRule rule = rule("temperature", Operator.GREATER_THAN, true);
        Metric measurement = new Metric(deviceId, "temperature", new BigDecimal("87.3"), Instant.EPOCH);

        Alert alert = Alert.open(rule, measurement);

        assertThat(alert.deviceId()).isEqualTo(deviceId);
        assertThat(alert.ruleId()).isEqualTo(ruleId);
        assertThat(alert.severity()).isEqualTo(Severity.HIGH);
        assertThat(alert.triggerValue()).isEqualByComparingTo("87.3");
        assertThat(alert.openedAt()).isEqualTo(Instant.EPOCH);
        assertThat(alert.status()).isEqualTo(Alert.Status.OPEN);
    }

    private AlertRule rule(String name, Operator operator, boolean enabled) {
        return new AlertRule(ruleId, deviceId, name, operator, BigDecimal.valueOf(80), Severity.HIGH, enabled);
    }
}
