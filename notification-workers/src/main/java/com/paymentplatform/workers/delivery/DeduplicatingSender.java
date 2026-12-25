package com.paymentplatform.workers.delivery;

import com.paymentplatform.events.NotificationRequestedEvent;

/**
 * Decorator pattern: makes any sender deliver each notification at most once, however often it is requested.
 * Requests repeat when Kafka redelivers or when notification-service's reconciliation asks again.
 */
public class DeduplicatingSender implements NotificationSender {

    private final NotificationSender delegate;
    private final DeliveryLog deliveries;

    /**
     * Wraps the sender to protect, usually a RetryingSender.
     * Placed outermost, so retries happen inside the claim and are never duplicated by another worker.
     */
    public DeduplicatingSender(NotificationSender delegate, DeliveryLog deliveries) {
        this.delegate = delegate;
        this.deliveries = deliveries;
    }

    /**
     * Skips notifications already delivered or being delivered elsewhere; otherwise claims, sends and records.
     * The claim is always released, so after a failure a later request can try again.
     */
    @Override
    public DeliveryReceipt send(NotificationRequestedEvent request) {
        if (deliveries.isSent(request.notificationId())) {
            return DeliveryReceipt.alreadySent();
        }
        if (!deliveries.claim(request.notificationId())) {
            return DeliveryReceipt.inProgressElsewhere();
        }
        try {
            DeliveryReceipt receipt = delegate.send(request);
            deliveries.markSent(request.notificationId());
            return receipt;
        } finally {
            deliveries.release(request.notificationId());
        }
    }
}
