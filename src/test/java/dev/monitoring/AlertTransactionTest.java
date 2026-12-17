package dev.monitoring;

import java.util.List;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;

import static org.assertj.core.api.Assertions.assertThat;

@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:alert_transactions")
class AlertTransactionTest extends ApiTestSupport {
    private final Logger logger = (Logger) LoggerFactory.getLogger("dev.monitoring");
    private final ListAppender<ILoggingEvent> events = new ListAppender<>();
    private Level previousLevel;
    private boolean previousAdditivity;

    @BeforeEach
    void captureApplicationLogs() {
        previousLevel = logger.getLevel();
        previousAdditivity = logger.isAdditive();
        events.start();
        logger.addAppender(events);
        logger.setLevel(Level.INFO);
        logger.setAdditive(false);
    }

    @AfterEach
    void restoreLogging() {
        logger.detachAppender(events);
        events.stop();
        logger.setLevel(previousLevel);
        logger.setAdditive(previousAdditivity);
    }

    private List<String> messages() {
        return events.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
    }

    @Test
    @Sql(statements = "create unique index fail_second_alert on alerts(opened_at, severity)")
    @Sql(statements = "drop index fail_second_alert", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void secondInsertFailureRollsBackReadingAndFirstAlert() {
        Sensor sensor = register();
        createRule(sensor, HOT);
        String second = createRule(sensor, HOT.replace("80.0", "85.0"));

        request("POST", "/metrics", sensor.token(), reading("temperature", "87.3", 10), 500);

        assertThat(get(sensor.path() + "/metrics").size()).isZero();
        assertThat(get(sensor.alerts()).size()).isZero();
        assertThat(messages()).contains("event=database_failure type=DuplicateKeyException")
                .noneMatch(message -> message.contains("event=alert_opened"));

        request("DELETE", sensor.rules() + "/" + second, OPERATOR, null, 204);
        measure(sensor, "temperature", "87.3", 10);
        assertThat(get(sensor.path() + "/metrics").size()).isOne();
        assertThat(get(sensor.alerts() + "&status=OPEN").size()).isOne();
    }

    @Test
    void deactivationReportsTheNumberOfOpenAlertsOnce() {
        Sensor sensor = register();
        createRule(sensor, HOT);
        createRule(sensor, HOT.replace("HIGH", "CRITICAL"));
        measure(sensor, "temperature", "91", 5);

        request("POST", sensor.path() + "/deactivate", OPERATOR, null, 204);
        request("POST", sensor.path() + "/deactivate", OPERATOR, null, 204);

        assertThat(messages()).filteredOn(message -> message.startsWith("event=device_deactivated"))
                .containsExactly("event=device_deactivated deviceId=" + sensor.id() + " alertsClosed=2");
    }

    @Test
    void logsOnlyCommittedTransitionsWithoutCredentialsOrPayloads() {
        Sensor sensor = register();
        String ruleId = createRule(sensor, HOT);
        measure(sensor, "temperature", "87.312345", 0);
        measure(sensor, "temperature", "87.312345", 0);
        measure(sensor, "temperature", "92", 1);
        measure(sensor, "temperature", "75", 2);
        measure(sensor, "temperature", "74", 3);

        String alertId = get(sensor.alerts()).get(0).get("id").asString();
        String ids = "deviceId=" + sensor.id() + " ruleId=" + ruleId + " alertId=" + alertId;
        assertThat(messages()).filteredOn(message -> message.startsWith("event=alert_"))
                .containsExactly("event=alert_opened " + ids + " severity=HIGH", "event=alert_closed " + ids);
        assertThat(String.join("\n", messages()))
                .doesNotContain(sensor.token(), OPERATOR, "Warehouse-A", "SN-00123", "87.312345");
    }
}
