package com.paymentplatform.workers.delivery;

import com.paymentplatform.events.NotificationRequestedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;

/**
 * Decorator pattern: adds retries with exponential backoff to any sender, which stays unaware of them.
 * Retries only failures the sender marks retryable; gives up with {@link DeliveryFailedException}.
 */
public class RetryingSender implements NotificationSender {

    private static final Logger log = LoggerFactory.getLogger(RetryingSender.class);

    private final NotificationSender delegate;
    private final RetryPolicy policy;
    private final Sleeper sleeper;

    /**
     * Wraps the sender to retry.
     * The sleeper is a parameter so tests can run without real pauses.
     */
    public RetryingSender(NotificationSender delegate, RetryPolicy policy, Sleeper sleeper) {
        this.delegate = delegate;
        this.policy = policy;
        this.sleeper = sleeper;
    }

    /**
     * Calls the wrapped sender until it succeeds, fails permanently, or runs out of tries.
     * On success the receipt carries the number of tries it took.
     */
    @Override
    public DeliveryReceipt send(NotificationRequestedEvent request) {
        for (int attempt = 1; ; attempt++) {
            try {
                return delegate.send(request).withAttempts(attempt);
            } catch (DeliveryException e) {
                if (!e.isRetryable() || attempt >= policy.maxAttempts()) {
                    throw new DeliveryFailedException(attempt, e);
                }
                log.info("Delivery of notification {} failed (attempt {}), retrying: {}",
                        request.notificationId(), attempt, e.getMessage());
                pause(policy.backoffAfter(attempt));
            }
        }
    }

    /**
     * Waits before the next try.
     * If the worker is shutting down, stops retrying; Kafka redelivers the request after restart.
     */
    private void pause(Duration duration) {
        try {
            sleeper.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting to retry", e);
        }
    }
}
