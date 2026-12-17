package com.carle7.bpmonitor.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class ClockConfig {

    /** The time source for code that needs "now"; tests substitute a fixed clock. */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
