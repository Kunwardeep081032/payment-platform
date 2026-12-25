package com.paymentplatform.workers.delivery;

import com.paymentplatform.events.NotificationRequestedEvent;

import java.util.UUID;

/** Builds sample requests for the delivery tests. */
final class TestRequests {

    /**
     * Not meant to be instantiated.
     * This class only holds a static helper.
     */
    private TestRequests() {
    }

    /**
     * Returns a request on the given channel with a new notification id.
     * The recipient and texts are fixed, so tests can check what was sent.
     */
    static NotificationRequestedEvent request(String channel) {
        return new NotificationRequestedEvent(UUID.randomUUID(), UUID.randomUUID(), channel, "asha@example.com",
                "Payment received", "You received 100.00 INR from Ravi Kumar.");
    }
}
