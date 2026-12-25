package com.paymentplatform.workers.delivery;

import com.paymentplatform.events.NotificationRequestedEvent;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DeduplicatingSenderTests {

    private final InMemoryDeliveryLog log = new InMemoryDeliveryLog();
    private final AtomicInteger sends = new AtomicInteger();

    /**
     * A request repeated after delivery is not sent again.
     * The second receipt says it was already sent, so the worker can still confirm it.
     */
    @Test
    void sendsEachNotificationOnce() {
        NotificationSender sender = new DeduplicatingSender(request -> succeed(), log);
        NotificationRequestedEvent request = TestRequests.request("EMAIL");

        assertThat(sender.send(request).outcome()).isEqualTo(DeliveryReceipt.Outcome.SENT);
        assertThat(sender.send(request).outcome()).isEqualTo(DeliveryReceipt.Outcome.ALREADY_SENT);
        assertThat(sends).hasValue(1);
    }

    /**
     * A notification another worker has claimed is left alone.
     * That worker will deliver and report it.
     */
    @Test
    void leavesNotificationClaimedByAnotherWorker() {
        NotificationRequestedEvent request = TestRequests.request("EMAIL");
        log.claim(request.notificationId());

        DeliveryReceipt receipt = new DeduplicatingSender(r -> succeed(), log).send(request);

        assertThat(receipt.outcome()).isEqualTo(DeliveryReceipt.Outcome.IN_PROGRESS_ELSEWHERE);
        assertThat(sends).hasValue(0);
    }

    /**
     * After a failure the claim is released and nothing is marked sent.
     * So a later request, for example from reconciliation, can try again.
     */
    @Test
    void releasesClaimWhenDeliveryFails() {
        NotificationRequestedEvent request = TestRequests.request("EMAIL");
        NotificationSender failing = r -> {
            throw new DeliveryFailedException(3, DeliveryException.retryable("timeout", null));
        };

        assertThatThrownBy(() -> new DeduplicatingSender(failing, log).send(request))
                .isInstanceOf(DeliveryFailedException.class);

        assertThat(log.isSent(request.notificationId())).isFalse();
        assertThat(log.claim(request.notificationId())).isTrue();
    }

    /**
     * Stands in for a real provider that accepts every message.
     * Counts the sends, so tests can check nothing was sent twice.
     */
    private DeliveryReceipt succeed() {
        sends.incrementAndGet();
        return DeliveryReceipt.sent();
    }

    /** DeliveryLog kept in memory, standing in for Redis. */
    static class InMemoryDeliveryLog implements DeliveryLog {

        private final Set<UUID> sent = new HashSet<>();
        private final Set<UUID> claimed = new HashSet<>();

        /**
         * Tells whether the id was marked sent.
         * Never expires, unlike the Redis version.
         */
        @Override
        public boolean isSent(UUID notificationId) {
            return sent.contains(notificationId);
        }

        /**
         * Claims the id unless it is already claimed.
         * Set.add returns false for a duplicate, like Redis SET NX.
         */
        @Override
        public boolean claim(UUID notificationId) {
            return claimed.add(notificationId);
        }

        /**
         * Marks the id as sent.
         * Later isSent calls return true.
         */
        @Override
        public void markSent(UUID notificationId) {
            sent.add(notificationId);
        }

        /**
         * Removes the claim.
         * Harmless if there was none.
         */
        @Override
        public void release(UUID notificationId) {
            claimed.remove(notificationId);
        }
    }
}
