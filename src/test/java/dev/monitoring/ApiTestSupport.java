package dev.monitoring;

import java.util.UUID;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(classes = MonitoringApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:monitoring",
        "spring.main.banner-mode=off",
        "logging.level.root=ERROR"
})
abstract class ApiTestSupport {
    static final String OPERATOR = UUID.randomUUID().toString();
    static final String WAREHOUSE = """
            {"name":"Warehouse-A Temp Sensor","type":"SENSOR","location":"Building 3",
             "attributes":{"vendor":"Acme","serialNumber":"SN-00123"}}
            """;
    static final String HOT = """
            {"metricName":"temperature","operator":"GREATER_THAN","threshold":80.0,"severity":"HIGH","enabled":true}
            """;

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry properties) {
        properties.add("OPERATOR_TOKEN", () -> OPERATOR);
    }

    @LocalServerPort
    private int port;
    private final RestClient client = RestClient.create();

    record Sensor(String id, String token) {
        String path() {
            return "/devices/" + id;
        }

        String rules() {
            return path() + "/rules";
        }

        String alerts() {
            return "/alerts?deviceId=" + id;
        }
    }

    Sensor register() {
        var response = request("POST", "/devices", OPERATOR, WAREHOUSE, 201);
        return new Sensor(response.at("/device/id").asString(), response.get("deviceToken").asString());
    }

    JsonNode get(String path) {
        return request("GET", path, OPERATOR, null, 200);
    }

    String createRule(Sensor sensor, String definition) {
        return request("POST", sensor.rules(), OPERATOR, definition, 201).get("id").asString();
    }

    void measure(Sensor sensor, String name, String value, int second) {
        request("POST", "/metrics", sensor.token(), reading(name, value, second), 204);
    }

    String reading(String name, String value, int second) {
        return """
                {"metricName":"%s","value":%s,"timestamp":"2026-03-20T10:15:%02dZ"}
                """.formatted(name, value, second);
    }

    JsonNode request(String method, String path, String token, String body, int expected) {
        var request = client.method(HttpMethod.valueOf(method)).uri("http://127.0.0.1:" + port + "/api" + path);
        if (token != null) {
            request.headers(headers -> headers.setBearerAuth(token));
        }
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).body(body);
        }
        return request.exchange((sent, response) -> {
            assertThat(response.getStatusCode().value()).as("%s %s", method, path).isEqualTo(expected);
            return expected == 200 || expected == 201 ? response.bodyTo(JsonNode.class) : null;
        });
    }
}
