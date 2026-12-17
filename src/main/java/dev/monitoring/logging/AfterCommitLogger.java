package dev.monitoring.logging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

public final class AfterCommitLogger {
    private static final Logger LOG = LoggerFactory.getLogger(AfterCommitLogger.class);

    private AfterCommitLogger() {}

    public static void info(String template, Object... arguments) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                LOG.info(template, arguments);
            }
        });
    }
}
