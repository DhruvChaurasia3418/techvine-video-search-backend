/*
 * Keeps one shared token balance in Java memory.
 * tryConsume() refills the bucket and spends one token if available.
 * status() refills the bucket and reports its balance.
 * refill() counts elapsed intervals. snapshot() calculates the next refill wait.
 */
package dev.techvine.demo.service;

import dev.techvine.demo.config.RateLimitProperties;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class TokenBucket {

    private static final long CLOCK_START_NANOS = System.nanoTime();

    private final int capacity;
    private final long refillIntervalMs;
    private final LongSupplier clockMillis;

    private int tokens;
    private long lastRefillTimeMs;

    /** Uses the JVM's elapsed-time clock and converts its readings to milliseconds. */
    @Autowired
    TokenBucket(RateLimitProperties properties) {
        this(
                properties,
                () -> TimeUnit.NANOSECONDS.toMillis(
                        System.nanoTime() - CLOCK_START_NANOS
                )
        );
    }

    /** Starts with a full bucket and accepts a clock that tests can control. */
    TokenBucket(RateLimitProperties properties, LongSupplier clockMillis) {
        Duration interval = properties.refillInterval();

        if (properties.capacity() < 1
                || interval == null
                || interval.toSeconds() < 1
                || interval.getNano() != 0) {
            throw new IllegalArgumentException(
                    "Use a positive capacity and a refill interval in whole seconds"
            );
        }

        this.capacity = properties.capacity();
        this.refillIntervalMs = interval.toMillis();
        this.clockMillis = clockMillis;

        this.tokens = capacity;
        this.lastRefillTimeMs = clockMillis.getAsLong();
    }

    /** Refills the bucket, then spends one token if a search can proceed. */
    public synchronized Decision tryConsume() {
        long nowMs = clockMillis.getAsLong();
        refill(nowMs);

        if (tokens == 0) {
            return new Decision(false, snapshot(nowMs));
        }

        tokens--;
        return new Decision(true, snapshot(nowMs));
    }

    /** Updates and returns the current balance without spending a token. */
    public synchronized Status status() {
        long nowMs = clockMillis.getAsLong();
        refill(nowMs);

        return snapshot(nowMs);
    }

    /** Adds one token per completed interval, up to the bucket capacity. */
    private void refill(long nowMs) {
        long elapsedMs = nowMs - lastRefillTimeMs;
        long completedIntervals = elapsedMs / refillIntervalMs;

        tokens = (int) Math.min(tokens + completedIntervals, capacity);

        // Account for completed intervals even when the bucket is already full.
        lastRefillTimeMs += completedIntervals * refillIntervalMs;
    }

    /** Reports the balance and rounds the wait for the next token up to whole seconds. */
    private Status snapshot(long nowMs) {
        long elapsedMs = nowMs - lastRefillTimeMs;
        long waitMs = refillIntervalMs - elapsedMs;

        long secondsUntilRefill = tokens == capacity
                ? 0
                : Math.ceilDiv(waitMs, 1_000);

        return new Status(
                capacity,
                tokens,
                refillIntervalMs / 1_000,
                secondsUntilRefill
        );
    }

    /** Carries the allow or reject decision and the balance after the attempt. */
    public record Decision(boolean allowed, Status status) {
    }

    /** Holds the numbers displayed in the React token meter. */
    public record Status(
            int capacity,
            int remaining,
            long refillEverySeconds,
            long secondsUntilRefill
    ) {
    }
}
