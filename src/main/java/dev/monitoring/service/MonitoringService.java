package dev.monitoring.service;

import java.util.List;
import java.util.UUID;

import dev.monitoring.domain.Alert;
import dev.monitoring.domain.AlertRule;
import dev.monitoring.domain.Device;
import dev.monitoring.domain.Metric;
import dev.monitoring.exception.ReadingConflictException;
import dev.monitoring.repository.AlertRepository;
import dev.monitoring.repository.MetricRepository;
import dev.monitoring.repository.RuleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MonitoringService {
    private final DeviceService devices;
    private final MetricRepository metrics;
    private final RuleRepository rules;
    private final AlertRepository alerts;

    public MonitoringService(DeviceService devices, MetricRepository metrics,
                             RuleRepository rules, AlertRepository alerts) {
        this.devices = devices;
        this.metrics = metrics;
        this.rules = rules;
        this.alerts = alerts;
    }

    @Transactional
    public void record(Metric metric) {
        if (devices.lockStatus(metric.deviceId()) == Device.Status.INACTIVE) {
            throw new ReadingConflictException("Device is inactive");
        }

        var latest = metrics.findLatest(metric.deviceId(), metric.metricName());
        if (latest.isPresent()) {
            Metric previous = latest.get();
            if (metric.isRetryOf(previous)) {
                return;
            }
            if (!metric.timestamp().isAfter(previous.timestamp())) {
                throw new ReadingConflictException("Reading is older than or conflicts with the latest one");
            }
        }

        metrics.insert(metric);
        for (AlertRule rule : rules.findEnabled(metric.deviceId(), metric.metricName())) {
            if (rule.isViolatedBy(metric.value())) {
                alerts.openIfAbsent(Alert.open(rule, metric));
            } else {
                alerts.closeOnRecovery(rule.id(), metric.timestamp());
            }
        }
    }

    public List<Metric> metrics(UUID deviceId, int limit, int offset) {
        return metrics.findByDevice(deviceId, limit, offset);
    }

    public List<Alert> alerts(UUID deviceId, Alert.Status status, int limit, int offset) {
        return alerts.findAll(deviceId, status, limit, offset);
    }
}
