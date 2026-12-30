package com.ynshb.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Provides the time source of the application, so that date rules can be tested.
 */
@Configuration
public class ClockConfig {

    /**
     * Returns the system clock in the server's zone, which decides what "today" is.
     *
     * @return the clock
     */
    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
