package com.paymentplatform.workers.delivery;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * How hard to try one delivery, from workers.retry.*: the first pause is initialBackoff, and each later pause is
 * multiplier times longer (exponential backoff). With the defaults: try, wait 1s, try, wait 2s, try, give up.
 */
@ConfigurationProperties("workers.retry")
public record RetryPolicy(int maxAttempts, Duration initialBackoff, double multiplier) {

    /**
     * Rejects settings that would never try or never wait.
     * Fails at startup, rather than at the first failed delivery.
     */
    public RetryPolicy {
        if (maxAttempts < 1 || initialBackoff.isNegative() || multiplier < 1) {
            throw new IllegalArgumentException("Invalid workers.retry settings");
        }
    }

    /**
     * Returns the pause after the given failed try (1 for the first).
     * Grows by the multiplier each time, so a struggling provider gets more breathing room.
     */
    public Duration backoffAfter(int failedAttempt) {
        return Duration.ofMillis(Math.round(initialBackoff.toMillis() * Math.pow(multiplier, failedAttempt - 1)));
    }
}
