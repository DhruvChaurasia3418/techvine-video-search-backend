/*
 * Tests token spending and refill timing with a fake clock in milliseconds.
 * spendsEachTokenOnceAndAddsOneAtTheRefillBoundary() checks the first refill.
 * capsRefillsAndKeepsTheUnfinishedInterval() checks capacity and partial intervals.
 */
package dev.techvine.demo.service;

import static org.assertj.core.api.Assertions.assertThat;

import dev.techvine.demo.config.RateLimitProperties;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class TokenBucketTest {
    private final AtomicLong clockMillis = new AtomicLong();
    private final TokenBucket bucket =
            new TokenBucket(new RateLimitProperties(2, Duration.ofSeconds(5)), clockMillis::get);

    /** Checks that an empty bucket rejects requests until exactly one interval has passed. */
    @Test
    void spendsEachTokenOnceAndAddsOneAtTheRefillBoundary() {
        assertThat(bucket.tryConsume().allowed()).isTrue();
        assertThat(bucket.tryConsume().allowed()).isTrue();
        assertThat(bucket.tryConsume().allowed()).isFalse();

        clockMillis.set(4_001);
        assertThat(bucket.tryConsume().status().secondsUntilRefill()).isEqualTo(1);
        assertThat(bucket.status().remaining()).isZero();

        clockMillis.set(5_000);
        assertThat(bucket.status().remaining()).isEqualTo(1);
        assertThat(bucket.tryConsume().allowed()).isTrue();
        assertThat(bucket.tryConsume().allowed()).isFalse();
    }

    /** Checks that a full bucket stays capped and remembers time toward the next refill. */
    @Test
    void capsRefillsAndKeepsTheUnfinishedInterval() {
        clockMillis.set(23_000);
        assertThat(bucket.status().remaining()).isEqualTo(2);
        assertThat(bucket.tryConsume().status().secondsUntilRefill()).isEqualTo(2);

        clockMillis.set(25_000);
        assertThat(bucket.status().remaining()).isEqualTo(2);
    }
}
