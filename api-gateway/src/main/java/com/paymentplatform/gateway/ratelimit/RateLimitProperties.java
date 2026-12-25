package com.paymentplatform.gateway.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Rate limit settings, from gateway.rate-limit.*: one policy for login endpoints (per IP), one for logged-in
 * users (per user) and one for other anonymous requests (per IP).
 */
@ConfigurationProperties("gateway.rate-limit")
public record RateLimitProperties(boolean enabled, Policy auth, Policy user, Policy anonymous) {

    /** At most {@code limit} requests per {@code window}, per key. */
    public record Policy(int limit, Duration window) {

        /**
         * Rejects settings that would block everything or never reset.
         * Fails at startup, not at the first request.
         */
        public Policy {
            if (limit < 1 || window.isZero() || window.isNegative()) {
                throw new IllegalArgumentException("Invalid gateway.rate-limit policy");
            }
        }
    }
}
