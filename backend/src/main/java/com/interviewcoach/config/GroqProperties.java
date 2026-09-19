package com.interviewcoach.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "groq")
public record GroqProperties(String apiKey, String baseUrl, String model, Duration timeout) {}
