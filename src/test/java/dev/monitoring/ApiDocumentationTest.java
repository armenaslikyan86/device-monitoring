package dev.monitoring;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

class ApiDocumentationTest extends ApiTestSupport {
    @Test
    void swaggerExplainsWhichTokenToUseWithoutGrantingApiAccess(@LocalServerPort int port) {
        var client = RestClient.create("http://127.0.0.1:" + port);
        String ui = client.get().uri("/swagger-ui/index.html").retrieve().body(String.class);
        assertThat(ui).contains("Swagger UI");

        var spec = client.get().uri("/v3/api-docs").retrieve().body(JsonNode.class);
        assertThat(spec.at("/security/0").has("operator")).isTrue();
        assertThat(spec.at("/paths/~1api~1metrics/post/security/0").has("device")).isTrue();
        assertThat(spec.at("/components/securitySchemes/device/scheme").asString()).isEqualTo("bearer");
        assertThat(spec.at("/components/securitySchemes/operator/scheme").asString()).isEqualTo("bearer");
        assertThat(spec.toString()).doesNotContain(OPERATOR);
        request("GET", "/alerts", null, null, 401);
        request("POST", "/metrics", null, reading("temperature", "87.3", 0), 401);
    }
}
