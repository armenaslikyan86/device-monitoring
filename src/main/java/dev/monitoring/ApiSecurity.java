package dev.monitoring;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DefaultOAuth2AuthenticatedPrincipal;
import org.springframework.security.oauth2.server.resource.introspection.BadOpaqueTokenException;
import org.springframework.security.oauth2.server.resource.introspection.OpaqueTokenIntrospector;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
class ApiSecurity {
    private static final SecureRandom RANDOM = new SecureRandom();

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
    OpaqueTokenIntrospector tokens(JdbcClient db, @Value("${OPERATOR_TOKEN:}") String operatorToken) {
        if (!operatorToken.matches("[A-Za-z0-9_-]{32,128}")) {
            throw new IllegalStateException("Set OPERATOR_TOKEN to a random 32–128 character URL-safe token");
        }
        byte[] operatorHash = hash(operatorToken);
        return token -> {
            byte[] digest = hash(token);
            if (MessageDigest.isEqual(digest, operatorHash)) {
                return principal("operator", "OPERATOR");
            }
            UUID deviceId = db.sql("select id from devices where token_hash = ?")
                    .param(digest).query(UUID.class).optional()
                    .orElseThrow(() -> new BadOpaqueTokenException("Invalid token"));
            return principal(deviceId.toString(), "DEVICE");
        };
    }

    private static DefaultOAuth2AuthenticatedPrincipal principal(String name, String authority) {
        return new DefaultOAuth2AuthenticatedPrincipal(name, Map.of("sub", name),
                List.of(new SimpleGrantedAuthority(authority)));
    }

    static String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static byte[] hash(String token) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
