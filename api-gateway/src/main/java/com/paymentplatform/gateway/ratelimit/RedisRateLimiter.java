package com.paymentplatform.gateway.ratelimit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

/**
 * Sliding-window rate limiter in Redis (the "sliding log" algorithm), shared by every gateway instance.
 * Each key is a sorted set of the times of its recent requests; a request is allowed if fewer than the limit
 * fall within the last window. Exact: at most {@code limit} requests in any rolling window, with no burst at
 * window boundaries. Memory per key grows with the limit, which is fine for limits in the hundreds.
 */
@Component
class RedisRateLimiter implements RateLimiter {

    private static final Logger log = LoggerFactory.getLogger(RedisRateLimiter.class);

    /*
     * Runs atomically inside Redis, so concurrent requests from several gateways cannot both take the last slot.
     * Uses Redis's own clock (TIME), so gateways whose clocks differ still agree on the window.
     * Refused requests are not recorded: a client that keeps retrying is let back in once its old requests age out.
     * Returns {allowed (1/0), requests in window, milliseconds until a slot frees up}.
     */
    private static final RedisScript<List> SLIDING_WINDOW = new DefaultRedisScript<>("""
            local key = KEYS[1]
            local window = tonumber(ARGV[1])
            local limit = tonumber(ARGV[2])
            local time = redis.call('TIME')
            local now = tonumber(time[1]) * 1000 + math.floor(tonumber(time[2]) / 1000)

            redis.call('ZREMRANGEBYSCORE', key, '-inf', now - window)
            local count = redis.call('ZCARD', key)
            if count < limit then
                redis.call('ZADD', key, now, now .. '-' .. ARGV[3])
                redis.call('PEXPIRE', key, window)
                return {1, count + 1, 0}
            end
            local oldest = redis.call('ZRANGE', key, 0, 0, 'WITHSCORES')
            return {0, count, tonumber(oldest[2]) + window - now}
            """, List.class);

    private final StringRedisTemplate redis;

    /**
     * Receives the Redis client, configured by spring.data.redis.*.
     * Short timeouts there keep a slow Redis from slowing every request.
     */
    RedisRateLimiter(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /**
     * Records the request if the last window holds fewer than the limit, and says how many remain.
     * If Redis is unavailable the request is allowed (fail open): an outage of the limiter must not take the
     * whole API down with it.
     */
    @Override
    public RateLimitDecision tryAcquire(String key, RateLimitProperties.Policy policy) {
        try {
            // The random suffix keeps two requests in the same millisecond as two entries in the set
            List<?> result = redis.execute(SLIDING_WINDOW, List.of("ratelimit:" + key),
                    String.valueOf(policy.window().toMillis()), String.valueOf(policy.limit()),
                    UUID.randomUUID().toString());
            boolean allowed = ((Number) result.get(0)).longValue() == 1;
            long inWindow = ((Number) result.get(1)).longValue();
            long retryAfterMillis = Math.max(((Number) result.get(2)).longValue(), 0);
            return new RateLimitDecision(allowed, policy.limit(), (int) Math.max(policy.limit() - inWindow, 0),
                    Duration.ofMillis(retryAfterMillis));
        } catch (DataAccessException e) {
            log.warn("Rate limiter unavailable, allowing request: {}", e.getMessage());
            return new RateLimitDecision(true, policy.limit(), policy.limit(), Duration.ZERO);
        }
    }
}
