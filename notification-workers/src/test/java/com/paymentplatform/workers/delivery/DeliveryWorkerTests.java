package com.paymentplatform.workers.delivery;

import com.paymentplatform.events.NotificationRequestedEvent;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DeliveryWorkerTests {

    private final List<String> reports = new ArrayList<>();
    private final DeliveryReporter reporter = new DeliveryReporter() {

        /**
         * Records a SENT report as text.
         * Lets tests compare reports with a simple list.
         */
        @Override
        public void sent(UUID notificationId, int attempts) {
            reports.add("sent after " + attempts);
        }

        /**
         * Records a FAILED report as text.
         * Lets tests compare reports with a simple list.
         */
        @Override
        public void failed(UUID notificationId, int attempts, String error) {
            reports.add("failed after " + attempts + ": " + error);
        }
    };

    /**
     * A delivered notification is reported as sent, with its tries.
     * So is one that was already delivered, in case the earlier report was lost.
     */
    @Test
    void reportsDeliveredNotifications() {
        worker(r -> new DeliveryReceipt(DeliveryReceipt.Outcome.SENT, 2)).deliver(TestRequests.request("EMAIL"));
        worker(r -> DeliveryReceipt.alreadySent()).deliver(TestRequests.request("EMAIL"));

        assertThat(reports).containsExactly("sent after 2", "sent after 0");
    }

    /**
     * A given-up delivery is reported as failed, then rethrown.
     * Rethrowing makes the Kafka error handler move the request to the dead-letter topic.
     */
    @Test
    void reportsAndRethrowsGivenUpDeliveries() {
        DeliveryFailedException failure = new DeliveryFailedException(3, DeliveryException.retryable("timeout", null));
        DeliveryWorker worker = worker(r -> {
            throw failure;
        });

        assertThatThrownBy(() -> worker.deliver(TestRequests.request("EMAIL"))).isSameAs(failure);
        assertThat(reports).containsExactly("failed after 3: Gave up after 3 attempts: timeout");
    }

    /**
     * Nothing is reported while another worker is delivering the notification.
     * That worker reports the outcome itself.
     */
    @Test
    void staysQuietWhenAnotherWorkerIsDelivering() {
        worker(r -> DeliveryReceipt.inProgressElsewhere()).deliver(TestRequests.request("EMAIL"));

        assertThat(reports).isEmpty();
    }

    /**
     * A channel without a sender is a malformed request.
     * It throws IllegalArgumentException, which sends it to the dead-letter topic.
     */
    @Test
    void rejectsUnknownChannel() {
        NotificationRequestedEvent fax = TestRequests.request("FAX");

        assertThatThrownBy(() -> worker(r -> DeliveryReceipt.sent()).deliver(fax))
                .isInstanceOf(IllegalArgumentException.class);
    }

    /**
     * Builds a worker whose only channel, EMAIL, uses the given sender.
     * The reporter records into {@code reports}.
     */
    private DeliveryWorker worker(NotificationSender emailSender) {
        return new DeliveryWorker(new Senders(Map.of("EMAIL", emailSender)), reporter);
    }
}
