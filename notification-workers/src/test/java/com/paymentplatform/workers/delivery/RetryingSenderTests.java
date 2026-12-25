package com.paymentplatform.workers.delivery;

import com.paymentplatform.events.NotificationRequestedEvent;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RetryingSenderTests {

    private final RetryPolicy policy = new RetryPolicy(3, Duration.ofSeconds(1), 2);
    private final List<Duration> pauses = new ArrayList<>();
    private final Sleeper recordingSleeper = pauses::add;
    private final AtomicInteger calls = new AtomicInteger();

    /**
     * Retryable failures are retried with growing pauses until a try succeeds.
     * The receipt records how many tries it took.
     */
    @Test
    void retriesRetryableFailuresWithBackoff() {
        NotificationSender flaky = failingTimes(2, true);

        DeliveryReceipt receipt = new RetryingSender(flaky, policy, recordingSleeper)
                .send(TestRequests.request("EMAIL"));

        assertThat(receipt).isEqualTo(new DeliveryReceipt(DeliveryReceipt.Outcome.SENT, 3));
        assertThat(pauses).containsExactly(Duration.ofSeconds(1), Duration.ofSeconds(2));
    }

    /**
     * After the last allowed try fails, it gives up with the number of tries made.
     * No pause follows the last try.
     */
    @Test
    void givesUpAfterMaxAttempts() {
        NotificationSender broken = failingTimes(Integer.MAX_VALUE, true);

        assertThatThrownBy(() -> new RetryingSender(broken, policy, recordingSleeper)
                .send(TestRequests.request("EMAIL")))
                .isInstanceOfSatisfying(DeliveryFailedException.class, e -> assertThat(e.getAttempts()).isEqualTo(3))
                .hasMessageContaining("Gave up after 3 attempts");
        assertThat(calls).hasValue(3);
        assertThat(pauses).hasSize(2);
    }

    /**
     * A permanent failure is not retried at all.
     * Trying again could never succeed, so it would only delay the report.
     */
    @Test
    void doesNotRetryPermanentFailures() {
        NotificationSender rejecting = failingTimes(Integer.MAX_VALUE, false);

        assertThatThrownBy(() -> new RetryingSender(rejecting, policy, recordingSleeper)
                .send(TestRequests.request("EMAIL")))
                .isInstanceOfSatisfying(DeliveryFailedException.class, e -> assertThat(e.getAttempts()).isEqualTo(1));
        assertThat(pauses).isEmpty();
    }

    /**
     * Returns a fake sender that fails the given number of times, then succeeds.
     * Every call is counted in {@code calls}.
     */
    private NotificationSender failingTimes(int failures, boolean retryable) {
        return (NotificationRequestedEvent request) -> {
            if (calls.incrementAndGet() <= failures) {
                throw retryable ? DeliveryException.retryable("timeout", null)
                        : DeliveryException.permanent("bad address", null);
            }
            return DeliveryReceipt.sent();
        };
    }
}
