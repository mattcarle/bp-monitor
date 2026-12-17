package com.carle7.bpmonitor.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
        @DefaultValue("https://localhost:5174/bp-monitor") String baseUrl,
        @DefaultValue("Europe/London") String defaultTimeZone,
        @DefaultValue Auth auth,
        @DefaultValue Mail mail,
        @DefaultValue Reminders reminders) {

    public record Auth(
            @DefaultValue("24h") Duration verificationTokenTtl,
            @DefaultValue("1h") Duration resetTokenTtl) {
    }

    public record Mail(
            @DefaultValue("no-reply@bp-monitor.local") String from,
            @DefaultValue("false") boolean logLinks) {
    }

    public record Reminders(@DefaultValue("true") boolean enabled) {
    }
}
