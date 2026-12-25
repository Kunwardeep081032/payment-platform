package com.paymentplatform.workers.delivery;

import java.util.UUID;

/**
 * Port for telling notification-service how a delivery went. The worker depends on this interface, not on Kafka
 * (dependency inversion), so it can be tested with a fake that just records the reports.
 */
public interface DeliveryReporter {

    /**
     * Reports a delivered notification.
     * attempts is zero when the worker only confirms an earlier delivery.
     */
    void sent(UUID notificationId, int attempts);

    /**
     * Reports a notification the worker gave up on, with the reason.
     * The error must not contain the message body, which may hold personal data.
     */
    void failed(UUID notificationId, int attempts, String error);
}
