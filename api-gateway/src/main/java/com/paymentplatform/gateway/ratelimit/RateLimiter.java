package com.paymentplatform.gateway.ratelimit;

/**
 * Counts requests per key and says whether one more is allowed. An interface, so the filter does not depend on
 * Redis (dependency inversion) and tests can use a fake.
 */
public interface RateLimiter {

    /**
     * Counts one request against the key and returns whether it is within the policy.
     * Keys look like "auth:ip:203.0.113.7" or "user:9f1c...", so different policies never share a counter.
     */
    RateLimitDecision tryAcquire(String key, RateLimitProperties.Policy policy);
}
