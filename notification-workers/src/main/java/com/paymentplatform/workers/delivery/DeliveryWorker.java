package com.paymentplatform.workers.delivery;

import com.paymentplatform.events.NotificationRequestedEvent;
import org.springframework.stereotype.Component;

/**
 * Delivers one notification request and reports the result. Free of Kafka types: the listeners parse the
 * message and call this, so delivery logic can be tested on its own.
 */
@Component
public class DeliveryWorker {

    private final Senders senders;
    private final DeliveryReporter reporter;

    /**
     * Receives the decorated senders and the reporter.
     * Both are interfaces or simple holders, so tests can pass fakes.
     */
    public DeliveryWorker(Senders senders, DeliveryReporter reporter) {
        this.senders = senders;
        this.reporter = reporter;
    }

    /**
     * Sends the notification on its channel and reports SENT, or reports FAILED and rethrows so the request goes
     * to the dead-letter topic. Reports nothing when another worker is already delivering it.
     */
    public void deliver(NotificationRequestedEvent request) {
        NotificationSender sender = senders.forChannel(request.channel()).orElseThrow(
                () -> new IllegalArgumentException("No sender for channel " + request.channel()));
        try {
            DeliveryReceipt receipt = sender.send(request);
            if (receipt.outcome() != DeliveryReceipt.Outcome.IN_PROGRESS_ELSEWHERE) {
                reporter.sent(request.notificationId(), receipt.attempts());
            }
        } catch (DeliveryFailedException e) {
            reporter.failed(request.notificationId(), e.getAttempts(), e.getMessage());
            throw e;
        }
    }
}
