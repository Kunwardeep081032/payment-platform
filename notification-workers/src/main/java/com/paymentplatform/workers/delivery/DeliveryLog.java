package com.paymentplatform.workers.delivery;

import java.util.UUID;

/**
 * Port for remembering deliveries across workers and restarts (Redis in production, a map in tests).
 * Lets {@link DeduplicatingSender} make sure a notification is delivered once, even if it is requested twice.
 */
public interface DeliveryLog {

    /**
     * Tells whether the notification was already delivered.
     * Remembered for a limited time, long enough to cover redeliveries and reconciliation.
     */
    boolean isSent(UUID notificationId);

    /**
     * Claims the notification for this worker; returns false if another worker holds the claim.
     * A claim expires on its own, so a worker that crashes cannot block the notification forever.
     */
    boolean claim(UUID notificationId);

    /**
     * Records that the notification was delivered.
     * Later requests for it are then answered without sending again.
     */
    void markSent(UUID notificationId);

    /**
     * Gives up this worker's claim, whether or not delivery worked.
     * After a failure, a later request may then try again straight away.
     */
    void release(UUID notificationId);
}
