package dev.monitoring;

import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class MonitoringApiTest extends ApiTestSupport {
    @ParameterizedTest
    @CsvSource({
            "GREATER_THAN, 80, 80.000000001, 80",
            "LESS_THAN,    80, 79.999999999, 80",
            "EQUALS,       81, 80.00,        79.999999999"
    })
    void comparesExactDecimalsAndReopensOnlyAfterRecovery(String operator, String normal,
                                                          String breach, String recovery) {
        Sensor sensor = register();
        createRule(sensor, HOT.replace("GREATER_THAN", operator));
        measure(sensor, "temperature", normal, 0);
        assertThat(get(sensor.alerts()).size()).isZero();
        measure(sensor, "temperature", breach, 1);
        measure(sensor, "temperature", breach, 2);
        var first = get(sensor.alerts());
        assertThat(first.size()).isOne();
        assertThat(first.get(0).get("openedAt").asString()).isEqualTo("2026-03-20T10:15:01Z");
        measure(sensor, "temperature", recovery, 3);
        measure(sensor, "temperature", normal, 4);
        measure(sensor, "temperature", breach, 5);
        var history = get(sensor.alerts());
        assertThat(history.size()).isEqualTo(2);
        assertThat(history.get(0).get("status").asString()).isEqualTo("OPEN");
        assertThat(history.get(0).get("id")).isNotEqualTo(first.get(0).get("id"));
        assertThat(history.get(1).get("closedAt").asString()).isEqualTo("2026-03-20T10:15:03Z");
    }

    @Test
    void oneReadingCanOpenSeveralAlertsAndResolveOnlyOne() {
        Sensor sensor = register();
        String high = createRule(sensor, HOT);
        createRule(sensor, HOT.replace("80.0", "90").replace("HIGH", "CRITICAL"));
        measure(sensor, "temperature", "95", 0);
        assertThat(get(sensor.alerts() + "&status=OPEN").size()).isEqualTo(2);
        measure(sensor, "temperature", "85", 1);
        var remaining = get(sensor.alerts() + "&status=OPEN");
        assertThat(remaining.size()).isOne();
        assertThat(remaining.get(0).get("ruleId").asString()).isEqualTo(high);
        assertThat(remaining.get(0).get("triggerValue").asDouble()).isEqualTo(95);
        assertThat(get(sensor.alerts() + "&status=CLOSED").size()).isOne();
    }

    @Test
    void batteryLevelCanCrossBothLowAndMediumSeverityRules() {
        Sensor sensor = register();
        createRule(sensor, """
                {"metricName":"battery_level","operator":"LESS_THAN","threshold":10,"severity":"MEDIUM","enabled":true}
                """);
        createRule(sensor, """
                {"metricName":"battery_level","operator":"EQUALS","threshold":10,"severity":"LOW","enabled":true}
                """);
        measure(sensor, "battery_level", "10", 0);
        measure(sensor, "battery_level", "9", 1);

        var history = get(sensor.alerts());
        assertThat(history.size()).isEqualTo(2);
        assertThat(history.get(0).get("severity").asString()).isEqualTo("MEDIUM");
        assertThat(history.get(0).get("status").asString()).isEqualTo("OPEN");
        assertThat(history.get(1).get("severity").asString()).isEqualTo("LOW");
        assertThat(history.get(1).get("status").asString()).isEqualTo("CLOSED");
    }

    @Test
    void retriesAreIdempotentAndOldReadingsCannotUndoRecovery() {
        Sensor sensor = register();
        createRule(sensor, HOT);
        measure(sensor, "temperature", "90", 1);
        measure(sensor, "temperature", "90.0", 1);
        measure(sensor, "temperature", "75", 3);
        request("POST", "/metrics", sensor.token(), reading("temperature", "92", 2), 409);
        request("POST", "/metrics", sensor.token(), reading("temperature", "92", 3), 409);
        measure(sensor, "humidity", "65", 0);
        var metrics = get(sensor.path() + "/metrics");
        assertThat(metrics.size()).isEqualTo(3);
        assertThat(metrics.get(0).get("value").asDouble()).isEqualTo(75);
        assertThat(metrics.get(0).get("timestamp").asString()).isEqualTo("2026-03-20T10:15:03Z");
        assertThat(metrics.get(2).get("metricName").asString()).isEqualTo("humidity");
        assertThat(get(sensor.alerts() + "&status=OPEN").size()).isZero();
        assertThat(get(sensor.alerts() + "&status=CLOSED").size()).isOne();
    }

    @Test
    void acceptsSmallClockSkewAndKeepsTheOriginalTimestampOnRetry() {
        Sensor sensor = register();
        createRule(sensor, HOT);
        Instant timestamp = Instant.now().plusSeconds(20);
        String body = """
                {"metricName":"temperature","value":87.3,"timestamp":"%s"}
                """;

        request("POST", "/metrics", sensor.token(), body.formatted(timestamp), 204);
        request("POST", "/metrics", sensor.token(), body.formatted(timestamp), 204);
        request("POST", "/metrics", sensor.token(), body.formatted(timestamp.plusSeconds(120)), 400);

        var readings = get(sensor.path() + "/metrics");
        assertThat(readings.size()).isOne();
        assertThat(Instant.parse(readings.get(0).get("timestamp").asString())).isEqualTo(timestamp);
        request("POST", sensor.path() + "/deactivate", OPERATOR, null, 204);
        var history = get(sensor.alerts() + "&status=CLOSED");
        assertThat(history.size()).isOne();
        assertThat(Instant.parse(history.get(0).get("openedAt").asString())).isEqualTo(timestamp);
        assertThat(Instant.parse(history.get(0).get("closedAt").asString())).isAfterOrEqualTo(timestamp);
    }

    @Test
    void simultaneousDeliveriesCreateOneReadingAndOneAlert() throws Exception {
        Sensor sensor = register();
        createRule(sensor, HOT);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var deliveries = IntStream.range(0, 8).mapToObj(index -> executor.submit(() -> {
                start.await();
                measure(sensor, "temperature", "87.3", 0);
                return null;
            })).toList();
            start.countDown();
            for (var delivery : deliveries) {
                delivery.get(10, TimeUnit.SECONDS);
            }
        }
        assertThat(get(sensor.path() + "/metrics").size()).isOne();
        assertThat(get(sensor.alerts() + "&status=OPEN").size()).isOne();
    }
}
