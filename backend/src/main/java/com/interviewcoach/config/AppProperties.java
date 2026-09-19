package com.interviewcoach.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(List<String> corsAllowedOrigins, RateLimit rateLimit) {
    public record RateLimit(int capacity, int refillPerMinute) {}
}
