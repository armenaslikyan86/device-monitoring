package dev.monitoring.config;

import java.security.MessageDigest;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import dev.monitoring.repository.DeviceRepository;
import dev.monitoring.security.BearerTokens;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DefaultOAuth2AuthenticatedPrincipal;
import org.springframework.security.oauth2.server.resource.introspection.BadOpaqueTokenException;
import org.springframework.security.oauth2.server.resource.introspection.OpaqueTokenIntrospector;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
class ApiSecurity {
    @Bean
    SecurityFilterChain api(HttpSecurity http, OpaqueTokenIntrospector tokens) throws Exception {
        return http
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/swagger-ui.html", "/swagger-ui/**",
                                "/v3/api-docs", "/v3/api-docs/swagger-config").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/metrics").hasAuthority("DEVICE")
                        .anyRequest().hasAuthority("OPERATOR"))
                .oauth2ResourceServer(server -> server.opaqueToken(opaque -> opaque.introspector(tokens)))
                .build();
    }

    @Bean
    OpaqueTokenIntrospector tokens(DeviceRepository devices, @Value("${OPERATOR_TOKEN:}") String operatorToken) {
        if (!operatorToken.matches("[A-Za-z0-9_-]{32,128}")) {
            throw new IllegalStateException("Set OPERATOR_TOKEN to a random 32–128 character URL-safe token");
        }
        byte[] operatorHash = BearerTokens.hash(operatorToken);
        return token -> {
            byte[] digest = BearerTokens.hash(token);
            if (MessageDigest.isEqual(digest, operatorHash)) {
                return principal("operator", "OPERATOR");
            }
            UUID deviceId = devices.findIdByTokenHash(digest)
                    .orElseThrow(() -> new BadOpaqueTokenException("Invalid token"));
            return principal(deviceId.toString(), "DEVICE");
        };
    }

    private static DefaultOAuth2AuthenticatedPrincipal principal(String name, String authority) {
        return new DefaultOAuth2AuthenticatedPrincipal(name, Map.of("sub", name),
                List.of(new SimpleGrantedAuthority(authority)));
    }
}
