/*
 * Binds the demo.rate-limit settings from application.properties.
 * capacity() gives the maximum number of tokens.
 * refillInterval() gives the time between new tokens.
 */
package dev.techvine.demo.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("demo.rate-limit")
public record RateLimitProperties(int capacity, Duration refillInterval) {}
