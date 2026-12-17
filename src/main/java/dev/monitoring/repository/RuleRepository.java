package dev.monitoring.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import dev.monitoring.domain.AlertRule;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class RuleRepository {
    private static final String SELECT = """
            select id, device_id, metric_name, operator, threshold, severity, enabled
            from rules where device_id = ? and not deleted
            """;
    private final JdbcClient db;

    public RuleRepository(JdbcClient db) {
        this.db = db;
    }

    public void insert(AlertRule rule) {
        db.sql("""
                insert into rules (id, device_id, metric_name, operator, threshold, severity, enabled)
                values (?, ?, ?, ?, ?, ?, ?)
                """)
                .params(rule.id(), rule.deviceId(), rule.metricName(), rule.operator().name(),
                        rule.threshold(), rule.severity().name(), rule.enabled())
                .update();
    }

    public Optional<AlertRule> findById(UUID deviceId, UUID id) {
        return db.sql(SELECT + " and id = ?").params(deviceId, id).query(AlertRule.class).optional();
    }

    public List<AlertRule> findByDevice(UUID deviceId, int limit, int offset) {
        return db.sql(SELECT + " order by metric_name, id limit ? offset ?")
                .params(deviceId, limit, offset).query(AlertRule.class).list();
    }

    public List<AlertRule> findEnabled(UUID deviceId, String metricName) {
        return db.sql(SELECT + " and enabled and metric_name = ?")
                .params(deviceId, metricName).query(AlertRule.class).list();
    }

    public void update(AlertRule rule) {
        db.sql("""
                update rules set metric_name = ?, operator = ?, threshold = ?, severity = ?, enabled = ?
                where device_id = ? and id = ? and not deleted
                """)
                .params(rule.metricName(), rule.operator().name(), rule.threshold(), rule.severity().name(),
                        rule.enabled(), rule.deviceId(), rule.id())
                .update();
    }

    public boolean softDelete(UUID deviceId, UUID id) {
        return db.sql("""
                update rules set deleted = true, enabled = false
                where device_id = ? and id = ? and not deleted
                """).params(deviceId, id).update() == 1;
    }
}
