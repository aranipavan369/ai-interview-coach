package com.interviewcoach.web;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.interviewcoach.config.TokenBucketLimiter;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class TokenBucketLimiterTest {

    @Test
    void blocksAfterCapacityAndRefillsOverTime() {
        AtomicLong now = new AtomicLong();
        TokenBucketLimiter limiter = new TokenBucketLimiter(2, 1.0, now::get); // 1 token/sec

        assertTrue(limiter.tryAcquire("ip"));
        assertTrue(limiter.tryAcquire("ip"));
        assertFalse(limiter.tryAcquire("ip"));

        now.addAndGet(TimeUnit.SECONDS.toNanos(1));
        assertTrue(limiter.tryAcquire("ip"));
        assertFalse(limiter.tryAcquire("ip"));
    }

    @Test
    void keysAreIndependent() {
        AtomicLong now = new AtomicLong();
        TokenBucketLimiter limiter = new TokenBucketLimiter(1, 0.1, now::get);

        assertTrue(limiter.tryAcquire("a"));
        assertFalse(limiter.tryAcquire("a"));
        assertTrue(limiter.tryAcquire("b"));
    }
}
