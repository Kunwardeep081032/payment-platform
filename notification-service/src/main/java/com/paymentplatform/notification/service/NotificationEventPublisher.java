package com.paymentplatform.notification.service;

import com.paymentplatform.notification.domain.Notification;

/**
 * Port for handing notifications to the workers. NotificationService depends on this interface, not on Kafka or
 * the outbox (dependency inversion). Must be called inside the transaction that saved the notification.
 */
public interface NotificationEventPublisher {

    /**
     * Asks the worker for the notification's channel to deliver it.
     * Published once, right after the notification is saved.
     */
    void notificationRequested(Notification notification);
}
