package com.biharibazaar.api.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * All server-side time is UTC. Inject {@link Clock} instead of calling {@code Instant.now()} so that
 * time-dependent logic can be tested deterministically.
 */
@Configuration(proxyBeanMethods = false)
public class TimeConfig {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
