package dev.monitoring.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import dev.monitoring.domain.Metric;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class MetricRepository {
    private static final String SELECT = """
            select device_id, metric_name, reading as "value", measured_at as "timestamp"
            from metrics where device_id = ?
            """;
    private final JdbcClient db;

    public MetricRepository(JdbcClient db) {
        this.db = db;
    }

    public Optional<Metric> findLatest(UUID deviceId, String metricName) {
        return db.sql(SELECT + " and metric_name = ? order by measured_at desc limit 1")
                .params(deviceId, metricName).query(Metric.class).optional();
    }

    public void insert(Metric metric) {
        db.sql("insert into metrics (device_id, metric_name, reading, measured_at) values (?, ?, ?, ?)")
                .params(metric.deviceId(), metric.metricName(), metric.value(), metric.timestamp()).update();
    }

    public List<Metric> findByDevice(UUID deviceId, int limit, int offset) {
        return db.sql(SELECT + " order by measured_at desc, metric_name limit ? offset ?")
                .params(deviceId, limit, offset).query(Metric.class).list();
    }
}
