package com.carle7.bpmonitor.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Swagger UI for local development only: switched on by {@code SWAGGER=true} (set by dev-backend.sh, never by the
 * Docker setup). Only the documentation pages are opened up here; the API calls you try from them still need a
 * login (open Swagger through the Vite address, https://localhost:5175/bp-monitor/swagger-ui.html, so it shares
 * your session cookie), and the CSRF rule for POST/PUT/DELETE still applies (copy the XSRF-TOKEN cookie into the
 * X-XSRF-TOKEN header).
 */
@Configuration
@ConditionalOnProperty(name = "springdoc.swagger-ui.enabled", havingValue = "true")
public class SwaggerConfig {

    @Bean
    @Order(1)
    public SecurityFilterChain swaggerDocsSecurity(HttpSecurity http) throws Exception {
        http
            .securityMatcher("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs", "/v3/api-docs/**")
            .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
            .csrf(csrf -> csrf.disable());
        return http.build();
    }
}
