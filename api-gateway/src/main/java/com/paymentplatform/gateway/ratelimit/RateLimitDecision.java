package com.paymentplatform.gateway.ratelimit;

import java.time.Duration;

/**
 * Whether one request may go through, with what the client is told: the limit, how many requests are left in
 * the window, and, when refused, how long until the window resets.
 */
public record RateLimitDecision(boolean allowed, int limit, int remaining, Duration retryAfter) {
}
