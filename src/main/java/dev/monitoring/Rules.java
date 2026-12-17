package dev.monitoring;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class Rules {
    enum Severity { LOW, MEDIUM, HIGH, CRITICAL }

    enum Operator {
        GREATER_THAN, LESS_THAN, EQUALS;

        boolean matches(BigDecimal value, BigDecimal threshold) {
            int comparison = value.compareTo(threshold);
            return switch (this) {
                case GREATER_THAN -> comparison > 0;
                case LESS_THAN -> comparison < 0;
                case EQUALS -> comparison == 0;
            };
        }
    }

    @Schema(example = """
            {"metricName":"temperature","operator":"GREATER_THAN","threshold":80.0,"severity":"HIGH","enabled":true}
            """)
    record Definition(@NotBlank @Size(max = 80) String metricName,
                      @NotNull Operator operator,
                      @NotNull @Digits(integer = 18, fraction = 9) BigDecimal threshold,
                      @NotNull Severity severity,
                      @NotNull Boolean enabled) {}

    record Rule(UUID id, UUID deviceId, String metricName, Operator operator, BigDecimal threshold,
                Severity severity, boolean enabled) {}

    private static final String SELECT = """
            select id, device_id, metric_name, operator, threshold, severity, enabled
            from rules where device_id = ? and not deleted
            """;
    private final JdbcClient db;
    private final Devices devices;

    Rules(JdbcClient db, Devices devices) {
        this.db = db;
        this.devices = devices;
    }

    @Transactional
    Rule create(UUID deviceId, Definition rule) {
        devices.lock(deviceId);
        UUID id = UUID.randomUUID();
        db.sql("""
                insert into rules (id, device_id, metric_name, operator, threshold, severity, enabled)
                values (?, ?, ?, ?, ?, ?, ?)
                """).params(id, deviceId, rule.metricName(), rule.operator().name(), rule.threshold(),
                rule.severity().name(), rule.enabled()).update();
        return get(deviceId, id);
    }

    Rule get(UUID deviceId, UUID id) {
        return db.sql(SELECT + " and id = ?").params(deviceId, id).query(Rule.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Rule not found"));
    }

    List<Rule> list(UUID deviceId, int limit, int offset) {
        return db.sql(SELECT + " order by metric_name, id limit ? offset ?")
                .params(deviceId, limit, offset).query(Rule.class).list();
    }

    List<Rule> watching(UUID deviceId, String metricName) {
        return db.sql(SELECT + " and enabled and metric_name = ?")
                .params(deviceId, metricName).query(Rule.class).list();
    }

    @Transactional
    Rule update(UUID deviceId, UUID id, Definition rule) {
        devices.lock(deviceId);
        Rule current = get(deviceId, id);
        if (!rule.enabled() || !rule.metricName().equals(current.metricName())) {
            closeAlert(id);
        }
        db.sql("""
                update rules set metric_name = ?, operator = ?, threshold = ?, severity = ?, enabled = ?
                where id = ?
                """).params(rule.metricName(), rule.operator().name(), rule.threshold(),
                rule.severity().name(), rule.enabled(), id).update();
        return get(deviceId, id);
    }

    @Transactional
    void delete(UUID deviceId, UUID id) {
        devices.lock(deviceId);
        get(deviceId, id);
        closeAlert(id);
        db.sql("update rules set deleted = true, enabled = false where id = ?").param(id).update();
    }

    private void closeAlert(UUID ruleId) {
        db.sql("update alerts set closed_at = greatest(current_timestamp, opened_at) where open_rule_id = ?")
                .param(ruleId).update();
    }
}
