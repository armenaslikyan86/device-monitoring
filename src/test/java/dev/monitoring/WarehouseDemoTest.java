package dev.monitoring;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class WarehouseDemoTest extends ApiTestSupport {
    @Test
    void warehouseTemperatureRecovers() {
        Sensor sensor = register();
        var device = get(sensor.path());
        assertThat(device.get("status").asString()).isEqualTo("ACTIVE");
        System.out.printf("Registered %s in %s%n", device.get("name").asString(), device.get("location").asString());

        String ruleId = createRule(sensor, HOT);
        var rule = get(sensor.rules() + "/" + ruleId);
        System.out.printf("Watching %s > %.1f (%s)%n", rule.get("metricName").asString(),
                rule.get("threshold").asDouble(), rule.get("severity").asString());

        measure(sensor, "temperature", "87.3", 0);
        var open = get(sensor.alerts() + "&status=OPEN");
        assertThat(open.size()).isOne();
        var alert = open.get(0);
        assertThat(alert.get("deviceId").asString()).isEqualTo(sensor.id());
        assertThat(alert.get("ruleId").asString()).isEqualTo(ruleId);
        assertThat(alert.get("metricName").asString()).isEqualTo("temperature");
        assertThat(alert.get("triggerValue").asDouble()).isEqualTo(87.3);
        assertThat(alert.get("severity").asString()).isEqualTo("HIGH");
        assertThat(alert.get("status").asString()).isEqualTo("OPEN");
        assertThat(alert.get("openedAt").asString()).isEqualTo("2026-03-20T10:15:00Z");
        assertThat(alert.get("closedAt").isNull()).isTrue();
        System.out.printf("87.3 -> OPEN    %s at %s%n", alert.get("id").asString(), alert.get("openedAt").asString());

        measure(sensor, "temperature", "75.0", 30);
        assertThat(get(sensor.alerts() + "&status=OPEN").size()).isZero();
        var closed = get(sensor.alerts() + "&status=CLOSED");
        assertThat(closed.size()).isOne();
        var recovered = closed.get(0);
        assertThat(recovered.get("id")).isEqualTo(alert.get("id"));
        assertThat(recovered.get("status").asString()).isEqualTo("CLOSED");
        assertThat(recovered.get("closedAt").asString()).isEqualTo("2026-03-20T10:15:30Z");
        assertThat(recovered.get("triggerValue")).isEqualTo(alert.get("triggerValue"));
        System.out.printf("75.0 -> CLOSED  %s at %s%n", recovered.get("id").asString(), recovered.get("closedAt").asString());
    }
}
