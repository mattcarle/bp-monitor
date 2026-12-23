package com.carle7.bpmonitor.demo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Resets the Demo account's data every night, and sets it up at start-up if it has none. */
@Component
@ConditionalOnProperty(name = "app.demo.scheduler-enabled", havingValue = "true", matchIfMissing = true)
class DemoScheduler {

    private static final Logger log = LoggerFactory.getLogger(DemoScheduler.class);
    private final DemoService demo;

    DemoScheduler(DemoService demo) {
        this.demo = demo;
    }

    @Scheduled(cron = "${app.demo.restore-cron:0 0 3 * * *}", zone = "Europe/London")
    void nightlyReset() {
        run();
    }

    @EventListener(ApplicationReadyEvent.class)
    void atStartUp() {
        try {
            if (demo.needsData()) demo.restore();
        } catch (RuntimeException e) {
            log.warn("Could not set up the Demo data at start-up: {}", e.toString());
        }
    }

    private void run() {
        try {
            demo.restore();
        } catch (RuntimeException e) {
            log.warn("The nightly Demo reset failed: {}", e.toString());
        }
    }
}
