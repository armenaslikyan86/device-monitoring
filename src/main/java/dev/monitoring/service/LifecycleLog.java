package dev.monitoring.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

final class LifecycleLog {
    private static final Logger LOG = LoggerFactory.getLogger(LifecycleLog.class);

    private LifecycleLog() {}

    static void afterCommit(String template, Object... arguments) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                LOG.info(template, arguments);
            }
        });
    }
}
