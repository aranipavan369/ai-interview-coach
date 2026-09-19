package com.interviewcoach.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class LimiterConfig {

    @Bean
    public TokenBucketLimiter tokenBucketLimiter(AppProperties props) {
        var rl = props.rateLimit();
        return new TokenBucketLimiter(rl.capacity(), rl.refillPerMinute() / 60.0, System::nanoTime);
    }
}
