package com.paymentplatform.workers.delivery;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Adapter that implements the DeliveryLog port with Redis, shared by every worker instance.
 * Keys: notification:sent:{id} once delivered, notification:claim:{id} while a worker is delivering it.
 */
@Component
class RedisDeliveryLog implements DeliveryLog {

    private final StringRedisTemplate redis;
    private final DedupSettings settings;

    /**
     * Receives the Redis client, configured by spring.data.redis.*, and the timings.
     * If Redis is down every call throws, and the Kafka error handler retries the request until it is back.
     */
    RedisDeliveryLog(StringRedisTemplate redis, DedupSettings settings) {
        this.redis = redis;
        this.settings = settings;
    }

    /**
     * Checks for the "sent" key.
     * The key expires after workers.dedup.remember-sent-for.
     */
    @Override
    public boolean isSent(UUID notificationId) {
        return Boolean.TRUE.equals(redis.hasKey(sentKey(notificationId)));
    }

    /**
     * Sets the claim key only if it is absent (SET NX with an expiry), which Redis does atomically.
     * So of two workers racing for the same notification, exactly one wins.
     */
    @Override
    public boolean claim(UUID notificationId) {
        return Boolean.TRUE.equals(
                redis.opsForValue().setIfAbsent(claimKey(notificationId), "1", settings.claimTimeout()));
    }

    /**
     * Sets the "sent" key with its expiry.
     * Called only after the provider accepted the message.
     */
    @Override
    public void markSent(UUID notificationId) {
        redis.opsForValue().set(sentKey(notificationId), "1", settings.rememberSentFor());
    }

    /**
     * Deletes the claim key.
     * Harmless if it already expired.
     */
    @Override
    public void release(UUID notificationId) {
        redis.delete(claimKey(notificationId));
    }

    /**
     * Builds the key that marks a notification as delivered.
     * Prefixed, so these keys cannot clash with other data in the same Redis.
     */
    private static String sentKey(UUID notificationId) {
        return "notification:sent:" + notificationId;
    }

    /**
     * Builds the key a worker holds while delivering a notification.
     * Prefixed, so these keys cannot clash with other data in the same Redis.
     */
    private static String claimKey(UUID notificationId) {
        return "notification:claim:" + notificationId;
    }
}
