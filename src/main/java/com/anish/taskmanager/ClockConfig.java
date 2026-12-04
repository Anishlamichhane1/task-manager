package com.anish.taskmanager;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;

/**
 * Provides the clock used to decide "today". Injecting a Clock instead of calling
 * LocalDate.now() directly lets tests pin the date, so overdue logic is testable.
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock(@Value("${app.timezone}") String zone) {
        return Clock.system(ZoneId.of(zone));
    }
}
