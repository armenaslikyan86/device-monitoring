package dev.monitoring;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RuleApiTest extends ApiTestSupport {
    @Test
    void onlyMatchingEnabledRulesForTheSendingDeviceRun() {
        Sensor first = register();
        Sensor second = register();
        String high = createRule(first, HOT);
        createRule(first, HOT.replace("true", "false"));
        createRule(first, HOT.replace("temperature", "humidity"));
        createRule(second, HOT);
        assertThat(get(first.rules()).size()).isEqualTo(3);

        measure(first, "temperature", "88", 0);
        measure(first, "humidity", "45", 0);
        var alerts = get(first.alerts());
        assertThat(alerts.size()).isOne();
        assertThat(alerts.get(0).get("ruleId").asString()).isEqualTo(high);
        assertThat(alerts.get(0).get("status").asString()).isEqualTo("OPEN");
        assertThat(get(second.alerts()).size()).isZero();
        assertThat(get(second.path() + "/metrics").size()).isZero();

        String wrongDevice = second.rules() + "/" + high;
        request("GET", wrongDevice, OPERATOR, null, 404);
        request("PUT", wrongDevice, OPERATOR, HOT, 404);
        request("DELETE", wrongDevice, OPERATOR, null, 404);
    }

    @Test
    void editingAndDeletingRulesPreservesTheOriginalAlert() {
        Sensor sensor = register();
        String id = createRule(sensor, HOT);
        String path = sensor.rules() + "/" + id;
        measure(sensor, "temperature", "87.3", 0);
        String critical = HOT.replace("HIGH", "CRITICAL").replace("80.0", "85.0");
        request("PUT", path, OPERATOR, critical, 200);
        assertThat(get(path).get("severity").asString()).isEqualTo("CRITICAL");
        measure(sensor, "temperature", "90", 1);
        measure(sensor, "temperature", "84", 2);
        measure(sensor, "temperature", "91", 3);
        request("DELETE", path, OPERATOR, null, 204);
        request("GET", path, OPERATOR, null, 404);
        assertThat(get(sensor.rules()).size()).isZero();
        measure(sensor, "temperature", "92", 4);

        var history = get(sensor.alerts() + "&status=CLOSED");
        assertThat(history.size()).isEqualTo(2);
        assertThat(history.get(0).get("severity").asString()).isEqualTo("CRITICAL");
        assertThat(history.get(1).get("severity").asString()).isEqualTo("HIGH");
        assertThat(history.get(1).get("triggerValue").asDouble()).isEqualTo(87.3);
        assertThat(history.get(1).get("ruleId").asString()).isEqualTo(id);
        assertThat(get(sensor.alerts() + "&status=OPEN").size()).isZero();
    }

    @Test
    void disablingOrRetargetingARuleClosesItsAlert() {
        Sensor sensor = register();
        String path = sensor.rules() + "/" + createRule(sensor, HOT);
        measure(sensor, "temperature", "90", 0);
        request("PUT", path, OPERATOR, HOT.replace("true", "false"), 200);
        measure(sensor, "temperature", "90", 1);
        assertThat(get(sensor.alerts() + "&status=OPEN").size()).isZero();
        request("PUT", path, OPERATOR, HOT, 200);
        measure(sensor, "temperature", "90", 2);
        request("PUT", path, OPERATOR, HOT.replace("temperature", "humidity"), 200);
        assertThat(get(sensor.alerts() + "&status=CLOSED").size()).isEqualTo(2);
        measure(sensor, "humidity", "90", 3);
        assertThat(get(sensor.alerts() + "&status=OPEN").size()).isOne();
    }
}
