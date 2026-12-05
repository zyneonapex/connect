package com.zyneonstudios.apex.connect.server.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Provides the application clock and enables scheduled jobs.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class TimeConfiguration {

    /**
     * Creates the configuration. Only used by Spring.
     */
    TimeConfiguration() {
    }

    /**
     * Clock used by all time-dependent code, so tests can replace it.
     *
     * @return the UTC system clock
     */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
