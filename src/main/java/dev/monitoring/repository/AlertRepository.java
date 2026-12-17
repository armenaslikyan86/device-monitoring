package dev.monitoring.repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import dev.monitoring.domain.Alert;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class AlertRepository {
    private final JdbcClient db;

    public AlertRepository(JdbcClient db) {
        this.db = db;
    }

    public void openIfAbsent(Alert alert) {
        db.sql("""
                insert into alerts (id, rule_id, metric_name, trigger_value, severity, opened_at)
                select ?, ?, ?, ?, ?, ?
                where not exists (select 1 from alerts where open_rule_id = ?)
                """)
                .params(alert.id(), alert.ruleId(), alert.metricName(), alert.triggerValue(),
                        alert.severity().name(), alert.openedAt(), alert.ruleId())
                .update();
    }

    public void closeOnRecovery(UUID ruleId, Instant measuredAt) {
        db.sql("update alerts set closed_at = ? where open_rule_id = ?")
                .params(measuredAt, ruleId).update();
    }

    public void closeForRule(UUID ruleId) {
        db.sql("update alerts set closed_at = greatest(current_timestamp, opened_at) where open_rule_id = ?")
                .param(ruleId).update();
    }

    public void closeForDevice(UUID deviceId) {
        db.sql("""
                update alerts set closed_at = greatest(current_timestamp, opened_at)
                where open_rule_id in (select id from rules where device_id = ?)
                """).param(deviceId).update();
    }

    public List<Alert> findAll(UUID deviceId, Alert.Status status, int limit, int offset) {
        return db.sql("""
                select a.id, r.device_id, a.rule_id, a.metric_name, a.trigger_value, a.severity,
                       a.opened_at, a.closed_at
                from alerts a join rules r on r.id = a.rule_id
                where (:device is null or r.device_id = :device)
                  and (:status is null or (:status = 'OPEN' and a.closed_at is null)
                                       or (:status = 'CLOSED' and a.closed_at is not null))
                order by a.opened_at desc, a.id limit :limit offset :offset
                """)
                .param("device", deviceId).param("status", status == null ? null : status.name())
                .param("limit", limit).param("offset", offset)
                .query(Alert.class).list();
    }
}
