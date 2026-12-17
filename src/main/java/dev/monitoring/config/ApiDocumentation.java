package dev.monitoring.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.servers.Server;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.context.annotation.Configuration;

@Configuration
@OpenAPIDefinition(
        info = @Info(title = "Device monitoring and alerts", version = "1.0",
                description = "Authorize as operator, register a device and create a rule. "
                        + "Authorize as device with the returned deviceToken to send readings. "
                        + "Use the operator token for all other requests."),
        servers = @Server(url = "/"),
        security = @SecurityRequirement(name = "operator"),
        tags = {@Tag(name = "Devices"), @Tag(name = "Alert rules"), @Tag(name = "Metrics"), @Tag(name = "Alerts")})
@SecurityScheme(name = "operator", type = SecuritySchemeType.HTTP, scheme = "bearer",
        description = "Paste OPERATOR_TOKEN without the Bearer prefix.")
@SecurityScheme(name = "device", type = SecuritySchemeType.HTTP, scheme = "bearer",
        description = "Paste deviceToken from registration without the Bearer prefix. Only for POST /api/metrics.")
class ApiDocumentation {
}
