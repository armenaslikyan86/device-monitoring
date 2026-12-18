package dev.monitoring;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DeviceApiTest extends ApiTestSupport {
    @Test
    void readsAndReplacesDeviceDetailsWithoutExposingCredentials() {
        Sensor sensor = register();
        var original = get(sensor.path());
        assertThat(original.at("/attributes/serialNumber").asString()).isEqualTo("SN-00123");
        assertThat(original.has("deviceToken")).isFalse();
        assertThat(original.has("tokenHash")).isFalse();
        assertThat(get("/devices?limit=200").toString()).contains(sensor.id()).doesNotContain(sensor.token());

        var updated = request("PUT", sensor.path(), OPERATOR, """
                {"name":"Room B","type":"CONTROLLER","location":"Floor 2",
                 "attributes":{"channels":8,"calibrated":true}}
                """, 200);
        assertThat(get(sensor.path())).isEqualTo(updated);
        assertThat(updated.get("id").asString()).isEqualTo(sensor.id());
        assertThat(updated.get("type").asString()).isEqualTo("CONTROLLER");
        assertThat(updated.get("name").asString()).isEqualTo("Room B");
        assertThat(updated.get("location").asString()).isEqualTo("Floor 2");
        assertThat(updated.at("/attributes/channels").asInt()).isEqualTo(8);
        assertThat(updated.at("/attributes/calibrated").asBoolean()).isTrue();
        assertThat(updated.get("attributes").has("vendor")).isFalse();
        measure(sensor, "temperature", "76", 0);
    }

    @Test
    void attributesAreOptionalAndMissingDevicesReturnNotFound() {
        var response = request("POST", "/devices", OPERATOR, """
                {"name":"Router","type":"GATEWAY","location":"Server Room"}
                """, 201);
        assertThat(response.at("/device/attributes").isObject()).isTrue();
        assertThat(response.at("/device/attributes").size()).isZero();
        String missing = "/devices/" + UUID.randomUUID();
        request("GET", missing, OPERATOR, null, 404);
        request("PUT", missing, OPERATOR, WAREHOUSE, 404);
        request("POST", missing + "/rules", OPERATOR, HOT, 404);
        request("POST", missing + "/deactivate", OPERATOR, null, 404);
    }

    @Test
    void nestedListsDistinguishMissingDevicesFromEmptyPages() {
        String missing = "/devices/" + UUID.randomUUID();
        request("GET", missing + "/rules", OPERATOR, null, 404);
        request("GET", missing + "/metrics", OPERATOR, null, 404);

        Sensor sensor = register();
        assertThat(get(sensor.rules()).size()).isZero();
        assertThat(get(sensor.path() + "/metrics").size()).isZero();

        createRule(sensor, HOT);
        measure(sensor, "temperature", "75", 0);
        assertThat(get(sensor.rules() + "?offset=1").size()).isZero();
        assertThat(get(sensor.path() + "/metrics?offset=1").size()).isZero();
    }

    @Test
    void deactivationClosesOpenAlertsAndStopsIngestion() {
        Sensor sensor = register();
        createRule(sensor, HOT);
        measure(sensor, "temperature", "90", 0);
        request("POST", sensor.path() + "/deactivate", OPERATOR, null, 204);
        request("POST", sensor.path() + "/deactivate", OPERATOR, null, 204);
        assertThat(get(sensor.path()).get("status").asString()).isEqualTo("INACTIVE");
        request("POST", "/metrics", sensor.token(), reading("temperature", "91", 1), 409);
        assertThat(get(sensor.path() + "/metrics").size()).isOne();
        assertThat(get(sensor.alerts() + "&status=CLOSED").size()).isOne();
    }

    @Test
    void requiresCredentialsAndSeparatesDeviceAndOperatorPermissions() {
        Sensor sensor = register();
        request("GET", "/devices", null, null, 401);
        request("GET", "/devices", "invalid", null, 401);
        request("GET", "/alerts", sensor.token(), null, 403);
        request("POST", sensor.rules(), sensor.token(), HOT, 403);
        request("POST", "/metrics", OPERATOR, reading("temperature", "80", 0), 403);
        request("POST", "/metrics", null, reading("temperature", "80", 0), 401);
        request("POST", "/metrics", sensor.token(), """
                {"deviceId":"%s","metricName":"temperature","value":82,"timestamp":"2026-03-20T10:15:00Z"}
                """.formatted(register().id()), 400);
        assertThat(get(sensor.path() + "/metrics").size()).isZero();
    }

    @Test
    void oversizedAttributesLeaveStoredDetailsIntact() {
        Sensor sensor = register();
        var before = get(sensor.path());
        String invalid = WAREHOUSE.replace("Acme", "x".repeat(8180));

        request("PUT", sensor.path(), OPERATOR, invalid, 400);

        assertThat(get(sensor.path())).isEqualTo(before);
    }

    @Test
    void invalidInputIsRejectedBeforeWriting() {
        Sensor sensor = register();
        request("POST", "/devices", OPERATOR, WAREHOUSE.replace("Building 3", " "), 400);
        request("GET", "/devices?limit=201", OPERATOR, null, 400);
        request("POST", sensor.rules(), OPERATOR, HOT.replace("HIGH", "INVALID"), 400);
        request("POST", sensor.rules(), OPERATOR, HOT.replace("\"GREATER_THAN\"", "0"), 400);
        request("POST", sensor.rules(), OPERATOR, HOT.replace("true", "null"), 400);
        request("POST", sensor.rules(), OPERATOR, HOT.replace("80.0", "0.0000000001"), 400);
        request("POST", "/metrics", sensor.token(), reading(" ", "83", 0), 400);
        request("POST", "/metrics", sensor.token(), reading("temperature", "null", 0), 400);
        request("POST", "/metrics", sensor.token(), reading("temperature", "83", 0).replace("2026", "2999"), 400);
        request("POST", "/metrics", sensor.token(), "{}", 400);
        assertThat(get(sensor.rules()).size()).isZero();
        assertThat(get(sensor.path() + "/metrics").size()).isZero();
    }
}
