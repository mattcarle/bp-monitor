package com.carle7.bpmonitor.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
        @DefaultValue("https://localhost:5175/bp-monitor") String baseUrl,
        @DefaultValue("Europe/London") String defaultTimeZone,
        @DefaultValue Oidc oidc,
        @DefaultValue Mail mail,
        @DefaultValue Reminders reminders,
        @DefaultValue Demo demo) {

    /** The shared identity provider (Keycloak realm). The defaults match the dev realm in carle7-auth. */
    public record Oidc(
            @DefaultValue("http://localhost:8180/realms/carle7") String issuer,
            @DefaultValue("bp-monitor") String clientId,
            @DefaultValue("dev-secret-bp-monitor") String clientSecret) {
    }

    public record Mail(
            @DefaultValue("no-reply@bp-monitor.local") String from,
            @DefaultValue("false") boolean logLinks) {
    }

    /** The shared Demo account (see the demo package): its login email, and whether its data is reset by the scheduler. */
    public record Demo(@DefaultValue("demo@carle7.com") String email,
                       @DefaultValue("true") boolean schedulerEnabled) {
    }

    public record Reminders(@DefaultValue("true") boolean enabled) {
    }
}
