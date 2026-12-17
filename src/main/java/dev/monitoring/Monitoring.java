package dev.monitoring;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class Monitoring {
    @Schema(example = """
            {"metricName":"temperature","value":87.3,"timestamp":"2026-03-20T10:15:00Z"}
            """)
    record Metric(@NotBlank @Size(max = 80) String metricName,
                  @NotNull @Digits(integer = 18, fraction = 9) BigDecimal value,
                  @NotNull @PastOrPresent Instant timestamp) {}

    enum Status { OPEN, CLOSED }

    record Alert(UUID id, UUID deviceId, UUID ruleId, String metricName, BigDecimal triggerValue,
                 Rules.Severity severity, Instant openedAt, Instant closedAt, Status status) {}

    private static final String READINGS = """
            select metric_name, reading as "value", measured_at as "timestamp"
            from metrics where device_id = ?
            """;
    private final JdbcClient db;
    private final Devices devices;
    private final Rules rules;

    Monitoring(JdbcClient db, Devices devices, Rules rules) {
        this.db = db;
        this.devices = devices;
        this.rules = rules;
    }

    @Transactional
    void record(UUID deviceId, Metric metric) {
        if (devices.lock(deviceId) == Devices.Status.INACTIVE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Device is inactive");
        }
        if (isDuplicateOrRejectStale(deviceId, metric)) {
            return;
        }
        db.sql("insert into metrics (device_id, metric_name, reading, measured_at) values (?, ?, ?, ?)")
                .params(deviceId, metric.metricName(), metric.value(), metric.timestamp()).update();
        for (Rules.Rule rule : rules.watching(deviceId, metric.metricName())) {
            evaluate(rule, metric);
        }
    }

    private boolean isDuplicateOrRejectStale(UUID deviceId, Metric metric) {
        var latest = db.sql(READINGS + " and metric_name = ? order by measured_at desc limit 1")
                .params(deviceId, metric.metricName()).query(Metric.class).optional();
        if (latest.isEmpty() || metric.timestamp().isAfter(latest.get().timestamp())) {
            return false;
        }
        Metric previous = latest.get();
        if (metric.timestamp().equals(previous.timestamp()) && metric.value().compareTo(previous.value()) == 0) {
            return true;
        }
        throw new ResponseStatusException(HttpStatus.CONFLICT, "Reading is older than or conflicts with the latest one");
    }

    private void evaluate(Rules.Rule rule, Metric metric) {
        if (rule.operator().matches(metric.value(), rule.threshold())) {
            db.sql("""
                    insert into alerts (id, rule_id, metric_name, trigger_value, severity, opened_at)
                    select ?, ?, ?, ?, ?, ?
                    where not exists (select 1 from alerts where open_rule_id = ?)
                    """).params(UUID.randomUUID(), rule.id(), metric.metricName(), metric.value(),
                    rule.severity().name(), metric.timestamp(), rule.id()).update();
        } else {
            db.sql("update alerts set closed_at = ? where open_rule_id = ?")
                    .params(metric.timestamp(), rule.id()).update();
        }
    }

    List<Metric> metrics(UUID deviceId, int limit, int offset) {
        return db.sql(READINGS + " order by measured_at desc, metric_name limit ? offset ?")
                .params(deviceId, limit, offset).query(Metric.class).list();
    }

    List<Alert> alerts(UUID deviceId, Status status, int limit, int offset) {
        return db.sql("""
                with history as (
                    select a.id, r.device_id, a.rule_id, a.metric_name, a.trigger_value, a.severity,
                           a.opened_at, a.closed_at,
                           case when a.closed_at is null then 'OPEN' else 'CLOSED' end as status
                    from alerts a join rules r on r.id = a.rule_id
                )
                select * from history
                where (:device is null or device_id = :device) and (:status is null or status = :status)
                order by opened_at desc, id limit :limit offset :offset
                """).param("device", deviceId).param("status", status == null ? null : status.name())
                .param("limit", limit).param("offset", offset).query(Alert.class).list();
    }
}
