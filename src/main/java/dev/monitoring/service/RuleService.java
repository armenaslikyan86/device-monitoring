package dev.monitoring.service;

import java.util.List;
import java.util.UUID;

import dev.monitoring.domain.AlertRule;
import dev.monitoring.exception.ResourceNotFoundException;
import dev.monitoring.logging.AfterCommitLogger;
import dev.monitoring.repository.AlertRepository;
import dev.monitoring.repository.RuleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RuleService {
    private final DeviceService devices;
    private final RuleRepository rules;
    private final AlertRepository alerts;

    public RuleService(DeviceService devices, RuleRepository rules, AlertRepository alerts) {
        this.devices = devices;
        this.rules = rules;
        this.alerts = alerts;
    }

    @Transactional
    public AlertRule create(UUID deviceId, AlertRule.Definition definition) {
        devices.lockStatus(deviceId);
        AlertRule rule = definition.toRule(deviceId, UUID.randomUUID());
        rules.insert(rule);
        AfterCommitLogger.info("event=rule_created deviceId={} ruleId={} enabled={}",
                deviceId, rule.id(), rule.enabled());
        return rule;
    }

    public AlertRule get(UUID deviceId, UUID id) {
        return rules.findById(deviceId, id).orElseThrow(RuleService::missingRule);
    }

    public List<AlertRule> list(UUID deviceId, int limit, int offset) {
        List<AlertRule> page = rules.findByDevice(deviceId, limit, offset);
        if (page.isEmpty()) {
            devices.requireExists(deviceId);
        }
        return page;
    }

    @Transactional
    public AlertRule update(UUID deviceId, UUID id, AlertRule.Definition definition) {
        devices.lockStatus(deviceId);
        AlertRule current = get(deviceId, id);
        AlertRule replacement = definition.toRule(deviceId, id);
        int closed = current.requiresClosureOnUpdate(replacement) ? alerts.closeForRule(id) : 0;
        rules.update(replacement);
        AfterCommitLogger.info("event=rule_updated deviceId={} ruleId={} enabled={} alertsClosed={}",
                deviceId, id, replacement.enabled(), closed);
        return replacement;
    }

    @Transactional
    public void delete(UUID deviceId, UUID id) {
        devices.lockStatus(deviceId);
        if (!rules.softDelete(deviceId, id)) {
            throw missingRule();
        }
        int closed = alerts.closeForRule(id);
        AfterCommitLogger.info("event=rule_deleted deviceId={} ruleId={} alertsClosed={}", deviceId, id, closed);
    }

    private static ResourceNotFoundException missingRule() {
        return new ResourceNotFoundException("Rule not found");
    }
}
